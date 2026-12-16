import { MongoClient } from 'mongodb';

let client = null;
let database = null;

export async function connectMongo() {
  if (database) {
    return { client, db: database };
  }

  const uri = (process.env.MONGODB_URI || '').trim();
  if (!uri) {
    throw new Error('MONGODB_URI is required. Add your MongoDB Atlas connection string to .env.');
  }

  const dbName = (process.env.MONGODB_DB_NAME || 'pulsechat_auth').trim() || 'pulsechat_auth';
  client = new MongoClient(uri, {
    maxPoolSize: 10,
    serverSelectionTimeoutMS: 8000
  });

  await client.connect();
  database = client.db(dbName);

  const usersCol = database.collection('users');
  await usersCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_username' });
  await usersCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_uid' });
  await usersCol.createIndex(
    { recoveryEmail: 1 },
    { unique: true, sparse: true, name: 'uniq_recovery_email' }
  );

  const resetsCol = database.collection('password_resets');
  await resetsCol.createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0, name: 'ttl_password_resets' });
  await resetsCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_reset_username' });

  const fcmTokensCol = database.collection('fcm_tokens');
  await fcmTokensCol.createIndex({ uid: 1, deviceId: 1 }, { unique: true, name: 'uniq_fcm_uid_device' });
  await fcmTokensCol.createIndex({ token: 1 }, { unique: true, name: 'uniq_fcm_token' });
  await fcmTokensCol.createIndex({ uid: 1 }, { name: 'idx_fcm_uid' });

  const dispatchesCol = database.collection('notification_dispatches');
  await dispatchesCol.createIndex({ dedupKey: 1 }, { unique: true, name: 'uniq_dispatch_dedup' });
  await dispatchesCol.createIndex(
    { createdAt: 1 },
    { expireAfterSeconds: 86400, name: 'ttl_notification_dispatches' }
  );

  const adminAccountsCol = database.collection('admin_accounts');
  await adminAccountsCol.createIndex({ username: 1 }, { unique: true, name: 'uniq_admin_username' });
  await adminAccountsCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_admin_uid' });
  await adminAccountsCol.createIndex({ role: 1, status: 1 }, { name: 'idx_admin_role_status' });

  const userConsentsCol = database.collection('user_consents');
  await userConsentsCol.createIndex({ uid: 1 }, { unique: true, name: 'uniq_consent_uid' });

  const bootstrapStateCol = database.collection('admin_bootstrap_state');
  await bootstrapStateCol.createIndex({ key: 1 }, { unique: true, name: 'uniq_bootstrap_key' });

  return { client, db: database };
}

export async function closeMongo() {
  if (client) {
    await client.close();
    client = null;
    database = null;
  }
}
