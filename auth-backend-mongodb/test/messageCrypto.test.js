import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import {
  ENCRYPTION_MODE_LEGACY_E2EE_V1,
  ENCRYPTION_MODE_SERVER_V1,
  ENCRYPTION_MODE_UNRECOVERABLE_LEGACY,
  classifyMessageEncryptionMode,
  computeLegacyPublicFingerprint,
  decodeLegacyKeyBackupMaterial,
  decryptLegacyE2eeMessage,
  decryptMessageEnvelope,
  encryptMessageEnvelope,
  getActiveKeyConfig,
  parseMasterKey
} from '../src/messageCrypto.js';

function makeKeyConfig(activeKeyId = 'k1', secretHex = crypto.randomBytes(32).toString('hex'), previous = {}) {
  return getActiveKeyConfig({
    MESSAGE_ENCRYPTION_KEY_ID: activeKeyId,
    MESSAGE_ENCRYPTION_MASTER_KEY: secretHex,
    MESSAGE_ENCRYPTION_PREVIOUS_KEYS_JSON: JSON.stringify(previous)
  });
}

function generateLegacyUserMaterial(userId) {
  const ik = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const spk = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const opk = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const ikPub = ik.publicKey.export({ format: 'der', type: 'spki' }).toString('base64');
  const ikPriv = ik.privateKey.export({ format: 'der', type: 'pkcs8' }).toString('base64');
  const spkPub = spk.publicKey.export({ format: 'der', type: 'spki' }).toString('base64');
  const spkPriv = spk.privateKey.export({ format: 'der', type: 'pkcs8' }).toString('base64');
  const opkPub = opk.publicKey.export({ format: 'der', type: 'spki' }).toString('base64');
  const opkPriv = opk.privateKey.export({ format: 'der', type: 'pkcs8' }).toString('base64');
  const fp = computeLegacyPublicFingerprint(ikPub);
  return {
    userId,
    keyVersion: 1,
    ikPub,
    ikPriv,
    spkPub,
    spkPriv,
    spkSig: 'sig_placeholder',
    opkPub,
    opkPriv,
    fp,
    encodedBackup: `v1:${Buffer.from(
      JSON.stringify({ userId, keyVersion: 1, ikPub, ikPriv, spkPub, spkPriv, spkSig: 'sig', opkPub, opkPriv, fp }),
      'utf8'
    ).toString('base64')}`
  };
}

function encryptLikeAndroidLegacy({ chatId, messageId, sender, recipient, text, replyPreview = '', mediaData = '' }) {
  const cek = crypto.randomBytes(32);
  const encAndroidGcm = (key, plaintextBuf, aad) => {
    const iv = crypto.randomBytes(12);
    const cipher = crypto.createCipheriv('aes-256-gcm', key, iv, { authTagLength: 16 });
    cipher.setAAD(Buffer.from(aad, 'utf8'));
    const ct = Buffer.concat([cipher.update(plaintextBuf), cipher.final()]);
    const tag = cipher.getAuthTag();
    return `${iv.toString('base64')}.${Buffer.concat([ct, tag]).toString('base64')}`;
  };

  const payload = JSON.stringify({ text, ...(replyPreview ? { replyPreview } : {}), v: 1 });
  const encryptedPayload = encAndroidGcm(cek, Buffer.from(payload, 'utf8'), `${chatId}|${messageId}|${sender.userId}`);
  const encryptedMediaData = mediaData
    ? encAndroidGcm(cek, Buffer.from(mediaData, 'utf8'), `${chatId}|${messageId}|${sender.userId}|media`)
    : '';

  const epk = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const sIkPriv = crypto.createPrivateKey({ key: Buffer.from(sender.ikPriv, 'base64'), format: 'der', type: 'pkcs8' });
  const rIkPub = crypto.createPublicKey({ key: Buffer.from(recipient.ikPub, 'base64'), format: 'der', type: 'spki' });
  const rSpkPub = crypto.createPublicKey({ key: Buffer.from(recipient.spkPub, 'base64'), format: 'der', type: 'spki' });
  const rOpkPub = crypto.createPublicKey({ key: Buffer.from(recipient.opkPub, 'base64'), format: 'der', type: 'spki' });

  const shared = Buffer.concat([
    crypto.diffieHellman({ privateKey: sIkPriv, publicKey: rSpkPub }),
    crypto.diffieHellman({ privateKey: epk.privateKey, publicKey: rIkPub }),
    crypto.diffieHellman({ privateKey: epk.privateKey, publicKey: rSpkPub }),
    crypto.diffieHellman({ privateKey: epk.privateKey, publicKey: rOpkPub })
  ]);
  const kek = Buffer.from(
    crypto.hkdfSync('sha256', shared, Buffer.from(chatId, 'utf8'), Buffer.from(`PulseChat-X3DH-v1|${chatId}|${recipient.userId}`, 'utf8'), 32)
  );
  const wrapIv = crypto.randomBytes(12);
  const wrapCipher = crypto.createCipheriv('aes-256-gcm', kek, wrapIv, { authTagLength: 16 });
  wrapCipher.setAAD(Buffer.from(`${chatId}|${messageId}|${recipient.userId}`, 'utf8'));
  const wrapCt = Buffer.concat([wrapCipher.update(cek), wrapCipher.final()]);
  const wrapTag = wrapCipher.getAuthTag();

  return {
    encryptedPayload,
    encryptedMediaData,
    wrappedKeys: {
      [recipient.userId]: {
        epk: epk.publicKey.export({ format: 'der', type: 'spki' }).toString('base64'),
        iv: wrapIv.toString('base64'),
        cek: Buffer.concat([wrapCt, wrapTag]).toString('base64'),
        sik: sender.ikPub,
        skf: sender.fp,
        rkf: recipient.fp,
        usedOpk: 'true'
      }
    }
  };
}

test('parseMasterKey accepts 32-byte hex and base64, rejects invalid lengths', () => {
  const raw = crypto.randomBytes(32);
  assert.deepEqual(parseMasterKey(raw.toString('hex')), raw);
  assert.deepEqual(parseMasterKey(raw.toString('base64')), raw);
  assert.throws(() => parseMasterKey('too-short'));
  assert.throws(() => parseMasterKey(''));
});

test('server-managed envelope encrypt/decrypt round-trip with Unicode, emoji, reply, and media', () => {
  const keyConfig = makeKeyConfig('k1');
  const envelope = encryptMessageEnvelope({
    chatId: 'chat_123',
    messageId: 'msg_abc',
    senderId: 'uid_alice',
    text: 'Hello 🌍 नमस्ते مرحبا! Secret check.',
    replyToPreview: 'Earlier message preview',
    mediaData: 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==',
    keyConfig
  });

  assert.equal(envelope.encryptionMode, ENCRYPTION_MODE_SERVER_V1);
  assert.equal(envelope.serverKeyId, 'k1');
  assert.ok(!envelope.serverEncryptedPayload.includes('Hello'));
  assert.ok(!envelope.serverEncryptedMedia.includes('iVBORw0KGgo'));

  const dec = decryptMessageEnvelope({
    chatId: 'chat_123',
    messageId: 'msg_abc',
    senderId: 'uid_alice',
    ...envelope,
    includeMedia: true,
    keyConfig
  });

  assert.equal(dec.text, 'Hello 🌍 नमस्ते مرحبا! Secret check.');
  assert.equal(dec.replyToPreview, 'Earlier message preview');
  assert.equal(dec.mediaData, 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==');
  assert.equal(dec.hasEncryptedMedia, true);
});

test('server-managed envelope rejects wrong AAD or tampered ciphertext', () => {
  const keyConfig = makeKeyConfig('k1');
  const envelope = encryptMessageEnvelope({
    chatId: 'chat_a',
    messageId: 'msg_1',
    senderId: 'uid_1',
    text: 'Sensitive text',
    keyConfig
  });

  assert.throws(() =>
    decryptMessageEnvelope({
      chatId: 'chat_b',
      messageId: 'msg_1',
      senderId: 'uid_1',
      ...envelope,
      keyConfig
    })
  );

  assert.throws(() =>
    decryptMessageEnvelope({
      chatId: 'chat_a',
      messageId: 'msg_1',
      senderId: 'uid_2',
      ...envelope,
      keyConfig
    })
  );

  const parts = envelope.serverEncryptedPayload.split('.');
  const tampered = `${parts[0]}.${parts[1]}.${Buffer.from('tampered_ct_bytes').toString('base64')}`;
  assert.throws(() =>
    decryptMessageEnvelope({
      chatId: 'chat_a',
      messageId: 'msg_1',
      senderId: 'uid_1',
      ...envelope,
      serverEncryptedPayload: tampered,
      keyConfig
    })
  );
});

test('key rotation: old k1 messages remain readable after rotating active key to k2', () => {
  const k1Hex = crypto.randomBytes(32).toString('hex');
  const k2Hex = crypto.randomBytes(32).toString('hex');

  const oldConfig = makeKeyConfig('k1', k1Hex);
  const oldEnvelope = encryptMessageEnvelope({
    chatId: 'chat_rot',
    messageId: 'msg_old',
    senderId: 'uid_alice',
    text: 'Encrypted under k1',
    keyConfig: oldConfig
  });

  const rotatedConfig = makeKeyConfig('k2', k2Hex, { k1: k1Hex });
  const newEnvelope = encryptMessageEnvelope({
    chatId: 'chat_rot',
    messageId: 'msg_new',
    senderId: 'uid_alice',
    text: 'Encrypted under k2',
    keyConfig: rotatedConfig
  });

  assert.equal(newEnvelope.serverKeyId, 'k2');
  assert.equal(
    decryptMessageEnvelope({ chatId: 'chat_rot', messageId: 'msg_old', senderId: 'uid_alice', ...oldEnvelope, keyConfig: rotatedConfig }).text,
    'Encrypted under k1'
  );
  assert.equal(
    decryptMessageEnvelope({ chatId: 'chat_rot', messageId: 'msg_new', senderId: 'uid_alice', ...newEnvelope, keyConfig: rotatedConfig }).text,
    'Encrypted under k2'
  );
});

test('legacy X3DH ECDH P-256 decryption recovers readable text & media using backup material', () => {
  const alice = generateLegacyUserMaterial('uid_alice');
  const bob = generateLegacyUserMaterial('uid_bob');

  const legacyMsg = encryptLikeAndroidLegacy({
    chatId: 'direct_alice_bob',
    messageId: 'msg_legacy_1',
    sender: alice,
    recipient: bob,
    text: 'Recovered historical message ✅',
    replyPreview: 'Legacy quote',
    mediaData: 'base64_media_payload_123'
  });

  const bobBackup = decodeLegacyKeyBackupMaterial(bob.encodedBackup);
  assert.ok(bobBackup);
  const keyMaterialsByUid = new Map([['uid_bob', [bobBackup]]]);

  const result = decryptLegacyE2eeMessage({
    chatId: 'direct_alice_bob',
    messageId: 'msg_legacy_1',
    senderId: 'uid_alice',
    ...legacyMsg,
    keyMaterialsByUid
  });

  assert.equal(result.recovered, true);
  assert.equal(result.text, 'Recovered historical message ✅');
  assert.equal(result.replyToPreview, 'Legacy quote');
  assert.equal(result.mediaData, 'base64_media_payload_123');
  assert.equal(result.recoveredViaUid, 'uid_bob');
});

test('legacy X3DH decryption honestly returns recovered=false when key backup is missing', () => {
  const alice = generateLegacyUserMaterial('uid_alice');
  const bob = generateLegacyUserMaterial('uid_bob');
  const legacyMsg = encryptLikeAndroidLegacy({
    chatId: 'direct_alice_bob',
    messageId: 'msg_legacy_lost',
    sender: alice,
    recipient: bob,
    text: 'Must never be fabricated'
  });

  const result = decryptLegacyE2eeMessage({
    chatId: 'direct_alice_bob',
    messageId: 'msg_legacy_lost',
    senderId: 'uid_alice',
    ...legacyMsg,
    keyMaterialsByUid: new Map()
  });

  assert.equal(result.recovered, false);
  assert.equal(result.text, undefined);
});

test('classifyMessageEncryptionMode distinguishes server-managed, legacy, unrecoverable, and plaintext', () => {
  assert.equal(
    classifyMessageEncryptionMode({ encryptionMode: ENCRYPTION_MODE_SERVER_V1, serverWrappedDek: 'a.b.c' }),
    ENCRYPTION_MODE_SERVER_V1
  );
  assert.equal(
    classifyMessageEncryptionMode({ encryptionMode: ENCRYPTION_MODE_UNRECOVERABLE_LEGACY }),
    ENCRYPTION_MODE_UNRECOVERABLE_LEGACY
  );
  assert.equal(
    classifyMessageEncryptionMode({ isEncrypted: true, encryptedPayload: 'iv.ct', wrappedKeys: {} }),
    ENCRYPTION_MODE_LEGACY_E2EE_V1
  );
  assert.equal(classifyMessageEncryptionMode({ text: 'plain' }), 'plaintext');
});

test('messages router enforces strict client-side E2EE and blocks server-managed encrypt/decrypt routes', async () => {
  const { createMessagesRouter } = await import('../src/routes/messages.js');
  const express = (await import('express')).default;
  const app = express();
  app.use(
    '/messages',
    createMessagesRouter({
      firebaseAuth: {
        verifyIdToken: async (token) => {
          if (token === 'valid-token') return { uid: 'user_1', name: 'Alice' };
          throw new Error('bad token');
        }
      },
      firestoreDb: null
    })
  );

  const server = app.listen(0);
  try {
    const port = server.address().port;
    const base = `http://127.0.0.1:${port}/messages`;

    const statusRes = await fetch(`${base}/encryption-status`);
    assert.equal(statusRes.status, 200);
    const statusJson = await statusRes.json();
    assert.equal(statusJson.isEndToEndEncrypted, true);
    assert.equal(statusJson.serverManagedEncryptionDisabled, true);
    assert.equal(statusJson.configured, false);
    assert.equal(statusJson.mode, 'e2ee_x3dh_aes256gcm_v1');

    const headers = { Authorization: 'Bearer valid-token', 'Content-Type': 'application/json' };
    const sendRes = await fetch(`${base}/send-encrypted`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ chatId: 'c1', text: 'secret' })
    });
    assert.equal(sendRes.status, 403);
    assert.equal((await sendRes.json()).e2eeEnforced, true);

    const decryptRes = await fetch(`${base}/decrypt-batch`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ chatId: 'c1', messageIds: ['m1'] })
    });
    assert.equal(decryptRes.status, 403);
    assert.equal((await decryptRes.json()).e2eeEnforced, true);

    const mediaRes = await fetch(`${base}/c1/m1/media`, { headers });
    assert.equal(mediaRes.status, 403);
    assert.equal((await mediaRes.json()).e2eeEnforced, true);
  } finally {
    server.close();
  }
});
