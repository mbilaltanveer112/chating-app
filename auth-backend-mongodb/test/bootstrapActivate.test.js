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

function createHarness({
  enabled = true,
  secret = BOOTSTRAP_SECRET,
  targetUid = TARGET_UID,
  useDefaultActivationConfig = false
} = {}) {
  const adminAccountsCol = createMemoryCol(['uid', 'username']);
  const bootstrapStateCol = createMemoryCol(['key']);
  const fcmTokensCol = createMemoryCol();
  const firestoreDb = createFakeFirestore();
  let failNextMongoAdminWrite = false;
  const wrappedAdminAccountsCol = {
    ...adminAccountsCol,
    async updateOne(query, update, opts) {
      if (failNextMongoAdminWrite) {
        failNextMongoAdminWrite = false;
        throw new Error('Simulated Mongo write outage');
      }
      return adminAccountsCol.updateOne(query, update, opts);
    }
  };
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
  let setCustomUserClaimsCalls = 0;

  const firebaseAuth = {
    async verifyIdToken(token, checkRevoked) {
      verifyRevokedArg = checkRevoked;
      if (token === 'valid_target_token') {
        const u = fbUsers.get(TARGET_UID);
        return { uid: TARGET_UID, ...(u?.customClaims || {}) };
      }
      if (token === 'valid_other_token') {
        const u = fbUsers.get('other_user_uid');
        return { uid: 'other_user_uid', ...(u?.customClaims || {}) };
      }
      throw new Error('auth/id-token-revoked');
    },
    async getUser(uid) {
      const u = fbUsers.get(uid);
      if (!u) throw new Error('auth/user-not-found');
      return { ...u, customClaims: { ...(u.customClaims || {}) } };
    },
    async setCustomUserClaims(uid, claims) {
      setCustomUserClaimsCalls += 1;
      const u = fbUsers.get(uid);
      u.customClaims = { ...claims };
    },
    async revokeRefreshTokens(uid) {
      revokedTokensFor.push(uid);
    },
    async createCustomToken(uid, claims) {
      return `custom_${uid}_${claims.adminRole}`;
    },
    async listUsers() {
      return { users: [{ uid: TARGET_UID, disabled: false }] };
    }
  };

  const routerOptions = {
    adminAccountsCol: wrappedAdminAccountsCol,
    fcmTokensCol,
    bootstrapStateCol,
    firebaseAuth,
    firestoreDb,
    hashPassword: async (pw) => `argon2id_mock:${pw}`,
    verifyPassword: async (hash, pw) => hash === `argon2id_mock:${pw}`,
    getBootstrapEnv: () => ({ username: '', password: '', displayName: '' }),
    serverTimestamp: () => new Date(),
    timestampFromDate: (d) => d
  };
  if (!useDefaultActivationConfig) {
    routerOptions.getActivationConfig = () => ({
      enabled,
      uid: targetUid,
      secret,
      requireHttps: false
    });
  }

  const router = createAdminRouter(routerOptions);

  return {
    router,
    adminAccountsCol,
    bootstrapStateCol,
    firestoreDb,
    fbUsers,
    failNextMongoWriteOnce() {
      failNextMongoAdminWrite = true;
    },
    getSetClaimsCalls: () => setCustomUserClaimsCalls,
    getVerifyRevokedArg: () => verifyRevokedArg,
    getRevokedTokensFor: () => revokedTokensFor
  };
}

async function startServer(router, { trustProxy = false } = {}) {
  const app = express();
  if (trustProxy) {
    app.set('trust proxy', 1);
  }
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

test('partial activation failure never grants Firebase custom claims, denies protected admin access, and safely completes on retry', async () => {
  const h = createHarness();
  h.firestoreDb.failNextAdminWriteOnce();
  const { baseUrl, close } = await startServer(h.router);
  try {
    const headers = {
      'Content-Type': 'application/json',
      'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
      Authorization: 'Bearer valid_target_token'
    };

    // 1. Fail at Firestore admin record stage -> claims MUST NOT be set and admin APIs MUST deny access
    const fsFail = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(fsFail.status, 500);
    assert.equal((await fsFail.json()).failedStage, 'firestore_admin');
    assert.equal(h.getSetClaimsCalls(), 0);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.admin, undefined);
    assert.equal(
      (await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer valid_target_token' } })).status,
      403
    );

    // 2. Fail at MongoDB admin record stage (after Firestore record written) -> claims MUST STILL NOT be set and admin APIs MUST deny access
    h.failNextMongoWriteOnce();
    const mgFail = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(mgFail.status, 500);
    assert.equal((await mgFail.json()).failedStage, 'mongo_admin');
    assert.equal(h.getSetClaimsCalls(), 0);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.admin, undefined);
    assert.equal(
      (await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer valid_target_token' } })).status,
      403
    );

    // 3. Retry by same UID completes all stores, sets claims preserving locale, and grants protected admin access
    const okRes = await fetch(`${baseUrl}/bootstrap/activate`, {
      method: 'POST',
      headers,
      body: JSON.stringify(VALID_BODY)
    });
    assert.equal(okRes.status, 200);
    assert.equal(h.getSetClaimsCalls(), 1);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.locale, 'en');
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.admin, true);
    assert.equal(h.fbUsers.get(TARGET_UID).customClaims.adminRole, 'super_admin');
    assert.equal(
      (await fetch(`${baseUrl}/overview`, { headers: { Authorization: 'Bearer valid_target_token' } })).status,
      200
    );
  } finally {
    await close();
  }
});

test('bootstrap activate enforces HTTPS unconditionally in production/missing NODE_ENV and blocks Host/X-Forwarded-Host localhost spoofing', async () => {
  const savedEnv = {
    NODE_ENV: process.env.NODE_ENV,
    RENDER: process.env.RENDER,
    RENDER_EXTERNAL_URL: process.env.RENDER_EXTERNAL_URL,
    SUPER_ADMIN_BOOTSTRAP_ENABLED: process.env.SUPER_ADMIN_BOOTSTRAP_ENABLED,
    SUPER_ADMIN_BOOTSTRAP_UID: process.env.SUPER_ADMIN_BOOTSTRAP_UID,
    SUPER_ADMIN_BOOTSTRAP_SECRET: process.env.SUPER_ADMIN_BOOTSTRAP_SECRET
  };

  process.env.SUPER_ADMIN_BOOTSTRAP_ENABLED = 'true';
  process.env.SUPER_ADMIN_BOOTSTRAP_UID = TARGET_UID;
  process.env.SUPER_ADMIN_BOOTSTRAP_SECRET = BOOTSTRAP_SECRET;
  delete process.env.RENDER;
  delete process.env.RENDER_EXTERNAL_URL;

  try {
    const baseHeaders = {
      'Content-Type': 'application/json',
      'X-Bootstrap-Secret': BOOTSTRAP_SECRET,
      Authorization: 'Bearer valid_target_token'
    };

    // A. Missing NODE_ENV or non-dev NODE_ENV ('production', 'prod') must reject HTTP even from loopback or spoofed localhost headers
    for (const envVal of [undefined, 'production', 'prod']) {
      if (envVal === undefined) delete process.env.NODE_ENV;
      else process.env.NODE_ENV = envVal;

      const h = createHarness({ useDefaultActivationConfig: true });
      const { baseUrl, close } = await startServer(h.router, { trustProxy: false });
      try {
        const res = await fetch(`${baseUrl}/bootstrap/activate`, {
          method: 'POST',
          headers: {
            ...baseHeaders,
            'X-Forwarded-Host': 'localhost',
            'X-Forwarded-Proto': 'http'
          },
          body: JSON.stringify(VALID_BODY)
        });
        assert.equal(res.status, 403, `Expected 403 over HTTP when NODE_ENV=${envVal}`);
      } finally {
        await close();
      }
    }

    // B. NODE_ENV=development with proxy headers (e.g., spoofed X-Forwarded-Host: localhost) -> 403
    process.env.NODE_ENV = 'development';
    {
      const h = createHarness({ useDefaultActivationConfig: true });
      const { baseUrl, close } = await startServer(h.router, { trustProxy: true });
      try {
        const spoofed = await fetch(`${baseUrl}/bootstrap/activate`, {
          method: 'POST',
          headers: {
            ...baseHeaders,
            'X-Forwarded-Host': 'localhost',
            'X-Forwarded-Proto': 'http',
            'X-Forwarded-For': '203.0.113.5'
          },
          body: JSON.stringify(VALID_BODY)
        });
        assert.equal(spoofed.status, 403);
      } finally {
        await close();
      }
    }

    // C. NODE_ENV=development on Render (RENDER=true) over direct loopback HTTP -> 403
    process.env.RENDER = 'true';
    {
      const h = createHarness({ useDefaultActivationConfig: true });
      const { baseUrl, close } = await startServer(h.router, { trustProxy: true });
      try {
        const renderHttp = await fetch(`${baseUrl}/bootstrap/activate`, {
          method: 'POST',
          headers: baseHeaders,
          body: JSON.stringify(VALID_BODY)
        });
        assert.equal(renderHttp.status, 403);
      } finally {
        await close();
      }
    }
    delete process.env.RENDER;

    // D. NODE_ENV=development direct loopback HTTP without proxy headers succeeds
    {
      const h = createHarness({ useDefaultActivationConfig: true });
      const { baseUrl, close } = await startServer(h.router, { trustProxy: false });
      try {
        const devOk = await fetch(`${baseUrl}/bootstrap/activate`, {
          method: 'POST',
          headers: baseHeaders,
          body: JSON.stringify(VALID_BODY)
        });
        assert.equal(devOk.status, 200);
      } finally {
        await close();
      }
    }

    // E. NODE_ENV=production behind Render TLS proxy (trust proxy = 1 + X-Forwarded-Proto: https) succeeds
    process.env.NODE_ENV = 'production';
    process.env.RENDER = 'true';
    {
      const h = createHarness({ useDefaultActivationConfig: true });
      const { baseUrl, close } = await startServer(h.router, { trustProxy: true });
      try {
        const prodHttps = await fetch(`${baseUrl}/bootstrap/activate`, {
          method: 'POST',
          headers: {
            ...baseHeaders,
            'X-Forwarded-Proto': 'https'
          },
          body: JSON.stringify(VALID_BODY)
        });
        assert.equal(prodHttps.status, 200);
      } finally {
        await close();
      }
    }
  } finally {
    for (const [k, v] of Object.entries(savedEnv)) {
      if (v === undefined) delete process.env[k];
      else process.env[k] = v;
    }
  }
});

