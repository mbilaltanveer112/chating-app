import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import admin from 'firebase-admin';
import { getFirestoreDb, initFirebaseAdmin } from './firebaseAdmin.js';
import { closeMongo, connectMongo } from './db.js';
import { isSmtpConfigured, sendPasswordResetEmail } from './mailer.js';
import { createAuthRouter } from './routes/auth.js';
import { createNotificationsRouter } from './routes/notifications.js';
import { createAdminRouter } from './routes/admin.js';
import { createMessagesRouter } from './routes/messages.js';
import { isMessageCryptoConfigured } from './messageCrypto.js';

async function start() {
  initFirebaseAdmin();
  const firestoreDb = getFirestoreDb();
  const { db } = await connectMongo();

  const app = express();
  app.set('trust proxy', 1);
  app.use(helmet());
  app.use(express.json({ limit: '64kb' }));

  const allowedOrigins = (process.env.ALLOWED_ORIGINS || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  app.use(
    cors({
      origin: allowedOrigins.length > 0 ? allowedOrigins : false
    })
  );

  const authLimiter = rateLimit({
    windowMs: 15 * 60 * 1000,
    max: 60,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: 'Too many authentication requests. Please try again later.' }
  });

  const adminLimiter = rateLimit({
    windowMs: 15 * 60 * 1000,
    max: 120,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: 'Too many admin requests. Please try again later.' }
  });

  const bootstrapLimiter = rateLimit({
    windowMs: 15 * 60 * 1000,
    max: 5,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: 'Too many bootstrap activation attempts. Please wait 15 minutes.' }
  });

  const notificationsLimiter = rateLimit({
    windowMs: 60 * 1000,
    max: 120,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: 'Too many notification requests. Please slow down.' }
  });

  const messagesLimiter = rateLimit({
    windowMs: 60 * 1000,
    max: 180,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: 'Too many message requests. Please slow down.' }
  });

  app.get('/health', (_req, res) => {
    res.json({
      ok: true,
      service: 'pulsechat-mongodb-auth',
      mongoConnected: true,
      smtpConfigured: isSmtpConfigured(),
      fcmPushEnabled: true,
      adminPanelEnabled: true,
      serverManagedEncryptionConfigured: isMessageCryptoConfigured()
    });
  });

  app.use(
    '/auth',
    authLimiter,
    createAuthRouter({
      usersCol: db.collection('users'),
      resetsCol: db.collection('password_resets'),
      firebaseAuth: admin.auth(),
      sendResetEmail: sendPasswordResetEmail,
      isSmtpConfigured,
      allowDevResetPreview: process.env.ALLOW_DEV_RESET_CODE_PREVIEW === 'true',
      adminAccountsCol: db.collection('admin_accounts'),
      firestoreDb,
      getBootstrapEnv: () => ({
        username: process.env.ADMIN_BOOTSTRAP_USERNAME || '',
        password: process.env.ADMIN_BOOTSTRAP_PASSWORD || '',
        displayName: process.env.ADMIN_BOOTSTRAP_DISPLAY_NAME || 'PulseChat Super Admin'
      })
    })
  );

  app.use('/admin/bootstrap/activate', bootstrapLimiter);

  app.use(
    '/admin',
    adminLimiter,
    createAdminRouter({
      adminAccountsCol: db.collection('admin_accounts'),
      fcmTokensCol: db.collection('fcm_tokens'),
      userConsentsCol: db.collection('user_consents'),
      bootstrapStateCol: db.collection('admin_bootstrap_state'),
      firebaseAuth: admin.auth(),
      firebaseMessaging: admin.messaging(),
      firestoreDb
    })
  );

  app.use(
    '/messages',
    messagesLimiter,
    createMessagesRouter({
      firebaseAuth: admin.auth(),
      firestoreDb,
      userConsentsCol: db.collection('user_consents')
    })
  );

  app.use(
    '/notifications',
    notificationsLimiter,
    createNotificationsRouter({
      fcmTokensCol: db.collection('fcm_tokens'),
      dispatchesCol: db.collection('notification_dispatches'),
      firebaseAuth: admin.auth(),
      firebaseMessaging: admin.messaging(),
      firestoreDb
    })
  );

  const port = Number(process.env.PORT || 8080);
  const server = app.listen(port, '0.0.0.0', () => {
    console.log(`PulseChat MongoDB Auth & Push server listening on port ${port}`);
  });

  const shutdown = async () => {
    server.close();
    await closeMongo();
    process.exit(0);
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

start().catch((err) => {
  console.error('Failed to start PulseChat MongoDB Auth server:', err);
  process.exit(1);
});
