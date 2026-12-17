import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildMergedAdminClaims,
  handleAdminRoleDocWrite,
  handleAdminWhitelistWrite,
  handleSyncAdminClaimsCallable,
  syncUserAdminClaims,
} from '../src/claimsSync.js';

function createMockEnv({ users = [], whitelist = {}, admins = {} } = {}) {
  const userMap = new Map();
  for (const u of users) {
    userMap.set(u.uid, {
      uid: u.uid,
      email: u.email || null,
      emailVerified: Boolean(u.emailVerified),
      displayName: u.displayName || '',
      customClaims: u.customClaims ? { ...u.customClaims } : undefined,
    });
  }

  const collections = {
    admin_whitelist: new Map(Object.entries(whitelist).map(([k, v]) => [k, { ...v }])),
    admins: new Map(Object.entries(admins).map(([k, v]) => [k, { ...v }])),
    admin_activity_logs: new Map(),
    security_events: new Map(),
  };

  const revokedTokensFor = [];

  const auth = {
    async getUser(uid) {
      const user = userMap.get(uid);
      if (!user) {
        const err = new Error(`No user ${uid}`);
        err.code = 'auth/user-not-found';
        throw err;
      }
      return { ...user, customClaims: user.customClaims ? { ...user.customClaims } : undefined };
    },
    async getUserByEmail(email) {
      const norm = String(email).trim().toLowerCase();
      for (const user of userMap.values()) {
        if ((user.email || '').toLowerCase() === norm) {
          return { ...user, customClaims: user.customClaims ? { ...user.customClaims } : undefined };
        }
      }
      const err = new Error(`No user for ${email}`);
      err.code = 'auth/user-not-found';
      throw err;
    },
    async setCustomUserClaims(uid, claims) {
      const user = userMap.get(uid);
      if (!user) throw new Error(`Missing user ${uid}`);
      user.customClaims = claims ? { ...claims } : undefined;
    },
    async revokeRefreshTokens(uid) {
      revokedTokensFor.push(uid);
    },
  };

  function makeCollection(name) {
    if (!collections[name]) collections[name] = new Map();
    const store = collections[name];

    function queryWithFilters(filters = []) {
      return {
        where(field, op, value) {
          return queryWithFilters([...filters, { field, op, value }]);
        },
        async get() {
          const docs = [];
          for (const [id, data] of store.entries()) {
            const matched = filters.every(({ field, value }) => data[field] === value);
            if (matched) {
              docs.push({ id, exists: true, data: () => ({ ...data }) });
            }
          }
          return { docs };
        },
      };
    }

    return {
      where(field, op, value) {
        return queryWithFilters([{ field, op, value }]);
      },
      doc(id) {
        return {
          async get() {
            const data = store.get(id);
            return {
              id,
              exists: Boolean(data),
              data: () => (data ? { ...data } : undefined),
            };
          },
          async set(payload, options) {
            const existing = store.get(id) || {};
            const next = options?.merge ? { ...existing, ...payload } : { ...payload };
            store.set(id, next);
          },
        };
      },
    };
  }

  const db = {
    collection: makeCollection,
  };

  const FieldValue = {
    serverTimestamp: () => 'SERVER_TIMESTAMP',
  };

  const warnings = [];
  const logger = {
    info: () => {},
    warn: (msg) => warnings.push(msg),
    error: () => {},
  };

  return {
    deps: { auth, db, FieldValue, logger },
    userMap,
    collections,
    revokedTokensFor,
    warnings,
  };
}

test('buildMergedAdminClaims preserves unrelated username claim and sets admin/adminRole', () => {
  const granted = buildMergedAdminClaims({ username: 'rizwa_admin' }, 'super_admin');
  assert.deepEqual(granted, {
    username: 'rizwa_admin',
    admin: true,
    adminRole: 'super_admin',
  });

  const revoked = buildMergedAdminClaims(granted, null);
  assert.deepEqual(revoked, {
    username: 'rizwa_admin',
    admin: false,
  });
});

test('onAdminWhitelistWritten grants claims by UID while preserving username claim and syncing /admins', async () => {
  const env = createMockEnv({
    users: [{ uid: 'uid_1', email: 'mod@pulsechat.app', emailVerified: true, customClaims: { username: 'mod_user' } }],
    whitelist: {
      entry_1: { uid: 'uid_1', role: 'moderator', active: true, displayName: 'Sara Mod' },
    },
  });

  const res = await handleAdminWhitelistWrite(env.deps, {
    entryId: 'entry_1',
    beforeData: null,
    afterData: env.collections.admin_whitelist.get('entry_1'),
  });

  assert.equal(res.status, 'processed');
  assert.deepEqual(env.userMap.get('uid_1').customClaims, {
    username: 'mod_user',
    admin: true,
    adminRole: 'moderator',
  });
  assert.equal(env.collections.admins.get('uid_1').role, 'moderator');
  assert.equal(env.collections.admins.get('uid_1').active, true);
  assert.equal(env.collections.admin_activity_logs.size, 1);
  assert.equal(env.collections.security_events.size, 1);
});

test('email-based whitelist entry grants claims ONLY when emailVerified === true', async () => {
  const env = createMockEnv({
    users: [
      { uid: 'unverified_u', email: 'boss@pulsechat.app', emailVerified: false },
      { uid: 'verified_u', email: 'verified@pulsechat.app', emailVerified: true },
    ],
    whitelist: {
      e_unverified: { email: 'boss@pulsechat.app', role: 'super_admin', active: true },
      e_verified: { email: 'verified@pulsechat.app', role: 'admin', active: true },
    },
  });

  await syncUserAdminClaims(env.deps, 'unverified_u');
  assert.equal(env.userMap.get('unverified_u').customClaims, undefined);
  assert.equal(env.warnings.length, 1);

  const verifiedRes = await syncUserAdminClaims(env.deps, 'verified_u');
  assert.equal(verifiedRes.status, 'granted');
  assert.deepEqual(env.userMap.get('verified_u').customClaims, {
    admin: true,
    adminRole: 'admin',
  });
  assert.equal(env.collections.admin_whitelist.get('e_verified').lastSyncedUid, 'verified_u');
});

test('deactivating or deleting whitelist entry revokes admin claims, refresh tokens, and /admins doc', async () => {
  const env = createMockEnv({
    users: [
      {
        uid: 'uid_2',
        customClaims: { username: 'ops', admin: true, adminRole: 'admin' },
      },
    ],
    whitelist: {
      entry_2: { uid: 'uid_2', role: 'admin', active: false },
    },
    admins: {
      uid_2: { uid: 'uid_2', role: 'admin', active: true, status: 'active', whitelistManaged: true },
    },
  });

  const res = await handleAdminWhitelistWrite(env.deps, {
    entryId: 'entry_2',
    beforeData: { uid: 'uid_2', role: 'admin', active: true },
    afterData: env.collections.admin_whitelist.get('entry_2'),
  });

  assert.equal(res.results[0].status, 'revoked');
  assert.deepEqual(env.userMap.get('uid_2').customClaims, {
    username: 'ops',
    admin: false,
  });
  assert.deepEqual(env.revokedTokensFor, ['uid_2']);
  assert.equal(env.collections.admins.get('uid_2').active, false);
  assert.equal(env.collections.admins.get('uid_2').status, 'suspended');
});

test('highest privilege role wins when multiple active whitelist entries match a user', async () => {
  const env = createMockEnv({
    users: [{ uid: 'uid_multi', email: 'lead@pulsechat.app', emailVerified: true }],
    whitelist: {
      by_uid: { uid: 'uid_multi', role: 'support_agent', active: true },
      by_email: { email: 'lead@pulsechat.app', role: 'super_admin', active: true },
    },
  });

  const res = await syncUserAdminClaims(env.deps, 'uid_multi');
  assert.equal(res.role, 'super_admin');
  assert.deepEqual(env.userMap.get('uid_multi').customClaims, {
    admin: true,
    adminRole: 'super_admin',
  });
});

test('syncAdminClaims callable requires auth and blocks non-super-admins from syncing other users', async () => {
  const env = createMockEnv({
    users: [
      { uid: 'normal_u', email: 'user@pulsechat.app', emailVerified: true },
      { uid: 'target_u', email: 'mod@pulsechat.app', emailVerified: true },
      { uid: 'super_u', customClaims: { admin: true, adminRole: 'super_admin' } },
    ],
    whitelist: {
      w_target: { uid: 'target_u', role: 'moderator', active: true },
    },
  });

  await assert.rejects(
    () => handleSyncAdminClaimsCallable(env.deps, { authContext: null, data: {} }),
    (err) => err.code === 'unauthenticated'
  );

  await assert.rejects(
    () =>
      handleSyncAdminClaimsCallable(env.deps, {
        authContext: { uid: 'normal_u', token: { admin: false } },
        data: { targetUid: 'target_u' },
      }),
    (err) => err.code === 'permission-denied'
  );

  // Normal user syncing self returns isAdmin: false cleanly
  const selfRes = await handleSyncAdminClaimsCallable(env.deps, {
    authContext: { uid: 'normal_u', token: {} },
    data: {},
  });
  assert.equal(selfRes.isAdmin, false);
  assert.equal(selfRes.adminRole, null);

  // Super Admin syncing target_u succeeds
  const superSync = await handleSyncAdminClaimsCallable(env.deps, {
    authContext: { uid: 'super_u', token: { admin: true, adminRole: 'super_admin' } },
    data: { targetUid: 'target_u' },
  });
  assert.equal(superSync.isAdmin, true);
  assert.equal(superSync.adminRole, 'moderator');
});

test('handleAdminRoleDocWrite never grants claims on active /admins/{uid} write and revokes when suspended', async () => {
  const env = createMockEnv({
    users: [
      { uid: 'uid_partial', customClaims: { locale: 'en' } },
      { uid: 'uid_doc', customClaims: { admin: true, adminRole: 'moderator' } },
    ],
  });

  // Writing active /admins/{uid} must NOT grant admin claims independently
  const grantAttempt = await handleAdminRoleDocWrite(env.deps, {
    userId: 'uid_partial',
    afterData: { uid: 'uid_partial', role: 'super_admin', active: true, status: 'active' },
  });
  assert.equal(grantAttempt.status, 'ignored_grant_disabled');
  assert.equal(grantAttempt.admin, false);
  assert.deepEqual(env.userMap.get('uid_partial').customClaims, { locale: 'en' });

  // Suspending or deleting /admins/{uid} still revokes existing claims and refresh tokens
  const res = await handleAdminRoleDocWrite(env.deps, {
    userId: 'uid_doc',
    afterData: { uid: 'uid_doc', role: 'moderator', active: false, status: 'suspended' },
  });

  assert.equal(res.status, 'revoked');
  assert.equal(env.userMap.get('uid_doc').customClaims.admin, false);
  assert.deepEqual(env.revokedTokensFor, ['uid_doc']);
});
