import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DEFAULT_FIRESTORE_DATABASE_ID,
  resolveFirestoreDatabaseId
} from '../src/firebaseAdmin.js';
import {
  REQUIRED_ADMIN_UNIQUE_INDEXES,
  connectMongoReadOnly,
  verifyRequiredIndexesReadOnly
} from '../src/db.js';
import {
  BOOTSTRAP_STATE_KEY,
  parseArgs,
  runActivation
} from '../scripts/activate-super-admin.js';

const TARGET_UID = 'DA5tiaLJFBa6uFqVmQAQea3r8vz1';
const OTHER_UID = 'OtherUserUid9999999999999999';
const STRONG_PW = 'Strong#AdminPass2026';

function createFakeMongo({
  indexes = {
    admin_accounts: [
      { name: '_id_', key: { _id: 1 }, unique: false },
      { name: 'uniq_admin_username', key: { username: 1 }, unique: true },
      { name: 'uniq_admin_uid', key: { uid: 1 }, unique: true }
    ],
    admin_bootstrap_state: [
      { name: '_id_', key: { _id: 1 }, unique: false },
      { name: 'uniq_bootstrap_key', key: { key: 1 }, unique: true }
    ]
  },
  throwNamespaceNotFound = false,
  hooks = {},
  trace = []
} = {}) {
  const collections = new Map();
  let createIndexCalls = 0;
  let mongoWriteCalls = 0;
  let closeCalls = 0;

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

  function getUniqueFields(name) {
    if (name === 'admin_accounts') return ['uid', 'username'];
    if (name === 'admin_bootstrap_state') return ['key'];
    return [];
  }

  function ensureCol(name) {
    if (!collections.has(name)) collections.set(name, []);
    return collections.get(name);
  }

  function colApi(name) {
    const docs = ensureCol(name);
    const uniqueFields = getUniqueFields(name);
    return {
      _docs: docs,
      listIndexes() {
        return {
          async toArray() {
            if (throwNamespaceNotFound) {
              const err = new Error('ns does not exist');
              err.code = 26;
              err.codeName = 'NamespaceNotFound';
              throw err;
            }
            if (!(name in indexes)) {
              const err = new Error('ns does not exist');
              err.code = 26;
              err.codeName = 'NamespaceNotFound';
              throw err;
            }
            return [...indexes[name]];
          }
        };
      },
      async createIndex() {
        createIndexCalls += 1;
        throw new Error('createIndex must NEVER be called in read-only dry-run');
      },
      async findOne(query = {}) {
        const found = docs.find((d) => matches(d, query));
        return found ? { ...found } : null;
      },
      async insertOne(doc) {
        mongoWriteCalls += 1;
        if (hooks.onInsertOne) await hooks.onInsertOne(name, doc);
        for (const f of uniqueFields) {
          if (doc[f] !== undefined && docs.some((d) => d[f] === doc[f])) {
            const err = new Error(`Duplicate ${f}`);
            err.code = 11000;
            throw err;
          }
        }
        docs.push({ ...doc });
        if (name === 'admin_bootstrap_state') trace.push('bootstrap_lock');
        return { insertedId: doc.uid || doc.key || 'id' };
      },
      async updateOne(query, update, opts = {}) {
        mongoWriteCalls += 1;
        if (hooks.onUpdateOne) await hooks.onUpdateOne(name, query, update, opts);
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
          if (name === 'admin_accounts') trace.push('mongo_upsert');
          return { matchedCount: 0, modifiedCount: 0, upsertedCount: 1 };
        }
        if (update.$set) Object.assign(target, update.$set);
        if (update.$inc) {
          for (const [k, delta] of Object.entries(update.$inc)) {
            target[k] = (target[k] || 0) + delta;
          }
        }
        if (name === 'admin_accounts') trace.push('mongo_update');
        if (name === 'admin_bootstrap_state' && update.$set?.status === 'completed') {
          trace.push('bootstrap_completed');
        }
        return { matchedCount: 1, modifiedCount: 1 };
      },
      async deleteOne(query) {
        mongoWriteCalls += 1;
        const idx = docs.findIndex((d) => matches(d, query));
        if (idx >= 0) {
          docs.splice(idx, 1);
          return { deletedCount: 1 };
        }
        return { deletedCount: 0 };
      }
    };
  }

  const db = {
    collection: (name) => colApi(name)
  };
  const client = {
    async close() {
      closeCalls += 1;
    }
  };
  return {
    client,
    db,
    collections,
    stats: () => ({ createIndexCalls, mongoWriteCalls, closeCalls })
  };
}

function createFakeFirestore({ hooks = {}, trace = [] } = {}) {
  const store = new Map();
  let writeCalls = 0;

  const docApi = (path) => ({
    async get() {
      if (path.startsWith('admins/')) trace.push('firestore_get');
      const data = store.get(path);
      return { exists: Boolean(data), id: path.split('/').pop(), data: () => (data ? { ...data } : undefined) };
    },
    async set(val) {
      writeCalls += 1;
      if (hooks.onSet) await hooks.onSet(path, val);
      store.set(path, { ...val });
      if (path.startsWith('admins/')) trace.push('firestore_set');
      if (path.startsWith('admin_logs/')) trace.push('audit_log_write');
    },
    async update(val) {
      writeCalls += 1;
      if (hooks.onUpdate) await hooks.onUpdate(path, val);
      const prev = store.get(path) || {};
      store.set(path, { ...prev, ...val });
      if (path.startsWith('admins/')) trace.push('firestore_update');
    },
    async delete() {
      writeCalls += 1;
      if (hooks.onDelete) await hooks.onDelete(path);
      store.delete(path);
    }
  });

  const colApi = (colPath) => ({
    doc: (id) => docApi(`${colPath}/${id}`),
    where: (field, op, val) => ({
      async get() {
        const prefix = `${colPath}/`;
        const docs = [];
        for (const [k, v] of store.entries()) {
          if (k.startsWith(prefix) && !k.slice(prefix.length).includes('/')) {
            if (op === '==' && v[field] === val) {
              docs.push({ id: k.slice(prefix.length), exists: true, data: () => ({ ...v }) });
            }
          }
        }
        return { docs };
      }
    })
  });

  return {
    store,
    collection: (name) => colApi(name),
    stats: () => ({ writeCalls })
  };
}

function createFakeAuth({
  uid = TARGET_UID,
  disabled = false,
  email = 'owner@example.com',
  displayName = 'Owner',
  customClaims = { locale: 'ur' },
  hooks = {},
  trace = []
} = {}) {
  const users = new Map([
    [uid, { uid, disabled, email, displayName, customClaims: { ...customClaims } }]
  ]);
  let setClaimsCalls = 0;
  let revokeCalls = 0;

  return {
    users,
    async getUser(targetUid) {
      const u = users.get(targetUid);
      if (!u) {
        const err = new Error('User not found');
        err.code = 'auth/user-not-found';
        throw err;
      }
      if (hooks.onGetUser) await hooks.onGetUser(targetUid, u);
      return { ...u, customClaims: { ...u.customClaims } };
    },
    async setCustomUserClaims(targetUid, claims) {
      setClaimsCalls += 1;
      if (hooks.onSetClaims) await hooks.onSetClaims(targetUid, claims);
      const u = users.get(targetUid);
      if (u) u.customClaims = { ...claims };
      trace.push('set_claims');
    },
    async revokeRefreshTokens(targetUid) {
      revokeCalls += 1;
      if (hooks.onRevoke) await hooks.onRevoke(targetUid);
      trace.push('revoke_tokens');
    },
    stats: () => ({ setClaimsCalls, revokeCalls })
  };
}

function baseEnv(overrides = {}) {
  return {
    MONGODB_URI: 'mongodb://fake.local/pulsechat_auth',
    MONGODB_DB_NAME: 'pulsechat_auth',
    FIREBASE_DATABASE_ID: DEFAULT_FIRESTORE_DATABASE_ID,
    SUPER_ADMIN_BOOTSTRAP_UID: TARGET_UID,
    SUPER_ADMIN_LOGIN_PASSWORD: STRONG_PW,
    ...overrides
  };
}

test('resolveFirestoreDatabaseId rejects whitespace-only and invalid IDs without falling back to default', () => {
  assert.equal(resolveFirestoreDatabaseId({}), DEFAULT_FIRESTORE_DATABASE_ID);
  assert.equal(resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: '' }), DEFAULT_FIRESTORE_DATABASE_ID);
  assert.equal(resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: 'my-valid_db-1' }), 'my-valid_db-1');
  assert.throws(() => resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: '   ' }), /whitespace-only/);
  assert.throws(() => resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: '\t\n' }), /whitespace-only/);
  assert.throws(() => resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: ' db-with-space' }), /invalid/);
  assert.throws(() => resolveFirestoreDatabaseId({ FIREBASE_DATABASE_ID: 'bad/db/id' }), /invalid/);
});

test('verifyRequiredIndexesReadOnly reports missing/non-unique indexes and NamespaceNotFound without creating anything', async () => {
  const missingMongo = createFakeMongo({
    indexes: {
      admin_accounts: [{ name: 'username_non_unique', key: { username: 1 }, unique: false }]
    }
  });
  const report = await verifyRequiredIndexesReadOnly(missingMongo.db, REQUIRED_ADMIN_UNIQUE_INDEXES);
  assert.equal(report.ok, false);
  assert.equal(report.missing.length, 3);
  assert.equal(missingMongo.stats().createIndexCalls, 0);

  const emptyMongo = createFakeMongo({ throwNamespaceNotFound: true });
  const emptyReport = await verifyRequiredIndexesReadOnly(emptyMongo.db, REQUIRED_ADMIN_UNIQUE_INDEXES);
  assert.equal(emptyReport.ok, false);
  assert.equal(emptyReport.missing.length, 3);
  assert.equal(emptyReport.missing.every((m) => m.collectionExists === false), true);
});

test('connectMongoReadOnly closes client on connection failure and never creates indexes', async () => {
  let closed = false;
  class FailingMongoClient {
    async connect() {
      throw new Error('Network unreachable');
    }
    async close() {
      closed = true;
    }
  }
  await assert.rejects(
    () =>
      connectMongoReadOnly({
        uri: 'mongodb://fake.local/db',
        dbName: 'db',
        MongoClientClass: FailingMongoClient
      }),
    /Network unreachable/
  );
  assert.equal(closed, true);
});

test('--dry-run performs zero writes, creates zero indexes, and enforces MONGODB_URI and unique indexes', async () => {
  const mongo = createFakeMongo();
  const fs = createFakeFirestore();
  const auth = createFakeAuth();
  let closedClient = null;
  let connectWriteCalled = false;

  const summary = await runActivation({
    args: parseArgs(['--uid', TARGET_UID, '--username', 'owner@pulse', '--dry-run'], baseEnv()),
    env: baseEnv(),
    deps: {
      getAuth: () => auth,
      getDb: () => fs,
      connectMongoReadOnlyFn: async () => ({ client: mongo.client, db: mongo.db }),
      connectMongoFn: async () => {
        connectWriteCalled = true;
        throw new Error('connectMongo must not be called in dry-run');
      },
      closeMongoFn: async (c) => {
        closedClient = c;
        await c.close();
      }
    }
  });

  assert.equal(summary.ok, true);
  assert.equal(summary.writesPerformed, 0);
  assert.equal(summary.indexesCreated, 0);
  assert.equal(summary.indexesVerified, true);
  assert.equal(connectWriteCalled, false);
  assert.equal(mongo.stats().createIndexCalls, 0);
  assert.equal(mongo.stats().mongoWriteCalls, 0);
  assert.equal(fs.stats().writeCalls, 0);
  assert.equal(auth.stats().setClaimsCalls, 0);
  assert.equal(auth.stats().revokeCalls, 0);
  assert.equal(closedClient, mongo.client);
  assert.equal(mongo.stats().closeCalls, 1);

  // Missing MONGODB_URI must FAIL loudly (never silently skip)
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', TARGET_UID, '--dry-run'], baseEnv({ MONGODB_URI: '' })),
        env: baseEnv({ MONGODB_URI: '' }),
        deps: { getAuth: () => auth, getDb: () => fs }
      }),
    /MONGODB_URI is required/
  );

  // Missing required unique index fails dry-run report without creating indexes
  const badIndexMongo = createFakeMongo({ indexes: { admin_accounts: [] } });
  const badSummary = await runActivation({
    args: parseArgs(['--uid', TARGET_UID, '--dry-run'], baseEnv()),
    env: baseEnv(),
    deps: {
      getAuth: () => auth,
      getDb: () => fs,
      connectMongoReadOnlyFn: async () => ({ client: badIndexMongo.client, db: badIndexMongo.db }),
      closeMongoFn: async (c) => c.close()
    }
  });
  assert.equal(badSummary.ok, false);
  assert.equal(badSummary.indexesVerified, false);
  assert.equal(badSummary.missingIndexes.length, 3);
  assert.equal(badIndexMongo.stats().createIndexCalls, 0);
  assert.equal(badIndexMongo.stats().mongoWriteCalls, 0);

  // Unavailable MongoDB fails loudly instead of silently skipping
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', TARGET_UID, '--dry-run'], baseEnv()),
        env: baseEnv(),
        deps: {
          getAuth: () => auth,
          getDb: () => fs,
          connectMongoReadOnlyFn: async () => {
            throw new Error('MongoDB connection refused');
          }
        }
      }),
    /MongoDB connection refused/
  );
});

test('only configured SUPER_ADMIN_BOOTSTRAP_UID can activate and disabled accounts are rejected', async () => {
  const mongo = createFakeMongo();
  const fs = createFakeFirestore();
  const auth = createFakeAuth({ uid: OTHER_UID });

  // Mismatched UID rejected in dry-run
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', OTHER_UID, '--dry-run'], baseEnv()),
        env: baseEnv(),
        deps: { getAuth: () => auth, getDb: () => fs }
      }),
    /Unauthorized UID/
  );

  // Mismatched UID rejected in confirm
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', OTHER_UID, '--username', 'evil_admin', '--confirm'], baseEnv()),
        env: baseEnv(),
        deps: { getAuth: () => auth, getDb: () => fs }
      }),
    /Unauthorized UID/
  );

  // Unset SUPER_ADMIN_BOOTSTRAP_UID rejected in confirm
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', TARGET_UID, '--username', 'owner@pulse', '--confirm'], {}),
        env: baseEnv({ SUPER_ADMIN_BOOTSTRAP_UID: '' }),
        deps: { getAuth: () => auth, getDb: () => fs }
      }),
    /SUPER_ADMIN_BOOTSTRAP_UID must be set/
  );

  // Disabled Firebase Auth user rejected
  const disabledAuth = createFakeAuth({ disabled: true });
  await assert.rejects(
    () =>
      runActivation({
        args: parseArgs(['--uid', TARGET_UID, '--username', 'owner@pulse', '--confirm'], baseEnv()),
        env: baseEnv(),
        deps: {
          getAuth: () => disabledAuth,
          getDb: () => fs,
          connectMongoFn: async () => ({ client: mongo.client, db: mongo.db }),
          closeMongoFn: async (c) => c.close()
        }
      }),
    /disabled/
  );
  assert.equal(disabledAuth.stats().setClaimsCalls, 0);
  assert.equal(fs.stats().writeCalls, 0);
});

test('full activation enforces Firestore & MongoDB before claims, verifies all 3 stores, revokes tokens, marks completed, then logs', async () => {
  const trace = [];
  const mongo = createFakeMongo({ trace });
  const fs = createFakeFirestore({ trace });
  const auth = createFakeAuth({ trace });

  const result = await runActivation({
    args: parseArgs(
      ['--uid', TARGET_UID, '--username', 'Owner@Pulse', '--display-name', 'Owner', '--confirm'],
      baseEnv()
    ),
    env: baseEnv(),
    deps: {
      getAuth: () => auth,
      getDb: () => fs,
      connectMongoFn: async () => ({ client: mongo.client, db: mongo.db }),
      closeMongoFn: async (c) => c.close(),
      hashPassword: async () => 'argon2id_mock_hash',
      serverTimestamp: () => 'SERVER_TS'
    }
  });

  assert.equal(result.ok, true);
  assert.equal(result.uid, TARGET_UID);
  assert.equal(result.username, 'owner@pulse');
  assert.equal(result.bootstrapStateStatus, 'completed');
  assert.equal(result.claimsVerified, true);
  assert.equal(result.firestoreAdminVerified, true);
  assert.equal(result.mongoVerified, true);
  assert.equal(result.refreshTokensRevoked, true);
  assert.equal(JSON.stringify(result).includes(STRONG_PW), false);
  assert.equal(JSON.stringify(result).includes('argon2id_mock_hash'), false);

  // Confirm unrelated custom claims preserved
  assert.deepEqual(auth.users.get(TARGET_UID).customClaims, {
    locale: 'ur',
    admin: true,
    adminRole: 'super_admin',
    username: 'owner@pulse'
  });

  // Confirm strict ordering: lock -> firestore -> mongo -> set_claims -> revoke -> bootstrap_completed -> audit_log_write
  const idxLock = trace.indexOf('bootstrap_lock');
  const idxFsSet = trace.indexOf('firestore_set');
  const idxMongo = trace.indexOf('mongo_upsert');
  const idxClaims = trace.indexOf('set_claims');
  const idxRevoke = trace.indexOf('revoke_tokens');
  const idxComplete = trace.indexOf('bootstrap_completed');
  const idxAudit = trace.indexOf('audit_log_write');
  assert.ok(idxLock < idxFsSet && idxFsSet < idxMongo && idxMongo < idxClaims);
  assert.ok(idxClaims < idxRevoke && idxRevoke < idxComplete && idxComplete < idxAudit);
});

test('concurrent activation attempts allow only one winner and block repeats after completion', async () => {
  const mongo = createFakeMongo({
    hooks: {
      async onInsertOne(colName) {
        if (colName === 'admin_bootstrap_state') {
          await new Promise((r) => setTimeout(r, 10));
        }
      }
    }
  });
  const fs = createFakeFirestore();
  const auth = createFakeAuth();
  const deps = {
    getAuth: () => auth,
    getDb: () => fs,
    connectMongoFn: async () => ({ client: mongo.client, db: mongo.db }),
    closeMongoFn: async () => {},
    hashPassword: async () => 'argon2id_mock_hash',
    serverTimestamp: () => 'SERVER_TS'
  };
  const args = parseArgs(['--uid', TARGET_UID, '--username', 'owner@pulse', '--confirm'], baseEnv());

  const results = await Promise.allSettled([
    runActivation({ args, env: baseEnv(), deps }),
    runActivation({ args, env: baseEnv(), deps })
  ]);

  const fulfilled = results.filter((r) => r.status === 'fulfilled');
  const rejected = results.filter((r) => r.status === 'rejected');
  assert.equal(fulfilled.length, 1);
  assert.equal(rejected.length, 1);

  // Repeat after completion must fail
  await assert.rejects(
    () => runActivation({ args, env: baseEnv(), deps }),
    /already been completed/
  );
});

test('rollback restores prior Auth claims, Firestore doc, and MongoDB doc on failures at each stage', async () => {
  const stages = [
    'firestore_admin',
    'mongo_admin',
    'firebase_claims',
    'verification',
    'revoke_tokens',
    'finalize_state'
  ];

  for (const stage of stages) {
    const mongo = createFakeMongo({
      hooks: {
        async onUpdateOne(colName, _q, update) {
          if (stage === 'mongo_admin' && colName === 'admin_accounts' && update.$set?.role === 'super_admin') {
            throw new Error('Simulated Mongo write failure');
          }
          if (stage === 'finalize_state' && colName === 'admin_bootstrap_state' && update.$set?.status === 'completed') {
            throw new Error('Simulated finalize failure');
          }
        }
      }
    });
    const fs = createFakeFirestore({
      hooks: {
        async onSet(path) {
          if (stage === 'firestore_admin' && path === `admins/${TARGET_UID}`) {
            throw new Error('Simulated Firestore write failure');
          }
        },
        async onUpdate(path) {
          if (stage === 'firestore_admin' && path === `admins/${TARGET_UID}`) {
            throw new Error('Simulated Firestore update failure');
          }
        }
      }
    });
    let getUserCalls = 0;
    const auth = createFakeAuth({
      customClaims: { locale: 'en' },
      hooks: {
        async onSetClaims(_uid, claims) {
          if (stage === 'firebase_claims' && claims.admin === true) {
            throw new Error('Simulated Auth claims failure');
          }
        },
        async onGetUser(_uid, userObj) {
          getUserCalls += 1;
          // Trigger verification failure only on post-write readback (call 2)
          if (stage === 'verification' && getUserCalls === 2) {
            userObj.disabled = true;
          }
        },
        async onRevoke() {
          if (stage === 'revoke_tokens' && auth.stats().setClaimsCalls > 0) {
            // Only fail the activation revoke call, not the rollback revoke call
            const err = new Error('Simulated revoke failure');
            if (!auth._failedOnce) {
              auth._failedOnce = true;
              throw err;
            }
          }
        }
      }
    });

    await assert.rejects(
      () =>
        runActivation({
          args: parseArgs(['--uid', TARGET_UID, '--username', 'owner@pulse', '--confirm'], baseEnv()),
          env: baseEnv(),
          deps: {
            getAuth: () => auth,
            getDb: () => fs,
            connectMongoFn: async () => ({ client: mongo.client, db: mongo.db }),
            closeMongoFn: async (c) => c.close(),
            hashPassword: async () => 'argon2id_mock_hash',
            serverTimestamp: () => 'SERVER_TS'
          }
        }),
      (err) => {
        assert.equal(err.failedStage, stage, `Expected failedStage=${stage}, got ${err.failedStage}`);
        assert.equal(err.rolledBack, true, `Expected rolledBack=true at stage ${stage}`);
        return true;
      }
    );

    // After rollback: NO elevated claims, NO active Firestore admin, NO active Mongo admin, NO success audit logs, bootstrap state is 'failed'
    assert.deepEqual(auth.users.get(TARGET_UID).customClaims, { locale: 'en' });
    assert.equal(fs.store.has(`admins/${TARGET_UID}`), false);
    assert.equal(mongo.collections.get('admin_accounts').length, 0);
    const auditLogs = [...fs.store.keys()].filter((k) => k.startsWith('admin_logs/'));
    assert.equal(auditLogs.length, 0);
    const state = mongo.collections.get('admin_bootstrap_state').find((d) => d.key === BOOTSTRAP_STATE_KEY);
    assert.equal(state?.status, 'failed');
    assert.equal(state?.lastErrorStage, stage);
  }
});
