import { MongoClient } from 'mongodb';

let client = null;
let database = null;

export const REQUIRED_ADMIN_UNIQUE_INDEXES = [
  { collection: 'admin_accounts', name: 'uniq_admin_username', key: { username: 1 }, unique: true },
  { collection: 'admin_accounts', name: 'uniq_admin_uid', key: { uid: 1 }, unique: true },
  { collection: 'admin_bootstrap_state', name: 'uniq_bootstrap_key', key: { key: 1 }, unique: true }
];

function getMongoConfig() {
  const uri = (process.env.MONGODB_URI || '').trim();
  if (!uri) {
    throw new Error('MONGODB_URI is required. Add your MongoDB Atlas connection string to .env.');
  }
  const dbName = (process.env.MONGODB_DB_NAME || 'pulsechat_auth').trim() || 'pulsechat_auth';
  return { uri, dbName };
}

function keysMatch(actual = {}, expected = {}) {
  const aEntries = Object.entries(actual);
  const eEntries = Object.entries(expected);
  if (aEntries.length !== eEntries.length) return false;
  return eEntries.every(([k, v], i) => aEntries[i][0] === k && aEntries[i][1] === v);
}

export async function verifyRequiredIndexesReadOnly(db, specs = REQUIRED_ADMIN_UNIQUE_INDEXES) {
  const checked = [];
  const missing = [];
  const cache = new Map();

  for (const spec of specs) {
    if (!cache.has(spec.collection)) {
      try {
        const list = await db.collection(spec.collection).listIndexes().toArray();
        cache.set(spec.collection, { exists: true, indexes: list });
      } catch (err) {
        if (err?.code === 26 || err?.codeName === 'NamespaceNotFound') {
          cache.set(spec.collection, { exists: false, indexes: [] });
        } else {
          throw err;
        }
      }
    }

    const colInfo = cache.get(spec.collection);
    const matched = colInfo.indexes.find(
      (idx) => keysMatch(idx.key, spec.key) && Boolean(idx.unique) === Boolean(spec.unique)
    );
    const result = {
      collection: spec.collection,
      expectedName: spec.name,
      key: spec.key,
      unique: Boolean(spec.unique),
      collectionExists: colInfo.exists,
      present: Boolean(matched),
      actualName: matched?.name || null
    };
    checked.push(result);
    if (!matched) {
      missing.push(result);
    }
  }

  return {
    ok: missing.length === 0,
    checked,
    missing
  };
}

export async function connectMongoReadOnly({
  uri: explicitUri = undefined,
  dbName: explicitDbName = undefined,
  MongoClientClass = MongoClient
} = {}) {
  const uri = explicitUri !== undefined ? String(explicitUri || '').trim() : getMongoConfig().uri;
  if (!uri) {
    throw new Error('MONGODB_URI is required. Add your MongoDB Atlas connection string to .env.');
  }
  const dbName =
    explicitDbName !== undefined
      ? String(explicitDbName || 'pulsechat_auth').trim() || 'pulsechat_auth'
      : (process.env.MONGODB_DB_NAME || 'pulsechat_auth').trim() || 'pulsechat_auth';

  const roClient = new MongoClientClass(uri, {
    maxPoolSize: 5,
    serverSelectionTimeoutMS: 8000
  });
  try {
    await roClient.connect();
    const roDb = roClient.db(dbName);
    return { client: roClient, db: roDb };
  } catch (err) {
    await roClient.close().catch(() => {});
    throw err;
  }
}

export async function connectMongo() {
  if (database) {
    return { client, db: database };
  }

  const { uri, dbName } = getMongoConfig();
  const nextClient = new MongoClient(uri, {
    maxPoolSize: 10,
    serverSelectionTimeoutMS: 8000
  });

  try {
    await nextClient.connect();
    const nextDb = nextClient.db(dbName);

    const usersCol = nextDb.collection('users');
    await usersCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_username' });
    await usersCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_uid' });
    await usersCol.createIndex(
      { recoveryEmail: 1 },
      { unique: true, sparse: true, name: 'uniq_recovery_email' }
    );

    const resetsCol = nextDb.collection('password_resets');
    await resetsCol.createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0, name: 'ttl_password_resets' });
    await resetsCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_reset_username' });

    const fcmTokensCol = nextDb.collection('fcm_tokens');
    await fcmTokensCol.createIndex({ uid: 1, deviceId: 1 }, { unique: true, name: 'uniq_fcm_uid_device' });
    await fcmTokensCol.createIndex({ token: 1 }, { unique: true, name: 'uniq_fcm_token' });
    await fcmTokensCol.createIndex({ uid: 1 }, { name: 'idx_fcm_uid' });

    const dispatchesCol = nextDb.collection('notification_dispatches');
    await dispatchesCol.createIndex({ dedupKey: 1 }, { unique: true, name: 'uniq_dispatch_dedup' });
    await dispatchesCol.createIndex(
      { createdAt: 1 },
      { expireAfterSeconds: 86400, name: 'ttl_notification_dispatches' }
    );

    const adminAccountsCol = nextDb.collection('admin_accounts');
    await adminAccountsCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_admin_username' });
    await adminAccountsCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_admin_uid' });
    await adminAccountsCol.createIndex({ role: 1, status: 1 }, { name: 'idx_admin_role_status' });

    const userConsentsCol = nextDb.collection('user_consents');
    await userConsentsCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_consent_uid' });

    const bootstrapStateCol = nextDb.collection('admin_bootstrap_state');
    await bootstrapStateCol.createIndex({ key: 1 }, { unique: true, name: 'uniq_bootstrap_key' });

    client = nextClient;
    database = nextDb;
    return { client, db: database };
  } catch (err) {
    await nextClient.close().catch(() => {});
    if (client === nextClient) {
      client = null;
      database = null;
    }
    throw err;
  }
}

export async function closeMongo(targetClient = null) {
  if (targetClient) {
    try {
      await targetClient.close();
    } finally {
      if (client === targetClient) {
        client = null;
        database = null;
      }
    }
    return;
  }

  const activeClient = client;
  if (activeClient) {
    try {
      await activeClient.close();
    } finally {
      client = null;
      database = null;
    }
  }
}

