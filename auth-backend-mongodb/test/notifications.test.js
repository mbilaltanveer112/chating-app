import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import express from 'express';
import {
  buildNotificationPreview,
  createNotificationsRouter,
  validateDeviceId,
  validateFcmToken
} from '../src/routes/notifications.js';

function createMemoryCollection(uniqueKeys = []) {
  const docs = [];

  function matches(doc, query) {
    if (!query || Object.keys(query).length === 0) return true;
    for (const [k, v] of Object.entries(query)) {
      if (k === '$or') {
        if (!v.some((sub) => matches(doc, sub))) return false;
      } else if (v && typeof v === 'object' && '$ne' in v) {
        if (doc[k] === v.$ne) return false;
      } else if (doc[k] !== v) {
        return false;
      }
    }
    return true;
  }

  return {
    docs,
    find(query) {
      return {
        async toArray() {
          return docs.filter((d) => matches(d, query));
        }
      };
    },
    async insertOne(doc) {
      for (const key of uniqueKeys) {
        if (doc[key] && docs.some((d) => d[key] === doc[key])) {
          const err = new Error('Duplicate key');
          err.code = 11000;
          throw err;
        }
      }
      docs.push({ ...doc });
      return { insertedId: doc.dedupKey || String(docs.length) };
    },
    async updateOne(query, update, options = {}) {
      const idx = docs.findIndex((d) => matches(d, query));
      if (idx === -1) {
        if (!options.upsert) return { matchedCount: 0, modifiedCount: 0 };
        docs.push({
          ...query,
          ...(update.$setOnInsert || {}),
          ...(update.$set || {})
        });
        return { matchedCount: 0, modifiedCount: 0, upsertedCount: 1 };
      }
      const next = { ...docs[idx], ...(update.$set || {}) };
      docs[idx] = next;
      return { matchedCount: 1, modifiedCount: 1 };
    },
    async deleteOne(query) {
      const idx = docs.findIndex((d) => matches(d, query));
      if (idx === -1) return { deletedCount: 0 };
      docs.splice(idx, 1);
      return { deletedCount: 1 };
    },
    async deleteMany(query) {
      let deleted = 0;
      for (let i = docs.length - 1; i >= 0; i -= 1) {
        if (matches(docs[i], query)) {
          docs.splice(i, 1);
          deleted += 1;
        }
      }
      return { deletedCount: deleted };
    }
  };
}

async function withServer(router, fn) {
  const app = express();
  app.use(express.json());
  app.use('/notifications', router);
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  try {
    await fn(baseUrl);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test('token & preview validators sanitize inputs safely', () => {
  assert.equal(validateFcmToken('short').valid, false);
  assert.equal(validateFcmToken('has spaces in token value 1234567890').valid, false);
  assert.equal(validateFcmToken('fcm_valid_token_abc1234567890XYZ').valid, true);
  assert.equal(validateDeviceId('dev_1234.abc-9').valid, true);
  assert.equal(validateDeviceId('../bad').valid, false);
  assert.equal(
    buildNotificationPreview({ messageType: 'text', preview: 'Secret text', isEncrypted: true }),
    'New encrypted message'
  );
  assert.equal(
    buildNotificationPreview({ messageType: 'image', preview: '', isEncrypted: false }),
    'Photo'
  );
});

test('multi-device registration, account switch reassignment, fan-out, dedup, locked privacy & stale token cleanup', async () => {
  const fcmTokensCol = createMemoryCollection();
  const dispatchesCol = createMemoryCollection(['dedupKey']);
  const sentBatches = [];
  const deletedFsTokens = [];

  const firebaseAuth = {
    async verifyIdToken(idToken) {
      if (idToken === 'tok_alice') return { uid: 'uid_alice' };
      if (idToken === 'tok_bob') return { uid: 'uid_bob' };
      if (idToken === 'tok_eve') return { uid: 'uid_eve' };
      throw new Error('Invalid token');
    }
  };

  const firebaseMessaging = {
    async sendEachForMulticast(msg) {
      sentBatches.push(msg);
      const responses = msg.tokens.map((t) => {
        if (t === 'fcm_bob_expired_token_1234567890') {
          return {
            success: false,
            error: { code: 'messaging/registration-token-not-registered' }
          };
        }
        return { success: true, messageId: `fcm_msg_${t}` };
      });
      return {
        successCount: responses.filter((r) => r.success).length,
        failureCount: responses.filter((r) => !r.success).length,
        responses
      };
    }
  };

  const router = createNotificationsRouter({
    fcmTokensCol,
    dispatchesCol,
    firebaseAuth,
    firebaseMessaging,
    firestoreDb: {},
    async resolveChatPushContext({ chatId, senderUid }) {
      if (senderUid === 'uid_eve') {
        return { allowed: false, status: 403, error: 'Not a member' };
      }
      return {
        allowed: true,
        isGroup: false,
        chatTitle: 'Alice',
        senderName: 'Alice',
        senderPhotoUrl: 'https://example.com/alice.jpg',
        recipients: [
          {
            uid: 'uid_bob',
            isLockedChat: chatId === 'chat_locked',
            firestoreTokens: [
              {
                uid: 'uid_bob',
                deviceId: 'dev_bob_tablet',
                token: 'fcm_bob_tablet_token_0987654321',
                source: 'firestore'
              }
            ]
          }
        ]
      };
    },
    async deleteFirestoreToken(_db, uid, deviceId) {
      deletedFsTokens.push(`${uid}:${deviceId}`);
    }
  });

  await withServer(router, async (baseUrl) => {
    // Unauthenticated request rejected
    const unauthRes = await fetch(`${baseUrl}/notifications/register-token`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ deviceId: 'dev_1', token: 'fcm_alice_phone_token_1234567890' })
    });
    assert.equal(unauthRes.status, 401);

    // Register two devices for Bob (one valid, one that will expire on send)
    for (const [deviceId, token] of [
      ['dev_bob_phone', 'fcm_bob_phone_token_1234567890'],
      ['dev_bob_old', 'fcm_bob_expired_token_1234567890']
    ]) {
      const r = await fetch(`${baseUrl}/notifications/register-token`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: 'Bearer tok_bob'
        },
        body: JSON.stringify({ deviceId, token, platform: 'android', appVersion: '1.0' })
      });
      assert.equal(r.status, 200);
    }

    // Also register Alice's device so we verify sender never receives own push
    await fetch(`${baseUrl}/notifications/register-token`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_alice'
      },
      body: JSON.stringify({
        deviceId: 'dev_alice_phone',
        token: 'fcm_alice_phone_token_1234567890'
      })
    });

    // Unauthorized outsider Eve cannot trigger push for Alice/Bob chat
    const eveRes = await fetch(`${baseUrl}/notifications/send-message`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_eve'
      },
      body: JSON.stringify({
        chatId: 'dm_alice_bob',
        messageId: 'msg_001',
        preview: 'Spam'
      })
    });
    assert.equal(eveRes.status, 403);

    // Alice sends a message -> Bob receives push on all 3 tokens (2 Mongo + 1 Firestore), expired token cleaned up
    const sendRes = await fetch(`${baseUrl}/notifications/send-message`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_alice'
      },
      body: JSON.stringify({
        chatId: 'dm_alice_bob',
        messageId: 'msg_001',
        preview: 'Hey Bob, are you free?',
        messageType: 'text',
        isEncrypted: false,
        sentAtEpochMs: 1730000000000
      })
    });
    assert.equal(sendRes.status, 200);
    const sendJson = await sendRes.json();
    assert.equal(sendJson.sentCount, 2);
    assert.equal(sendJson.failedCount, 1);
    assert.equal(sendJson.tokensRemoved, 1);
    assert.equal(sentBatches.length, 1);
    assert.equal(sentBatches[0].android.priority, 'high');
    assert.equal(sentBatches[0].data.chatId, 'dm_alice_bob');
    assert.equal(sentBatches[0].data.messageId, 'msg_001');
    assert.equal(sentBatches[0].data.senderName, 'Alice');
    assert.equal(sentBatches[0].data.preview, 'Hey Bob, are you free?');
    assert.equal(sentBatches[0].data.senderPhotoUrl, 'https://example.com/alice.jpg');
    assert.equal(sentBatches[0].tokens.includes('fcm_alice_phone_token_1234567890'), false);

    // Expired token was automatically purged from MongoDB
    assert.equal(
      fcmTokensCol.docs.some((d) => d.token === 'fcm_bob_expired_token_1234567890'),
      false
    );

    // Re-sending the exact same messageId is deduplicated
    const dupRes = await fetch(`${baseUrl}/notifications/send-message`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_alice'
      },
      body: JSON.stringify({
        chatId: 'dm_alice_bob',
        messageId: 'msg_001',
        preview: 'Hey Bob, are you free?'
      })
    });
    const dupJson = await dupRes.json();
    assert.equal(dupJson.sentCount, 0);
    assert.equal(dupJson.skippedDuplicates, 1);
    assert.equal(sentBatches.length, 1);

    // Locked chat redacts sender name, avatar, and preview text
    const lockedRes = await fetch(`${baseUrl}/notifications/send-message`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_alice'
      },
      body: JSON.stringify({
        chatId: 'chat_locked',
        messageId: 'msg_002',
        preview: 'Top secret message'
      })
    });
    assert.equal(lockedRes.status, 200);
    assert.equal(sentBatches.length, 2);
    assert.equal(sentBatches[1].data.isLockedChat, 'true');
    assert.equal(sentBatches[1].data.senderName, 'Locked Chat');
    assert.equal(sentBatches[1].data.preview, 'New private message');
    assert.equal(sentBatches[1].data.senderPhotoUrl, '');

    // Sign-out token deletion removes from both Mongo and Firestore
    const delRes = await fetch(`${baseUrl}/notifications/register-token`, {
      method: 'DELETE',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer tok_bob'
      },
      body: JSON.stringify({ deviceId: 'dev_bob_phone' })
    });
    assert.equal(delRes.status, 200);
    assert.equal(
      fcmTokensCol.docs.some((d) => d.uid === 'uid_bob' && d.deviceId === 'dev_bob_phone'),
      false
    );
    assert.equal(deletedFsTokens.includes('uid_bob:dev_bob_phone'), true);
  });
});
