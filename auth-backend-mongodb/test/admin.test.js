import test from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import { createAdminRouter } from '../src/routes/admin.js';
import { encryptMessageEnvelope, parseMasterKey } from '../src/messageCrypto.js';
import { validateAdminRole, validateAdminUsername } from '../src/validators.js';

function createMemoryAdminCollection(initial = []) {
  const docs = [...initial];
  function matches(doc, query) {
    return Object.entries(query || {}).every(([k, v]) => {
      if (v && typeof v === 'object' && '$ne' in v) return doc[k] !== v.$ne;
      if (v && typeof v === 'object' && '$in' in v) return v.$in.includes(doc[k]);
      return doc[k] === v;
    });
  }
  return {
    _docs: docs,
    async findOne(query) {
      return docs.find((d) => matches(d, query)) || null;
    },
    find(query = {}) {
      const list = docs.filter((d) => matches(d, query));
      return {
        sort() {
          return this;
        },
        async toArray() {
          return [...list];
        }
      };
    },
    async insertOne(doc) {
      if (docs.some((d) => d.username === doc.username || d.uid === doc.uid)) {
        const err = new Error('Duplicate key');
        err.code = 11000;
        throw err;
      }
      docs.push({ ...doc });
    },
    async updateOne(query, update, opts = {}) {
      let target = docs.find((d) => matches(d, query));
      if (!target && opts.upsert) {
        target = { ...(update.$setOnInsert || {}), ...(update.$set || {}) };
        docs.push(target);
        return;
      }
      if (target && update.$set) {
        Object.assign(target, update.$set);
      }
    },
    async deleteOne(query) {
      const idx = docs.findIndex((d) => matches(d, query));
      if (idx >= 0) {
        docs.splice(idx, 1);
        return { deletedCount: 1 };
      }
      return { deletedCount: 0 };
    },
    async distinct(field) {
      return [...new Set(docs.map((d) => d[field]).filter(Boolean))];
    }
  };
}

function createFakeFirestore() {
  const store = new Map();
  const docApi = (path) => ({
    async get() {
      const data = store.get(path);
      return { exists: Boolean(data), id: path.split('/').pop(), data: () => data };
    },
    async set(val) {
      store.set(path, { ...val });
    },
    async update(val) {
      const prev = store.get(path) || {};
      store.set(path, { ...prev, ...val });
    },
    async delete() {
      store.delete(path);
    },
    collection(sub) {
      return colApi(`${path}/${sub}`);
    }
  });
  const colApi = (colPath) => ({
    doc(id) {
      return docApi(`${colPath}/${id}`);
    },
    where() {
      return this;
    },
    orderBy() {
      return this;
    },
    limit() {
      return this;
    },
    async add(val) {
      const id = `auto_${store.size + 1}`;
      store.set(`${colPath}/${id}`, { ...val });
      return { id };
    },
    async get() {
      const prefix = `${colPath}/`;
      const docs = [];
      for (const [k, v] of store.entries()) {
        if (k.startsWith(prefix) && !k.slice(prefix.length).includes('/')) {
          docs.push({ id: k.slice(prefix.length), data: () => v });
        }
      }
      return { docs };
    },
    count() {
      return {
        async get() {
          const prefix = `${colPath}/`;
          let total = 0;
          for (const k of store.keys()) {
            if (k.startsWith(prefix) && !k.slice(prefix.length).includes('/')) {
              total += 1;
            }
          }
          return { data: () => ({ count: total }) };
        }
      };
    }
  });
  return {
    _store: store,
    collection(name) {
      return colApi(name);
    },
    collectionGroup() {
      return {
        where() {
          return this;
        },
        count() {
          return {
            async get() {
              return { data: () => ({ count: 42 }) };
            }
          };
        }
      };
    },
    async getAll(...refs) {
      return Promise.all(refs.map((r) => r.get()));
    },
    async recursiveDelete(ref) {
      await ref.delete();
    }
  };
}

async function startAdminServer(router) {
  const app = express();
  app.use(express.json());
  app.use('/admin', router);
  const server = app.listen(0);
  await new Promise((resolve) => server.once('listening', resolve));
  const addr = server.address();
  return {
    baseUrl: `http://127.0.0.1:${addr.port}/admin`,
    close: () => new Promise((resolve) => server.close(resolve))
  };
}

test('admin validators accept special handle characters and reject invalid roles', () => {
  assert.equal(validateAdminUsername('RizwaBilal@12').normalized, 'rizwabilal@12');
  assert.equal(validateAdminUsername('RizwaBilal@12').valid, true);
  assert.equal(validateAdminUsername('ab').valid, false);
  assert.equal(validateAdminRole('super_admin').valid, true);
  assert.equal(validateAdminRole('moderator').valid, true);
  assert.equal(validateAdminRole('root_owner').valid, false);
});

test('legacy bootstrap-super-admin is permanently disabled (410) and super_admin-only RBAC works', async () => {
  const adminCol = createMemoryAdminCollection();
  const tokensCol = createMemoryAdminCollection([
    { uid: 'u1', deviceId: 'dev1', token: 'fcm_token_valid_example_1234567890' }
  ]);
  const firestoreDb = createFakeFirestore();
  firestoreDb._store.set('public_profiles/u1', { userId: 'u1', isOnline: true });
  firestoreDb._store.set('chats/grp_1', { type: 'group', title: 'Spam Room', memberUids: ['u1'] });

  const claimsMap = new Map();
  let customTokenCalls = 0;
  const firebaseAuth = {
    async verifyIdToken(token) {
      if (token === 'token_super') return { uid: 'adm_seeded_super', admin: true, adminRole: 'super_admin' };
      if (token === 'token_mod') return { uid: 'mod_1', admin: true, adminRole: 'moderator' };
      throw new Error('Invalid token');
    },
    async getUser(uid) {
      return { uid };
    },
    async createUser({ uid }) {
      return { uid };
    },
    async setCustomUserClaims(uid, claims) {
      claimsMap.set(uid, claims);
    },
    async createCustomToken(uid, claims) {
      customTokenCalls += 1;
      return `custom_${uid}_${claims.adminRole}`;
    },
    async listUsers() {
      return { users: [{ uid: 'u1', disabled: false }] };
    },
    async updateUser() {},
    async revokeRefreshTokens() {}
  };

  let sentMulticasts = 0;
  const firebaseMessaging = {
    async sendEachForMulticast(msg) {
      sentMulticasts += msg.tokens.length;
      return { successCount: msg.tokens.length, failureCount: 0, responses: [{ success: true }] };
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: adminCol,
    fcmTokensCol: tokensCol,
    firebaseAuth,
    firebaseMessaging,
    firestoreDb,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    // Legacy endpoint must always return 410 and create nothing even with no super_admin present
    const claimRes = await fetch(`${baseUrl}/bootstrap-super-admin`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: 'rizwabilal@12',
        displayName: 'Owner',
        password: 'StrongPassword#2026'
      })
    });
    assert.equal(claimRes.status, 410);
    assert.equal(adminCol._docs.length, 0);
    assert.equal(claimsMap.size, 0);
    assert.equal(customTokenCalls, 0);

    // Seed verified super_admin and moderator in both MongoDB & Firestore for downstream RBAC/overview/broadcast/group checks
    await adminCol.insertOne({
      uid: 'adm_seeded_super',
      username: 'rizwabilal@12',
      displayName: 'Owner',
      role: 'super_admin',
      status: 'active',
      passwordHash: 'hash:StrongPassword#2026'
    });
    firestoreDb._store.set('admins/adm_seeded_super', {
      uid: 'adm_seeded_super',
      username: 'rizwabilal@12',
      displayName: 'Owner',
      role: 'super_admin',
      active: true,
      status: 'active'
    });
    await adminCol.insertOne({
      uid: 'mod_1',
      username: 'mod_one',
      displayName: 'Mod One',
      role: 'moderator',
      status: 'active',
      passwordHash: 'hash:StrongPassword#2026'
    });
    firestoreDb._store.set('admins/mod_1', {
      uid: 'mod_1',
      username: 'mod_one',
      displayName: 'Mod One',
      role: 'moderator',
      active: true,
      status: 'active'
    });

    const secondClaim = await fetch(`${baseUrl}/bootstrap-super-admin`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: 'attacker',
        displayName: 'Attacker',
        password: 'StrongPassword#2026'
      })
    });
    assert.equal(secondClaim.status, 410);

    const modCreateRes = await fetch(`${baseUrl}/roles`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer token_mod'
      },
      body: JSON.stringify({
        username: 'new_mod',
        displayName: 'Mod',
        role: 'admin',
        password: 'StrongPassword#2026'
      })
    });
    assert.equal(modCreateRes.status, 403);

    const superOverview = await fetch(`${baseUrl}/overview`, {
      headers: { Authorization: 'Bearer token_super' }
    }).then((r) => r.json());
    assert.equal(superOverview.totalMessages, 42);
    assert.equal(superOverview.totalAuthUsers, 1);

    const broadcastRes = await fetch(`${baseUrl}/notifications/broadcast`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer token_super'
      },
      body: JSON.stringify({
        title: 'Maintenance Notice',
        body: 'Upgrade tonight',
        targetAudience: 'all'
      })
    }).then((r) => r.json());
    assert.equal(broadcastRes.sentCount, 1);
    assert.equal(sentMulticasts, 1);

    const delGroupRes = await fetch(`${baseUrl}/groups/grp_1`, {
      method: 'DELETE',
      headers: { Authorization: 'Bearer token_super' }
    });
    assert.equal(delGroupRes.status, 200);
    assert.equal(firestoreDb._store.has('chats/grp_1'), false);
  } finally {
    await close();
  }
});

test('normal users and revoked admin claims (admin: false) are denied access to all protected admin APIs', async () => {
  const adminCol = createMemoryAdminCollection([
    {
      uid: 'adm_stale_1',
      username: 'stale_admin',
      displayName: 'Stale Admin',
      role: 'super_admin',
      status: 'active'
    }
  ]);
  const tokensCol = createMemoryAdminCollection();
  const firestoreDb = createFakeFirestore();
  firestoreDb._store.set('admins/adm_stale_1', {
    uid: 'adm_stale_1',
    username: 'stale_admin',
    displayName: 'Stale Admin',
    role: 'super_admin',
    active: true
  });
  firestoreDb._store.set('chats/grp_protected', {
    type: 'group',
    title: 'Protected Group',
    memberUids: ['u_norm']
  });

  const firebaseAuth = {
    async verifyIdToken(token) {
      if (token === 'token_normal_user') {
        return { uid: 'pc_normal_1', username: 'normal_user' };
      }
      if (token === 'token_revoked_admin') {
        return { uid: 'adm_stale_1', admin: false, adminRole: 'super_admin' };
      }
      if (token === 'token_spoofed_role') {
        return { uid: 'pc_spoof_1', username: 'admin_fake', adminRole: 'super_admin', admin: false };
      }
      throw new Error('Invalid token');
    },
    async getUser(uid) {
      return { uid };
    },
    async listUsers() {
      return { users: [] };
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: adminCol,
    fcmTokensCol: tokensCol,
    firebaseAuth,
    firebaseMessaging: null,
    firestoreDb,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    for (const token of ['token_normal_user', 'token_revoked_admin', 'token_spoofed_role']) {
      const headers = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };

      const overviewRes = await fetch(`${baseUrl}/overview`, { headers });
      assert.equal(overviewRes.status, 403, `overview must return 403 for ${token}`);

      const rolesGetRes = await fetch(`${baseUrl}/roles`, { headers });
      assert.equal(rolesGetRes.status, 403, `GET /roles must return 403 for ${token}`);

      const rolesPostRes = await fetch(`${baseUrl}/roles`, {
        method: 'POST',
        headers,
        body: JSON.stringify({
          username: 'evil_admin',
          displayName: 'Evil',
          role: 'super_admin',
          password: 'StrongPassword#2026'
        })
      });
      assert.equal(rolesPostRes.status, 403, `POST /roles must return 403 for ${token}`);

      const broadcastRes = await fetch(`${baseUrl}/notifications/broadcast`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ title: 'Hi', body: 'Spam', targetAudience: 'all' })
      });
      assert.equal(broadcastRes.status, 403, `broadcast must return 403 for ${token}`);

      const delGroupRes = await fetch(`${baseUrl}/groups/grp_protected`, {
        method: 'DELETE',
        headers
      });
      assert.equal(delGroupRes.status, 403, `DELETE group must return 403 for ${token}`);
    }

    assert.equal(firestoreDb._store.has('chats/grp_protected'), true);

    const noAuthRes = await fetch(`${baseUrl}/overview`);
    assert.equal(noAuthRes.status, 401);
  } finally {
    await close();
  }
});

test('blocked-users oversight aggregates real blocks/history without mutating user preferences, and chat summary strips E2EE content', async () => {
  const adminCol = createMemoryAdminCollection([
    { uid: 'adm_super', username: 'master', displayName: 'Master Admin', role: 'super_admin', status: 'active' },
    { uid: 'adm_sup', username: 'support', displayName: 'Support Agent', role: 'support_agent', status: 'active' }
  ]);
  const tokensCol = createMemoryAdminCollection();
  const firestoreDb = createFakeFirestore();

  firestoreDb._store.set('admins/adm_super', { uid: 'adm_super', role: 'super_admin', active: true, status: 'active', displayName: 'Master Admin' });
  firestoreDb._store.set('admins/adm_sup', { uid: 'adm_sup', role: 'support_agent', active: true, status: 'active', displayName: 'Support Agent' });
  firestoreDb._store.set('public_profiles/u1', { userId: 'u1', displayName: 'Alice', handle: 'alice' });
  firestoreDb._store.set('public_profiles/u2', { userId: 'u2', displayName: 'Bob', handle: 'bob' });
  firestoreDb._store.set('users/u1/blocked_users/u2', {
    blockerUid: 'u1',
    blockedUid: 'u2',
    blockedDisplayName: 'Bob',
    blockedHandle: 'bob',
    reason: 'Spam links',
    createdAt: new Date(1_700_000_000_000)
  });
  firestoreDb._store.set('users/u1/block_history/ev1', {
    blockerUid: 'u1',
    targetUid: 'u2',
    targetDisplayName: 'Bob',
    action: 'blocked',
    reason: 'Spam links',
    createdAt: new Date(1_700_000_000_000)
  });
  firestoreDb._store.set('users/u1/block_history/ev2', {
    blockerUid: 'u1',
    targetUid: 'u2',
    targetDisplayName: 'Bob',
    action: 'unblocked',
    reason: 'Resolved',
    createdAt: new Date(1_700_000_500_000)
  });
  firestoreDb._store.set('chats/chat_dm_1', {
    type: 'direct',
    title: '',
    memberUids: ['u1', 'u2'],
    memberNames: { u1: 'Alice', u2: 'Bob' },
    lastMessageText: 'SECRET_CIPHERTEXT_OR_TEXT_MUST_NEVER_LEAK',
    createdAt: new Date(1_700_000_000_000),
    lastMessageAt: new Date(1_700_000_100_000)
  });
  firestoreDb._store.set('chats/chat_dm_1/messages/m1', {
    encryptedPayload: 'BASE64_SECRET_PAYLOAD',
    text: 'PRIVATE_PLAINTEXT'
  });

  const firebaseAuth = {
    async verifyIdToken(token) {
      if (token === 'tok_super') return { uid: 'adm_super', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_support') return { uid: 'adm_sup', admin: true, adminRole: 'support_agent' };
      if (token === 'tok_user') return { uid: 'u1' };
      throw new Error('bad token');
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: adminCol,
    fcmTokensCol: tokensCol,
    firebaseAuth,
    firebaseMessaging: null,
    firestoreDb,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    // Normal user denied
    const userRes = await fetch(`${baseUrl}/blocked-users`, {
      headers: { Authorization: 'Bearer tok_user' }
    });
    assert.equal(userRes.status, 403);

    // Super admin sees real active block + history + totals
    const listRes = await fetch(`${baseUrl}/blocked-users?search=bob`, {
      headers: { Authorization: 'Bearer tok_super' }
    });
    assert.equal(listRes.status, 200);
    const body = await listRes.json();
    assert.equal(body.activeBlocks.length, 1);
    assert.equal(body.activeBlocks[0].blockerUsername, 'alice');
    assert.equal(body.activeBlocks[0].blockedUsername, 'bob');
    assert.equal(body.historyEvents.length, 2);
    assert.equal(body.summary.totalUnblockedEvents, 1);

    // Support agent cannot POST review audit mutation
    const supReviewRes = await fetch(`${baseUrl}/blocked-users/review`, {
      method: 'POST',
      headers: { Authorization: 'Bearer tok_support', 'Content-Type': 'application/json' },
      body: JSON.stringify({ blockerUid: 'u1', targetUid: 'u2', reviewNotes: 'Trying write' })
    });
    assert.equal(supReviewRes.status, 403);

    // Super admin review writes audit log and leaves user's personal block intact
    const reviewRes = await fetch(`${baseUrl}/blocked-users/review`, {
      method: 'POST',
      headers: { Authorization: 'Bearer tok_super', 'Content-Type': 'application/json' },
      body: JSON.stringify({ blockerUid: 'u1', targetUid: 'u2', reviewNotes: 'Verified spam report', flagForSecurity: true })
    });
    assert.equal(reviewRes.status, 200);
    const reviewBody = await reviewRes.json();
    assert.equal(reviewBody.modifiedUserBlocks, false);
    assert.equal(firestoreDb._store.has('users/u1/blocked_users/u2'), true);

    // Chat summary returns safe metadata + honest server-managed notice, zero ciphertext or message text
    const chatRes = await fetch(`${baseUrl}/chats/chat_dm_1/summary`, {
      headers: { Authorization: 'Bearer tok_super' }
    });
    assert.equal(chatRes.status, 200);
    const chatJson = await chatRes.text();
    const chatBody = JSON.parse(chatJson);
    assert.equal(chatBody.messageCount, 1);
    assert.equal(chatBody.encryptionStatus, 'server_managed_encryption');
    assert.equal(
      chatBody.contentNotice,
      'Server-managed encryption (TLS in transit + AES-256-GCM at rest). Full message inspection is available to verified Super Admins with an audit reason.'
    );
    assert.equal(chatJson.includes('BASE64_SECRET_PAYLOAD'), false);
    assert.equal(chatJson.includes('PRIVATE_PLAINTEXT'), false);
    assert.equal(chatJson.includes('SECRET_CIPHERTEXT_OR_TEXT_MUST_NEVER_LEAK'), false);
  } finally {
    await close();
  }
});

test('Super Admin message viewer enforces strict RBAC, mandatory reason, immutable audit logs, decrypted text, and consented migration', async () => {
  const masterKey = parseMasterKey(Buffer.alloc(32, 0x42).toString('base64'));
  const keyConfig = {
    activeKeyId: 'k1',
    keys: new Map([['k1', masterKey]])
  };

  const adminCol = createMemoryAdminCollection([
    { uid: 'adm_super', username: 'master', displayName: 'Master Admin', role: 'super_admin', status: 'active' },
    { uid: 'adm_mod', username: 'mod', displayName: 'Mod', role: 'moderator', status: 'active' },
    { uid: 'adm_admin', username: 'ops', displayName: 'Ops Admin', role: 'admin', status: 'active' },
    { uid: 'adm_sup', username: 'sup', displayName: 'Support', role: 'support_agent', status: 'active' }
  ]);
  const tokensCol = createMemoryAdminCollection();
  const consentsCol = createMemoryAdminCollection([
    { uid: 'u1', migrationConsentStatus: 'accepted' },
    { uid: 'u2', migrationConsentStatus: 'declined' }
  ]);
  const firestoreDb = createFakeFirestore();
  firestoreDb._store.set('admins/adm_super', { uid: 'adm_super', role: 'super_admin', active: true, displayName: 'Master Admin' });
  firestoreDb._store.set('admins/adm_mod', { uid: 'adm_mod', role: 'moderator', active: true, displayName: 'Mod' });
  firestoreDb._store.set('admins/adm_admin', { uid: 'adm_admin', role: 'admin', active: true, displayName: 'Ops Admin' });
  firestoreDb._store.set('admins/adm_sup', { uid: 'adm_sup', role: 'support_agent', active: true, displayName: 'Support' });
  firestoreDb._store.set('public_profiles/u1', { userId: 'u1', displayName: 'Alice', handle: 'alice' });
  firestoreDb._store.set('public_profiles/u2', { userId: 'u2', displayName: 'Bob', handle: 'bob' });
  firestoreDb._store.set('chats/chat_sa_1', {
    type: 'direct',
    memberUids: ['u1', 'u2'],
    memberNames: { u1: 'Alice', u2: 'Bob' },
    createdAt: new Date(1_700_000_000_000),
    lastMessageAt: new Date(1_700_000_100_000)
  });

  const envelope = encryptMessageEnvelope({
    chatId: 'chat_sa_1',
    messageId: 'm_srv_1',
    senderId: 'u1',
    text: 'Hello from encrypted storage',
    keyConfig
  });
  firestoreDb._store.set('chats/chat_sa_1/messages/m_srv_1', {
    senderId: 'u1',
    senderName: 'Alice',
    type: 'text',
    createdAt: new Date(1_700_000_100_000),
    encryptionMode: envelope.encryptionMode,
    serverKeyId: envelope.serverKeyId,
    serverEncryptedPayload: envelope.serverEncryptedPayload,
    serverWrappedDek: envelope.serverWrappedDek
  });
  firestoreDb._store.set('chats/chat_sa_1/messages/m_leg_1', {
    senderId: 'u2',
    senderName: 'Bob',
    type: 'text',
    createdAt: new Date(1_700_000_050_000),
    isEncrypted: true,
    encryptedPayload: 'UNRECOVERABLE_OLD_CIPHERTEXT'
  });

  const firebaseAuth = {
    async verifyIdToken(token) {
      if (token === 'tok_super') return { uid: 'adm_super', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_admin') return { uid: 'adm_admin', admin: true, adminRole: 'admin' };
      if (token === 'tok_mod') return { uid: 'adm_mod', admin: true, adminRole: 'moderator' };
      if (token === 'tok_support') return { uid: 'adm_sup', admin: true, adminRole: 'support_agent' };
      if (token === 'tok_user') return { uid: 'u1' };
      throw new Error('bad token');
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: adminCol,
    fcmTokensCol: tokensCol,
    userConsentsCol: consentsCol,
    firebaseAuth,
    firebaseMessaging: null,
    firestoreDb,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d,
    getKeyConfig: () => keyConfig,
    isCryptoConfigured: () => true
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    // Unauthenticated denied
    assert.equal((await fetch(`${baseUrl}/chats`)).status, 401);
    assert.equal((await fetch(`${baseUrl}/chats/chat_sa_1/messages?reason=audit`)).status, 401);

    // Non-super-admin roles strictly denied (403)
    for (const token of ['tok_user', 'tok_support', 'tok_mod', 'tok_admin']) {
      const headers = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
      assert.equal((await fetch(`${baseUrl}/chats`, { headers })).status, 403);
      assert.equal((await fetch(`${baseUrl}/chats/chat_sa_1/messages?reason=audit`, { headers })).status, 403);
      assert.equal((await fetch(`${baseUrl}/chats/chat_sa_1/messages/m_srv_1/media?reason=audit`, { headers })).status, 403);
      assert.equal(
        (
          await fetch(`${baseUrl}/chats/chat_sa_1/migrate`, {
            method: 'POST',
            headers,
            body: JSON.stringify({ dryRun: true })
          })
        ).status,
        403
      );
    }

    // Super Admin without reason or too-short reason gets 400
    assert.equal(
      (await fetch(`${baseUrl}/chats/chat_sa_1/messages`, { headers: { Authorization: 'Bearer tok_super' } })).status,
      400
    );
    assert.equal(
      (await fetch(`${baseUrl}/chats/chat_sa_1/messages?reason=hi`, { headers: { Authorization: 'Bearer tok_super' } })).status,
      400
    );

    // Super Admin with valid reason reads decrypted human-readable text without raw ciphertext leak
    const msgRes = await fetch(`${baseUrl}/chats/chat_sa_1/messages?reason=Abuse%20investigation`, {
      headers: { Authorization: 'Bearer tok_super' }
    });
    assert.equal(msgRes.status, 200);
    const rawText = await msgRes.text();
    const msgBody = JSON.parse(rawText);
    assert.equal(rawText.includes(envelope.serverEncryptedPayload), false);
    assert.equal(rawText.includes('UNRECOVERABLE_OLD_CIPHERTEXT'), false);
    const decrypted = msgBody.messages.find((m) => m.messageId === 'm_srv_1');
    assert.equal(decrypted.text, 'Hello from encrypted storage');
    assert.equal(decrypted.decryptionStatus, 'decrypted');

    // Immutable audit log recorded
    const auditEntries = [...firestoreDb._store.entries()]
      .filter(([k]) => k.startsWith('admin_logs/'))
      .map(([, v]) => v);
    assert.ok(auditEntries.some((e) => e.actionType === 'CHAT_MESSAGES_INSPECTED'));

    // Dry run migration succeeds even before all participants consent
    const dryRes = await fetch(`${baseUrl}/chats/chat_sa_1/migrate`, {
      method: 'POST',
      headers: { Authorization: 'Bearer tok_super', 'Content-Type': 'application/json' },
      body: JSON.stringify({ dryRun: true })
    });
    assert.equal(dryRes.status, 200);
    const dryBody = await dryRes.json();
    assert.equal(dryBody.allParticipantsConsented, false);
    assert.equal(dryBody.alreadyServerManagedCount, 1);
    assert.equal(dryBody.unrecoverableCount, 1);

    // Live migration blocked when any participant declined consent
    const liveBlocked = await fetch(`${baseUrl}/chats/chat_sa_1/migrate`, {
      method: 'POST',
      headers: { Authorization: 'Bearer tok_super', 'Content-Type': 'application/json' },
      body: JSON.stringify({ dryRun: false, reason: 'Support ticket #42' })
    });
    assert.equal(liveBlocked.status, 409);
  } finally {
    await close();
  }
});

test('requireAdminBearer enforces revocation-checked claims plus matching active Firestore and MongoDB records and fails closed on DB errors', async () => {
  const adminCol = createMemoryAdminCollection([
    { uid: 'adm_valid', username: 'valid_sa', displayName: 'Valid SA', role: 'super_admin', status: 'active' },
    { uid: 'adm_no_fs', username: 'no_fs', displayName: 'No FS', role: 'super_admin', status: 'active' },
    { uid: 'adm_role_mismatch', username: 'role_mm', displayName: 'Role Mismatch', role: 'moderator', status: 'active' },
    { uid: 'adm_fs_suspended', username: 'fs_susp', displayName: 'FS Suspended', role: 'super_admin', status: 'active' },
    { uid: 'adm_mongo_suspended', username: 'mg_susp', displayName: 'MG Suspended', role: 'super_admin', status: 'suspended' },
    { uid: 'adm_no_claims', username: 'no_claims', displayName: 'No Claims', role: 'super_admin', status: 'active' },
    { uid: 'adm_invalid_claim_role', username: 'bad_role', displayName: 'Bad Role', role: 'super_admin', status: 'active' }
  ]);
  const tokensCol = createMemoryAdminCollection();
  const firestoreDb = createFakeFirestore();

  firestoreDb._store.set('admins/adm_valid', { uid: 'adm_valid', role: 'super_admin', active: true, status: 'active' });
  firestoreDb._store.set('admins/adm_no_mongo', { uid: 'adm_no_mongo', role: 'super_admin', active: true, status: 'active' });
  firestoreDb._store.set('admins/adm_role_mismatch', { uid: 'adm_role_mismatch', role: 'super_admin', active: true, status: 'active' });
  firestoreDb._store.set('admins/adm_fs_suspended', { uid: 'adm_fs_suspended', role: 'super_admin', active: false, status: 'suspended' });
  firestoreDb._store.set('admins/adm_mongo_suspended', { uid: 'adm_mongo_suspended', role: 'super_admin', active: true, status: 'active' });
  firestoreDb._store.set('admins/adm_no_claims', { uid: 'adm_no_claims', role: 'super_admin', active: true, status: 'active' });
  firestoreDb._store.set('admins/adm_invalid_claim_role', { uid: 'adm_invalid_claim_role', role: 'super_admin', active: true, status: 'active' });

  let failNextMongoLookup = false;
  let failNextFirestoreLookup = false;
  const wrappedAdminCol = {
    ...adminCol,
    async findOne(query, opts) {
      if (failNextMongoLookup) {
        failNextMongoLookup = false;
        throw new Error('Simulated Mongo outage');
      }
      return adminCol.findOne(query, opts);
    }
  };
  const wrappedFirestore = {
    ...firestoreDb,
    collection(name) {
      const col = firestoreDb.collection(name);
      if (name !== 'admins') return col;
      return {
        ...col,
        doc(id) {
          const docRef = col.doc(id);
          return {
            ...docRef,
            async get() {
              if (failNextFirestoreLookup) {
                failNextFirestoreLookup = false;
                throw new Error('Simulated Firestore outage');
              }
              return docRef.get();
            }
          };
        }
      };
    }
  };

  let lastCheckRevoked = null;
  const firebaseAuth = {
    async verifyIdToken(token, checkRevoked) {
      lastCheckRevoked = checkRevoked;
      if (token === 'tok_revoked') {
        const err = new Error('Token revoked');
        err.code = 'auth/id-token-revoked';
        throw err;
      }
      if (token === 'tok_valid') return { uid: 'adm_valid', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_no_fs') return { uid: 'adm_no_fs', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_no_mongo') return { uid: 'adm_no_mongo', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_role_mismatch') return { uid: 'adm_role_mismatch', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_fs_suspended') return { uid: 'adm_fs_suspended', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_mongo_suspended') return { uid: 'adm_mongo_suspended', admin: true, adminRole: 'super_admin' };
      if (token === 'tok_no_claims') return { uid: 'adm_no_claims' };
      if (token === 'tok_invalid_claim_role') return { uid: 'adm_invalid_claim_role', admin: true, adminRole: 'root_god' };
      throw new Error('bad token');
    },
    async listUsers() {
      return { users: [] };
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: wrappedAdminCol,
    fcmTokensCol: tokensCol,
    firebaseAuth,
    firebaseMessaging: null,
    firestoreDb: wrappedFirestore,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    getBootstrapEnv: () => ({ username: 'sa_user', password: '   ', displayName: 'SA' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    // Valid dual-store + claim admin succeeds and checks revocation
    const okRes = await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer tok_valid' } });
    assert.equal(okRes.status, 200);
    assert.equal(lastCheckRevoked, true);

    // Revoked token -> 401
    const revRes = await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer tok_revoked' } });
    assert.equal(revRes.status, 401);
    assert.equal(lastCheckRevoked, true);

    // Claims without active Firestore or MongoDB, DB without claims, mismatches, or suspended accounts -> 403
    for (const tok of [
      'tok_no_fs',
      'tok_no_mongo',
      'tok_role_mismatch',
      'tok_fs_suspended',
      'tok_mongo_suspended',
      'tok_no_claims',
      'tok_invalid_claim_role'
    ]) {
      const r = await fetch(`${baseUrl}/overview`, { headers: { Authorization: `Bearer ${tok}` } });
      assert.equal(r.status, 403, `Expected 403 for ${tok}`);
    }

    // Fail closed (503) when Firestore or MongoDB lookup errors
    failNextFirestoreLookup = true;
    const fsErrRes = await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer tok_valid' } });
    assert.equal(fsErrRes.status, 503);

    failNextMongoLookup = true;
    const mgErrRes = await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer tok_valid' } });
    assert.equal(mgErrRes.status, 503);

    // Whitespace-only ADMIN_BOOTSTRAP_PASSWORD must report envConfigured=false and reject /admin/login without creating synthetic account
    const statusBody = await fetch(`${baseUrl}/bootstrap-status`).then((r) => r.json());
    assert.equal(statusBody.envConfigured, false);
    const adminLoginRes = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'sa_user', password: '   ' })
    });
    assert.equal(adminLoginRes.status, 401);
    assert.equal(await adminCol.findOne({ username: 'sa_user' }), null);
  } finally {
    await close();
  }
});

test('POST /admin/login ignores non-empty ADMIN_BOOTSTRAP_* credentials, preserves custom claims, never reactivates suspended admins, and fails closed on Firestore errors', async () => {
  const adminCol = createMemoryAdminCollection([
    {
      uid: 'adm_active',
      username: 'active_sa',
      displayName: 'Active SA',
      role: 'super_admin',
      status: 'active',
      passwordHash: 'hash:Strong#Pass2026'
    },
    {
      uid: 'adm_fs_susp',
      username: 'fs_susp',
      displayName: 'FS Suspended',
      role: 'super_admin',
      status: 'active',
      passwordHash: 'hash:Strong#Pass2026'
    },
    {
      uid: 'adm_fs_missing',
      username: 'fs_missing',
      displayName: 'FS Missing',
      role: 'admin',
      status: 'active',
      passwordHash: 'hash:Strong#Pass2026'
    }
  ]);
  const tokensCol = createMemoryAdminCollection();
  const firestoreDb = createFakeFirestore();
  firestoreDb._store.set('admins/adm_active', {
    uid: 'adm_active',
    username: 'active_sa',
    role: 'super_admin',
    active: true,
    status: 'active'
  });
  firestoreDb._store.set('admins/adm_fs_susp', {
    uid: 'adm_fs_susp',
    username: 'fs_susp',
    role: 'super_admin',
    active: false,
    status: 'suspended'
  });

  let throwOnAdminDocGet = false;
  const wrappedFirestore = {
    ...firestoreDb,
    collection(name) {
      const col = firestoreDb.collection(name);
      if (name !== 'admins') return col;
      return {
        ...col,
        doc(id) {
          const ref = col.doc(id);
          return {
            ...ref,
            async get() {
              if (throwOnAdminDocGet) {
                throwOnAdminDocGet = false;
                throw new Error('Firestore unavailable');
              }
              return ref.get();
            }
          };
        }
      };
    }
  };

  const fbUsers = new Map([
    ['adm_active', { uid: 'adm_active', disabled: false, customClaims: { locale: 'ur', theme: 'midnight' } }],
    ['adm_fs_susp', { uid: 'adm_fs_susp', disabled: false, customClaims: {} }],
    ['adm_fs_missing', { uid: 'adm_fs_missing', disabled: false, customClaims: {} }]
  ]);

  let lastCustomTokenClaims = null;
  const firebaseAuth = {
    async verifyIdToken() {
      throw new Error('unused');
    },
    async getUser(uid) {
      const u = fbUsers.get(uid);
      if (!u) throw new Error('auth/user-not-found');
      return { ...u, customClaims: { ...u.customClaims } };
    },
    async setCustomUserClaims(uid, claims) {
      fbUsers.get(uid).customClaims = { ...claims };
    },
    async createCustomToken(uid, claims) {
      lastCustomTokenClaims = claims;
      return `tok_${uid}`;
    }
  };

  const router = createAdminRouter({
    adminAccountsCol: adminCol,
    fcmTokensCol: tokensCol,
    firebaseAuth,
    firebaseMessaging: null,
    firestoreDb: wrappedFirestore,
    hashPassword: async (pw) => `hash:${pw}`,
    verifyPassword: async (hash, pw) => hash === `hash:${pw}`,
    // Even if populated with valid non-empty credentials, env fallback must NEVER create/authenticate synthetic accounts
    getBootstrapEnv: () => ({
      username: 'env_boss',
      password: 'EnvStrong#Password2026',
      displayName: 'Env Boss'
    }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  const { baseUrl, close } = await startAdminServer(router);
  try {
    // 1. bootstrap-status never enables first-run or envConfigured
    const status = await fetch(`${baseUrl}/bootstrap-status`).then((r) => r.json());
    assert.equal(status.envConfigured, false);
    assert.equal(status.canClaimFirstRun, false);

    // 2. Non-empty ADMIN_BOOTSTRAP_* credentials must NOT create synthetic account on /admin/login
    const envAttempt = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'env_boss', password: 'EnvStrong#Password2026' })
    });
    assert.equal(envAttempt.status, 401);
    assert.equal(await adminCol.findOne({ username: 'env_boss' }), null);

    // 3. Suspended Firestore admin record is rejected (403) and NEVER reactivated
    const suspAttempt = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'fs_susp', password: 'Strong#Pass2026' })
    });
    assert.equal(suspAttempt.status, 403);
    assert.equal(firestoreDb._store.get('admins/adm_fs_susp').active, false);
    assert.equal(firestoreDb._store.get('admins/adm_fs_susp').status, 'suspended');

    // 4. Missing Firestore admin record is rejected (403) and NOT auto-created during login
    const missingFsAttempt = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'fs_missing', password: 'Strong#Pass2026' })
    });
    assert.equal(missingFsAttempt.status, 403);
    assert.equal(firestoreDb._store.has('admins/adm_fs_missing'), false);

    // 5. Firestore lookup failure fails closed (503) instead of swallowing errors
    throwOnAdminDocGet = true;
    const fsErrAttempt = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'active_sa', password: 'Strong#Pass2026' })
    });
    assert.equal(fsErrAttempt.status, 503);

    // 6. Active verified admin login succeeds and preserves unrelated custom claims (locale, theme)
    const okLogin = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'active_sa', password: 'Strong#Pass2026' })
    });
    assert.equal(okLogin.status, 200);
    assert.deepEqual(fbUsers.get('adm_active').customClaims, {
      locale: 'ur',
      theme: 'midnight',
      admin: true,
      adminRole: 'super_admin',
      username: 'active_sa'
    });
    assert.deepEqual(lastCustomTokenClaims, fbUsers.get('adm_active').customClaims);
  } finally {
    await close();
  }
});




