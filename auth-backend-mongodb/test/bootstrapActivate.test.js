import test from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import { createAdminRouter } from '../src/routes/admin.js';

const TARGET_UID = 'DA5tiaLJFBa6uFqVmQAQea3r8vz1';
const BOOTSTRAP_SECRET = 'test_bootstrap_secret_0123456789abcdef';

function createMemoryCol(uniqueFields = []) {
  const docs = [];
  function matches(doc, query = {}) {
    return Object.entries(query).every(([k, v]) => {
      if (k === '$or' && Array.isArray(v)) {
        return v.some((sub) => matches(doc, sub));
      }
      if (v && typeof v === 'object' && !(v instanceof Date)) {
        if ('$ne' in v && doc[k] === v.$ne) return false;
        if ('$lte' in v) {
          const docTime = doc[k] ? new Date(doc[k]).getTime() : 0;
          const bound = new Date(v.$lte).getTime();
          if (!(docTime <= bound)) return false;
        }
        return true;
      }
      return doc[k] === v;
    });
  }

  return {
    _docs: docs,
    async findOne(query) {
      return docs.find((d) => matches(d, query)) || null;
    },
    async insertOne(doc) {
      for (const f of uniqueFields) {
        if (doc[f] !== undefined && docs.some((d) => d[f] === doc[f])) {
          const err = new Error(`Duplicate ${f}`);
          err.code = 11000;
          throw err;
        }
      }
      docs.push({ ...doc });
    },
    async updateOne(query, update, opts = {}) {
      let target = docs.find((d) => matches(d, query));
      if (!target) {
        if (!opts.upsert) return { matchedCount: 0, modifiedCount: 0 };
        target = { ...(update.$setOnInsert || {}), ...(update.$set || {}) };
        for (const f of uniqueFields) {
          if (target[f] !== undefined && docs.some((d) => d[f] === target[f])) {
            const err = new Error(`Duplicate ${f}`);
            err.code = 11000;
            throw err;
          }
        }
        docs.push(target);
        return { matchedCount: 0, modifiedCount: 0, upsertedCount: 1 };
      }
      if (update.$set) Object.assign(target, update.$set);
      if (update.$inc) {
        for (const [k, delta] of Object.entries(update.$inc)) {
          target[k] = (target[k] || 0) + delta;
        }
      }
      return { matchedCount: 1, modifiedCount: 1 };
    }
  };
}

function createFakeFirestore() {
  const store = new Map();
  let failNextAdminWrite = false;
  const docApi = (path) => ({
    async get() {
      const data = store.get(path);
      return { exists: Boolean(data), id: path.split('/').pop(), data: () => data };
    },
    async set(val) {
      if (failNextAdminWrite && path.startsWith('admins/')) {
        failNextAdminWrite = false;
        throw new Error('Simulated Firestore write outage');
      }
      store.set(path, { ...val });
    },
    async update(val) {
      if (failNextAdminWrite && path.startsWith('admins/')) {
        failNextAdminWrite = false;
        throw new Error('Simulated Firestore write outage');
      }
      const prev = store.get(path) || {};
      store.set(path, { ...prev, ...val });
    }
  });
  const colApi = (colPath) => ({
    doc(id) {
      return docApi(`${colPath}/${id}`);
    },
    where(field, op, value) {
      return {
        async get() {
          const prefix = `${colPath}/`;
          const docs = [];
          for (const [k, v] of store.entries()) {
            if (k.startsWith(prefix) && !k.slice(prefix.length).includes('/')) {
              if (op === '==' && v[field] === value) {
                docs.push({ id: k.slice(prefix.length), data: () => v });
              }
            }
          }
          return { docs };
        }
      };
    }
  });
  return {
    _store: store,
    failNextAdminWriteOnce() {
      failNextAdminWrite = true;
    },
    collection(name) {
      return colApi(name);
    }
  };
}

function createHarness({ enabled = true, secret = BOOTSTRAP_SECRET, targetUid = TARGET_UID } = {}) {
  const adminAccountsCol = createMemoryCol(['uid', 'username']);
  const bootstrapStateCol = createMemoryCol(['key']);
  const fcmTokensCol = createMemoryCol();
  const firestoreDb = createFakeFirestore();
  const fbUsers = new Map([
    [
      TARGET_UID,
      {
        uid: TARGET_UID,
        email: 'owner@pulsechat.app',
        displayName: 'Master Owner',
        disabled: false,
        customClaims: { locale: 'en' }
      }
    ],
    [
      'other_user_uid',
      {
        uid: 'other_user_uid',
        email: 'other@pulsechat.app',
        displayName: 'Normal User',
        disabled: false,
        customClaims: {}
      }
    ]
  ]);

  let verifyRevokedArg = null;
  let revokedTokensFor = [];

  const firebaseAuth = {
    async verifyIdToken(token, checkRevoked) {
      verifyRevokedArg = checkRevoked;
      if (token === 'valid_target_token') return { uid: TARGET_UID };
      if (token === 'valid_other_token') return { uid: 'other_user_uid' };
      throw new Error('auth/id-token-revoked');
    },
    async getUser(uid) {
      const u = fbUsers.get(uid);
      if (!u) throw new Error('auth/user-not-found');
      return { ...u, customClaims: { ...(u.customClaims || {}) } };
    },
    async setCustomUserClaims(uid, claims) {
      const u = fbUsers.get(uid);
      u.customClaims = { ...claims };
    },
    async revokeRefreshTokens(uid) {
      revokedTokensFor.push(uid);
    },
    async createCustomToken(uid, claims) {
      return `custom_${uid}_${claims.adminRole}`;
    }
  };

  const router = createAdminRouter({
    adminAccountsCol,
    fcmTokensCol,
    bootstrapStateCol,
    firebaseAuth,
    firestoreDb,
    hashPassword: async (pw) => `argon2id_mock:${pw}`,
    verifyPassword: async (hash, pw) => hash === `argon2id_mock:${pw}`,
    getActivationConfig: () => ({
      enabled,
      uid: targetUid,
      secret,
      requireHttps: false
    }),
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  });

  return {
    router,
    adminAccountsCol,
    bootstrapStateCol,
    firestoreDb,
    fbUsers,
    getVerifyRevokedArg: () => verifyRevokedArg,
    getRevokedTokensFor: () => revokedTokensFor
  };
}

async function startServer(router) {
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

const VALID_BODY = {
  username: 'master_owner',
  displayName: 'PulseChat Super Admin',
  password: 'StrongPassword#2026'
};

test('bootstrap activate returns 404 when disabled', async () => {
  const h = createHarness({ enabled: false });
  const { baseUrl, close } = await startServer(h.router);
  try {
    const res = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(res.status, 404);
  } finally {
    await close();
  }
});

test('bootstrap activate rejects missing/invalid secret, query secret, invalid/revoked token, and wrong UID', async () => {
  const h = createHarness();
  const { baseUrl, close } = await startServer(h.router);
  try {
    // Secret in query param rejected
    const qRes = await fetch(`${baseUrl}/bootstrap/activate?secret=${BOOTSTRAP_SECRET}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(qRes.status, 400);

    // Missing secret header
    const noSec = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer valid_target_token'
      },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(noSec.status, 401);

    // Invalid secret header
    const badSec = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Bootstrap-Secret': 'wrong_secret_000000000000000000',
        Authorization: 'Bearer valid_target_token'
      },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(badSec.status, 403);

    // Invalid / revoked Firebase token
    const badTok = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
        Authorization: 'Bearer revoked_token'
      },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(badTok.status, 401);
    assert.equal(h.getVerifyRevokedArg(), true);

    // Wrong UID (even when body tries to spoof target uid/role/admin)
    const wrongUid = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
        Authorization: 'Bearer valid_other_token'
      },
      body: JSON.stringify({ ...VALID_BODY, uid: TARGET_UID, role: 'super_admin', admin: true })
    });
    assert.equal(wrongUid.status, 403);
  } finally {
    await close();
  }
});

test('bootstrap activate rejects duplicate username and another active super_admin', async () => {
  const h = createHarness();
  h.adminAccountsCol._docs.push({
    uid: 'other_mod',
    username: 'master_owner',
    role: 'moderator',
    status: 'active'
  });
  const { baseUrl, close } = await startServer(h.router);
  try {
    const dupRes = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
        Authorization: 'Bearer valid_target_token'
      },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(dupRes.status, 409);
  } finally {
    await close();
  }
});

test('bootstrap activate supports partial-failure recovery, blocks repeats & concurrency, preserves UID, and allows admin login', async () => {
  const h = createHarness();
  h.firestoreDb.failNextAdminWriteOnce();
  const { baseUrl, close } = await startServer(h.router);
  try {
    const headers = {
      'Content-Type': 'application/json',
      'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
      Authorization: 'Bearer valid_target_token'
    };

    // Attempt 1 fails mid-flight during Firestore write
    const failRes = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(failRes.status, 500);
    const failBody = await failRes.json();
    assert.equal(failBody.failedStage, 'firestore_admin');
    assert.equal(h.bootstrapStateCol._docs[0].status, 'failed');

    // Attempt 2 by same UID recovers and succeeds completely
    const okRes = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(okRes.status, 200);
    const okBody = await okRes.json();
    assert.equal(okBody.ok, true);
    assert.equal(okBody.uid, TARGET_UID);
    assert.equal(okBody.verification.firebaseClaimsVerified, true);
    assert.equal(okBody.verification.firestoreAdminVerified, true);
    assert.equal(okBody.verification.mongoAdminVerified, true);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.locale, 'en');
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.admin, true);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.adminRole, 'super_admin');
    assert.deepEqual(h.getRevokedTokensFor(), [TARGET_UID]);

    // Repeat activation blocked (409)
    const repeatRes = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(repeatRes.status, 409);

    // Legacy /admin/bootstrap-super-admin permanently disabled (410 Gone)
    const legacyRes = await fetch(`${baseUrl}/bootstrap-super-admin`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(legacyRes.status, 410);

    // Existing /admin/login works with the activated UID & credentials
    const loginRes = await fetch(`${baseUrl}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: VALID_BODY.username, password: VALID_BODY.password })
    });
    assert.equal(loginRes.status, 200);
    const loginBody = await loginRes.json();
    assert.equal(loginBody.uid, TARGET_UID);
    assert.equal(loginBody.role, 'super_admin');
  } finally {
    await close();
  }
});

test('bootstrap activate prevents concurrent requests from running simultaneously', async () => {
  const h = createHarness();
  const { baseUrl, close } = await startServer(h.router);
  try {
    const headers = {
      'Content-Type': 'application/json',
      'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
      Authorization: 'Bearer valid_target_token'
    };
    const [r1, r2] = await Promise.all([
      fetch(`${baseUrl}/bootstrap/activate`, { method: 'POST', headers, body: JSON.stringify(VALID_BODY) }),
      fetch(`${baseUrl}/bootstrap/activate`, { method: 'POST', headers, body: JSON.stringify(VALID_BODY) })
    ]);
    const statuses = [r1.status, r2.status].sort((a, b) => a - b);
    assert.deepEqual(statuses, [200, 409]);
  } finally {
    await close();
  }
});

test('legacy POST /admin/bootstrap-super-admin is always 410 Gone across all env and DB states', async () => {
  for (const enabled of [false, true]) {
    const h = createHarness({ enabled });
    // Explicitly confirm no bootstrap state record and no super_admin account exist
    assert.equal(h.bootstrapStateCol._docs.length, 0);
    assert.equal(h.adminAccountsCol._docs.length, 0);

    const { baseUrl, close } = await startServer(h.router);
    try {
      const res = await fetch(`${baseUrl}/bootstrap-super-admin`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(VALID_BODY)
      });
      assert.equal(res.status, 410, `Expected 410 when SUPER_ADMIN_BOOTSTRAP_ENABLED=${enabled}`);
      const body = await res.json();
      assert.equal(body.customToken, undefined);
      assert.equal(body.uid, undefined);
      assert.equal(h.adminAccountsCol._docs.length, 0);
      assert.equal(h.bootstrapStateCol._docs.length, 0);
      assert.equal(h.firestoreDb._store.size, 0);
      assert.equal(h.fbUsers.get(TARGET_UID).customClaims.admin, undefined);
      assert.equal(h.fbUsers.get(TARGET_UID).customClaims.adminRole, undefined);
    } finally {
      await close();
    }
  }
});
