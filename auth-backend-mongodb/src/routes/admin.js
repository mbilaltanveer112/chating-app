import crypto from 'node:crypto';
import express from 'express';
import argon2 from 'argon2';
import { FieldValue, Timestamp } from 'firebase-admin/firestore';
import {
  VALID_ADMIN_ROLES,
  validateAdminRole,
  validateAdminUsername,
  validateDisplayName,
  validateEmail,
  validatePasswordStrength
} from '../validators.js';
import { validateFcmToken } from './notifications.js';
import {
  ENCRYPTION_MODE_LEGACY_E2EE_V1,
  ENCRYPTION_MODE_SERVER_V1,
  ENCRYPTION_MODE_UNRECOVERABLE_LEGACY,
  classifyMessageEncryptionMode,
  decodeLegacyKeyBackupMaterial,
  decryptLegacyE2eeMessage,
  decryptMessageEnvelope,
  encryptMessageEnvelope,
  getActiveKeyConfig,
  isMessageCryptoConfigured
} from '../messageCrypto.js';

const MAX_FAILED_ATTEMPTS = 5;
const LOCKOUT_MS = 15 * 60 * 1000;
const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;
const VALID_AUDIENCES = new Set(['all', 'online', 'group', 'selected']);
const PERMANENT_INVALID_TOKEN_CODES = new Set([
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token',
  'messaging/invalid-argument'
]);

function sha256Buffer(value) {
  return crypto.createHash('sha256').update(String(value)).digest();
}

function timingSafePasswordMatch(expectedPlain, providedPlain) {
  if (!expectedPlain || !providedPlain) return false;
  return crypto.timingSafeEqual(sha256Buffer(expectedPlain), sha256Buffer(providedPlain));
}

export async function defaultHashAdminPassword(password) {
  return argon2.hash(password, {
    type: argon2.argon2id,
    memoryCost: 65536,
    timeCost: 3,
    parallelism: 1
  });
}

export async function defaultVerifyAdminPassword(hash, password) {
  return argon2.verify(hash, password);
}

function sanitizeAdminPublic(doc) {
  if (!doc) return null;
  return {
    uid: doc.uid || '',
    username: doc.username || '',
    displayName: doc.displayName || doc.username || 'Admin',
    email: doc.email || '',
    role: doc.role || 'moderator',
    status: doc.status || 'active',
    lastLoginAtEpochMs: doc.lastLoginAt ? new Date(doc.lastLoginAt).getTime() : 0,
    createdAtEpochMs: doc.createdAt ? new Date(doc.createdAt).getTime() : 0
  };
}

export function createAdminRouter({
  adminAccountsCol,
  fcmTokensCol,
  userConsentsCol = null,
  bootstrapStateCol = null,
  firebaseAuth,
  firebaseMessaging = null,
  firestoreDb = null,
  hashPassword = defaultHashAdminPassword,
  verifyPassword = defaultVerifyAdminPassword,
  getKeyConfig = () => getActiveKeyConfig(),
  isCryptoConfigured = () => isMessageCryptoConfigured(),
  getBootstrapEnv = () => ({
    username: process.env.ADMIN_BOOTSTRAP_USERNAME || '',
    password: process.env.ADMIN_BOOTSTRAP_PASSWORD || '',
    displayName: process.env.ADMIN_BOOTSTRAP_DISPLAY_NAME || 'PulseChat Super Admin'
  }),
  getActivationConfig = () => {
    const nodeEnv = String(process.env.NODE_ENV || '').trim().toLowerCase();
    const onRender = Boolean(process.env.RENDER || process.env.RENDER_EXTERNAL_URL);
    return {
      enabled: String(process.env.SUPER_ADMIN_BOOTSTRAP_ENABLED || '').trim().toLowerCase() === 'true',
      uid: String(process.env.SUPER_ADMIN_BOOTSTRAP_UID || '').trim(),
      secret: String(process.env.SUPER_ADMIN_BOOTSTRAP_SECRET || ''),
      requireHttps: true,
      allowLocalHttp: !onRender && (nodeEnv === 'development' || nodeEnv === 'test')
    };
  },
  serverTimestamp = () => FieldValue.serverTimestamp(),
  timestampFromDate = (d) => Timestamp.fromDate(d)
}) {
  const router = express.Router();

  async function writeActivityLog({
    adminUid,
    adminName,
    adminRole,
    action,
    targetType,
    targetId,
    details = ''
  }) {
    if (!firestoreDb) return;
    try {
      const logId = `log_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
      const cleanAdminUid = String(adminUid || '').slice(0, 128);
      const cleanAdminName = String(adminName || 'Admin').slice(0, 60);
      const cleanAdminRole = VALID_ADMIN_ROLES.has(adminRole) ? adminRole : 'admin';
      const cleanAction = String(action || 'ADMIN_ACTION').slice(0, 64);
      const cleanTargetType = String(targetType || 'system').slice(0, 40);
      const cleanTargetId = String(targetId || 'system').slice(0, 128);
      const cleanDetails = String(details || '').slice(0, 500);
      const ts = serverTimestamp();

      await Promise.all([
        firestoreDb.collection('admin_logs').doc(logId).set({
          adminUid: cleanAdminUid,
          actionType: cleanAction,
          timestamp: ts,
          targetDocumentId: cleanTargetId,
          targetCollection: cleanTargetType,
          adminName: cleanAdminName,
          adminRole: cleanAdminRole,
          details: cleanDetails
        }),
        firestoreDb.collection('admin_activity_logs').doc(logId).set({
          adminUid: cleanAdminUid,
          adminName: cleanAdminName,
          adminRole: cleanAdminRole,
          action: cleanAction,
          targetType: cleanTargetType,
          targetId: cleanTargetId,
          details: cleanDetails,
          createdAt: ts
        })
      ]);
    } catch {
      // Best-effort audit write
    }
  }

  async function writeSecurityEvent({
    eventType,
    severity = 'info',
    actorUid = '',
    targetUid = '',
    description = ''
  }) {
    if (!firestoreDb) return;
    try {
      const eventId = `sec_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
      await firestoreDb.collection('security_events').doc(eventId).set({
        eventType: String(eventType || 'SECURITY_NOTICE').slice(0, 64),
        severity: ['info', 'warning', 'critical'].includes(severity) ? severity : 'info',
        actorUid: String(actorUid || '').slice(0, 128),
        targetUid: String(targetUid || '').slice(0, 128),
        description: String(description || '').slice(0, 500),
        createdAt: serverTimestamp()
      });
    } catch {
      // Best-effort security event write
    }
  }

  async function syncFirestoreAdminRecord({ uid, username, displayName, role, active = true }) {
    if (!firestoreDb) {
      const err = new Error('Firestore Admin is not configured.');
      err.statusCode = 503;
      throw err;
    }
    const ref = firestoreDb.collection('admins').doc(uid);
    const snap = await ref.get();
    const isActive = Boolean(active);
    const payload = {
      uid,
      username: String(username || '').slice(0, 50),
      displayName: String(displayName || 'PulseChat Admin').slice(0, 50),
      role: VALID_ADMIN_ROLES.has(role) ? role : 'admin',
      active: isActive,
      status: isActive ? 'active' : 'suspended',
      updatedAt: serverTimestamp()
    };
    if (snap && snap.exists) {
      await ref.update(payload);
    } else {
      await ref.set({ ...payload, createdAt: serverTimestamp() });
    }
  }

  async function syncAdminSessionClaims({ uid, username, role }) {
    if (!firestoreDb || !adminAccountsCol) {
      const err = new Error('Admin authorization store is unavailable.');
      err.statusCode = 503;
      throw err;
    }

    let mongoAdmin;
    let fsSnap;
    try {
      [mongoAdmin, fsSnap] = await Promise.all([
        adminAccountsCol.findOne({ uid }, { projection: { passwordHash: 0 } }),
        firestoreDb.collection('admins').doc(uid).get()
      ]);
    } catch {
      const err = new Error('Unable to verify administrator records. Failing closed.');
      err.statusCode = 503;
      throw err;
    }

    if (!mongoAdmin || mongoAdmin.uid !== uid || String(mongoAdmin.status || '').toLowerCase() !== 'active') {
      const err = new Error('Active MongoDB admin record is required.');
      err.statusCode = 403;
      throw err;
    }
    if (!VALID_ADMIN_ROLES.has(mongoAdmin.role) || mongoAdmin.role !== role) {
      const err = new Error('MongoDB admin role mismatch.');
      err.statusCode = 403;
      throw err;
    }

    if (!fsSnap || !fsSnap.exists) {
      const err = new Error('Active Firestore admin record is required.');
      err.statusCode = 403;
      throw err;
    }
    const fsData = fsSnap.data() || {};
    if (fsData.uid !== undefined && fsData.uid !== uid) {
      const err = new Error('Firestore admin record UID mismatch.');
      err.statusCode = 403;
      throw err;
    }
    if (fsData.active !== true || String(fsData.status || 'active').toLowerCase() === 'suspended') {
      const err = new Error('Firestore admin record is inactive or suspended.');
      err.statusCode = 403;
      throw err;
    }
    if (!VALID_ADMIN_ROLES.has(fsData.role) || fsData.role !== role) {
      const err = new Error('Firestore admin role mismatch.');
      err.statusCode = 403;
      throw err;
    }

    let fbUser;
    try {
      fbUser = await firebaseAuth.getUser(uid);
    } catch {
      const err = new Error('Firebase Authentication account for admin was not found.');
      err.statusCode = 403;
      throw err;
    }
    if (fbUser?.disabled) {
      const err = new Error('Firebase Authentication account for admin is disabled.');
      err.statusCode = 403;
      throw err;
    }

    const existingClaims =
      fbUser?.customClaims && typeof fbUser.customClaims === 'object' ? { ...fbUser.customClaims } : {};
    const mergedClaims = {
      ...existingClaims,
      admin: true,
      adminRole: role,
      username
    };
    if (Buffer.byteLength(JSON.stringify(mergedClaims), 'utf8') > 1000) {
      const err = new Error('Merged Firebase custom claims exceed 1000-byte limit.');
      err.statusCode = 400;
      throw err;
    }

    await firebaseAuth.setCustomUserClaims(uid, mergedClaims);
    return firebaseAuth.createCustomToken(uid, mergedClaims);
  }

  async function requireAdminBearer(req, res, allowedRoles = null) {
    const header = String(req.headers.authorization || '');
    if (!header.startsWith('Bearer ')) {
      res.status(401).json({ error: 'Missing Authorization Bearer token.' });
      return null;
    }
    const idToken = header.slice('Bearer '.length).trim();
    if (!idToken) {
      res.status(401).json({ error: 'Invalid Authorization Bearer token.' });
      return null;
    }
    let decoded;
    try {
      decoded = await firebaseAuth.verifyIdToken(idToken, true);
    } catch {
      res.status(401).json({ error: 'Admin session expired or revoked. Please sign in again.' });
      return null;
    }

    if (decoded.admin !== true) {
      res.status(403).json({ error: 'Valid Firebase admin claim is required.' });
      return null;
    }
    const claimRole = typeof decoded.adminRole === 'string' ? decoded.adminRole : '';
    if (!VALID_ADMIN_ROLES.has(claimRole)) {
      res.status(403).json({ error: 'Valid Firebase adminRole claim is required.' });
      return null;
    }

    if (!adminAccountsCol || !firestoreDb) {
      res.status(503).json({ error: 'Admin authorization store is unavailable.' });
      return null;
    }

    let mongoAdmin;
    let fsSnap;
    try {
      [mongoAdmin, fsSnap] = await Promise.all([
        adminAccountsCol.findOne({ uid: decoded.uid }, { projection: { passwordHash: 0 } }),
        firestoreDb.collection('admins').doc(decoded.uid).get()
      ]);
    } catch {
      res.status(503).json({ error: 'Unable to verify administrator records. Failing closed.' });
      return null;
    }

    if (!fsSnap || !fsSnap.exists) {
      res.status(403).json({ error: 'Active Firestore admin record is required.' });
      return null;
    }
    const fsData = fsSnap.data() || {};
    if (fsData.uid !== undefined && fsData.uid !== decoded.uid) {
      res.status(403).json({ error: 'Firestore admin record UID mismatch.' });
      return null;
    }
    if (fsData.active !== true || String(fsData.status || 'active').toLowerCase() === 'suspended') {
      res.status(403).json({ error: 'Firestore admin record is inactive or suspended.' });
      return null;
    }
    const fsRole = typeof fsData.role === 'string' ? fsData.role : '';
    if (!VALID_ADMIN_ROLES.has(fsRole) || fsRole !== claimRole) {
      res.status(403).json({ error: 'Firestore admin role does not match token claims.' });
      return null;
    }

    if (!mongoAdmin) {
      res.status(403).json({ error: 'Active MongoDB admin record is required.' });
      return null;
    }
    if (mongoAdmin.uid !== decoded.uid) {
      res.status(403).json({ error: 'MongoDB admin record UID mismatch.' });
      return null;
    }
    if (String(mongoAdmin.status || '').toLowerCase() !== 'active') {
      res.status(403).json({ error: 'MongoDB admin account is suspended or inactive.' });
      return null;
    }
    const mongoRole = typeof mongoAdmin.role === 'string' ? mongoAdmin.role : '';
    if (!VALID_ADMIN_ROLES.has(mongoRole) || mongoRole !== claimRole) {
      res.status(403).json({ error: 'MongoDB admin role does not match token claims.' });
      return null;
    }

    if (Array.isArray(allowedRoles) && !allowedRoles.includes(claimRole)) {
      res.status(403).json({ error: `Role '${claimRole}' does not have permission for this action.` });
      return null;
    }

    const adminName = mongoAdmin.displayName || fsData.displayName || decoded.name || decoded.username || 'Admin';
    return {
      uid: decoded.uid,
      role: claimRole,
      displayName: adminName,
      username: mongoAdmin.username || fsData.username || decoded.username || ''
    };
  }

  // GET /admin/bootstrap-status
  router.get('/bootstrap-status', async (_req, res) => {
    try {
      const existingSuper = await adminAccountsCol.findOne(
        { role: 'super_admin', status: 'active' },
        { projection: { _id: 1 } }
      );
      const hasSuperAdmin = Boolean(existingSuper);
      return res.json({
        hasSuperAdmin,
        envConfigured: false,
        canClaimFirstRun: false
      });
    } catch {
      return res.status(500).json({ error: 'Unable to check admin bootstrap status.' });
    }
  });

  // POST /admin/bootstrap-super-admin — Permanently disabled (use env-gated POST /admin/bootstrap/activate).
  router.post('/bootstrap-super-admin', (_req, res) => {
    return res.status(410).json({
      error: 'Legacy Super Admin bootstrap endpoint has been permanently disabled.'
    });
  });

  // POST /admin/bootstrap/activate
  // Env-gated, one-time, UID-bound, revocation-checked Super Admin activation for an existing Firebase Auth user.
  const BOOTSTRAP_STATE_KEY = 'initial_super_admin';
  const BOOTSTRAP_LEASE_MS = 60 * 1000;
  const MIN_BOOTSTRAP_SECRET_LENGTH = 24;

  function isDirectLoopbackWithoutProxy(req) {
    const hasProxyHeaders = Boolean(
      req.headers['x-forwarded-for'] ||
        req.headers['x-forwarded-host'] ||
        req.headers['x-forwarded-proto'] ||
        req.headers.forwarded
    );
    if (hasProxyHeaders) return false;
    const rawAddr = String(req.socket?.remoteAddress || '').trim().toLowerCase();
    const normalizedAddr = rawAddr.startsWith('::ffff:') ? rawAddr.slice('::ffff:'.length) : rawAddr;
    return normalizedAddr === '127.0.0.1' || normalizedAddr === '::1';
  }

  function isFirestoreAdminDocActive(data) {
    if (!data) return false;
    return data.active !== false && String(data.status || '').toLowerCase() !== 'suspended';
  }

  router.post('/bootstrap/activate', async (req, res) => {
    const cfg = getActivationConfig();
    if (!cfg.enabled) {
      return res.status(404).json({ error: 'Super Admin bootstrap activation endpoint is disabled.' });
    }
    if (!SAFE_ID_REGEX.test(cfg.uid || '') || !cfg.secret || cfg.secret.length < MIN_BOOTSTRAP_SECRET_LENGTH) {
      return res.status(503).json({
        error: 'Bootstrap activation is enabled but missing valid SUPER_ADMIN_BOOTSTRAP_UID or SUPER_ADMIN_BOOTSTRAP_SECRET (min 24 chars).'
      });
    }
    const requireHttps = cfg.requireHttps !== false;
    const allowLocalDirectHttp = Boolean(cfg.allowLocalHttp) && isDirectLoopbackWithoutProxy(req);
    if (requireHttps && !req.secure && !allowLocalDirectHttp) {
      return res.status(403).json({ error: 'HTTPS is required for Super Admin bootstrap activation.' });
    }
    if (!bootstrapStateCol) {
      return res.status(503).json({ error: 'Bootstrap state storage is not configured.' });
    }
    if (!firestoreDb) {
      return res.status(503).json({ error: 'Firestore Admin SDK is not configured.' });
    }

    // Never allow bootstrap secrets in URL/query parameters.
    const forbiddenQueryKeys = ['secret', 'bootstrapSecret', 'bootstrap_secret', 'token', 'password'];
    if (forbiddenQueryKeys.some((k) => req.query && Object.prototype.hasOwnProperty.call(req.query, k))) {
      return res.status(400).json({
        error: 'Secrets and credentials must not be passed in URL query parameters.'
      });
    }

    // 1. Verify bootstrap secret from secure request header (constant-time SHA-256 comparison).
    const providedSecret = String(req.get('x-bootstrap-secret') || '');
    if (!providedSecret) {
      return res.status(401).json({ error: 'Missing X-Bootstrap-Secret header.' });
    }
    if (!timingSafePasswordMatch(cfg.secret, providedSecret)) {
      await writeSecurityEvent({
        eventType: 'SUPER_ADMIN_BOOTSTRAP_DENIED',
        severity: 'critical',
        description: 'Rejected bootstrap activation attempt with invalid bootstrap secret header.'
      });
      return res.status(403).json({ error: 'Invalid bootstrap secret.' });
    }

    // 2. Verify Firebase ID token with revocation checking enabled.
    const authHeader = String(req.headers.authorization || '');
    if (!authHeader.startsWith('Bearer ')) {
      return res.status(401).json({ error: 'Missing Authorization Bearer Firebase ID token.' });
    }
    const idToken = authHeader.slice('Bearer '.length).trim();
    if (!idToken) {
      return res.status(401).json({ error: 'Invalid Authorization Bearer Firebase ID token.' });
    }

    let decoded;
    try {
      decoded = await firebaseAuth.verifyIdToken(idToken, true);
    } catch {
      return res.status(401).json({ error: 'Invalid, expired, or revoked Firebase ID token.' });
    }

    // 3. Enforce exact UID match from verified token (never trust body uid/role/admin).
    const targetUid = String(decoded.uid || '');
    if (targetUid !== cfg.uid) {
      await writeSecurityEvent({
        eventType: 'SUPER_ADMIN_BOOTSTRAP_DENIED',
        severity: 'critical',
        actorUid: targetUid,
        targetUid: cfg.uid,
        description: `Rejected bootstrap activation attempt from unauthorized UID ${targetUid}`
      });
      return res.status(403).json({ error: 'Authenticated UID is not authorized for Super Admin activation.' });
    }

    // 4. Validate requested admin credentials (username, displayName, password) using existing validators.
    const userCheck = validateAdminUsername(req.body?.username);
    if (!userCheck.valid) return res.status(400).json({ error: userCheck.error });

    const pwCheck = validatePasswordStrength(req.body?.password);
    if (!pwCheck.valid) return res.status(400).json({ error: pwCheck.error });

    // 5. Verify target Firebase Auth user exists and is enabled (never creates a synthetic UID).
    let fbUser;
    try {
      fbUser = await firebaseAuth.getUser(targetUid);
    } catch {
      return res.status(404).json({ error: 'Target Firebase Authentication user was not found.' });
    }
    if (fbUser.disabled) {
      return res.status(403).json({ error: 'Target Firebase Authentication account is disabled.' });
    }

    const nameCheck = validateDisplayName(
      req.body?.displayName || fbUser.displayName || 'PulseChat Super Admin'
    );
    if (!nameCheck.valid) return res.status(400).json({ error: nameCheck.error });

    const normalizedUsername = userCheck.normalized;
    const cleanDisplayName = nameCheck.normalized;

    // 6. Acquire atomic MongoDB bootstrap lock/state record (prevents repeats, races, and cross-UID takeover).
    const now = new Date();
    const leaseExpiresAt = new Date(now.getTime() + BOOTSTRAP_LEASE_MS);

    let lockAcquired = false;
    let stateDoc = await bootstrapStateCol.findOne({ key: BOOTSTRAP_STATE_KEY });
    if (!stateDoc) {
      try {
        await bootstrapStateCol.insertOne({
          key: BOOTSTRAP_STATE_KEY,
          status: 'in_progress',
          targetUid,
          attempts: 1,
          leaseExpiresAt,
          completedAt: null,
          lastErrorStage: '',
          createdAt: now,
          updatedAt: now
        });
        lockAcquired = true;
      } catch (err) {
        if (err?.code !== 11000) {
          return res.status(500).json({ error: 'Unable to acquire bootstrap activation lock.' });
        }
        stateDoc = await bootstrapStateCol.findOne({ key: BOOTSTRAP_STATE_KEY });
      }
    }

    if (!lockAcquired) {
      if (!stateDoc) {
        return res.status(409).json({ error: 'Bootstrap activation lock conflict. Please retry.' });
      }
      if (stateDoc.status === 'completed') {
        return res.status(409).json({
          error: 'Initial Super Admin activation has already been completed.'
        });
      }
      if (stateDoc.targetUid && stateDoc.targetUid !== targetUid) {
        return res.status(403).json({
          error: 'Bootstrap activation state is locked to a different UID.'
        });
      }
      const leaseTime = stateDoc.leaseExpiresAt ? new Date(stateDoc.leaseExpiresAt).getTime() : 0;
      if (stateDoc.status === 'in_progress' && leaseTime > now.getTime()) {
        return res.status(409).json({
          error: 'Super Admin activation is already in progress. Wait for the current attempt to finish.'
        });
      }

      const reclaimRes = await bootstrapStateCol.updateOne(
        {
          key: BOOTSTRAP_STATE_KEY,
          targetUid,
          $or: [
            { status: 'failed' },
            { status: 'in_progress', leaseExpiresAt: { $lte: now } }
          ]
        },
        {
          $set: {
            status: 'in_progress',
            leaseExpiresAt,
            lastErrorStage: '',
            updatedAt: now
          },
          $inc: { attempts: 1 }
        }
      );
      if (!reclaimRes || reclaimRes.modifiedCount !== 1) {
        return res.status(409).json({
          error: 'Super Admin activation is already completed or in progress.'
        });
      }
    }

    let currentStage = 'conflict_check';
    try {
      // 7. Reject if any OTHER active Super Admin exists in MongoDB or Firestore, or if username is taken.
      const [otherMongoSuper, handleOwner, fsSupersSnap] = await Promise.all([
        adminAccountsCol.findOne(
          { role: 'super_admin', status: { $ne: 'suspended' }, uid: { $ne: targetUid } },
          { projection: { uid: 1 } }
        ),
        adminAccountsCol.findOne(
          { username: normalizedUsername, uid: { $ne: targetUid } },
          { projection: { uid: 1 } }
        ),
        firestoreDb.collection('admins').where('role', '==', 'super_admin').get()
      ]);

      if (otherMongoSuper) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'conflict_mongo_super_admin', leaseExpiresAt: now, updatedAt: new Date() } }
        );
        return res.status(409).json({
          error: 'Another active Super Admin account already exists in MongoDB.'
        });
      }

      const otherFsSupers = fsSupersSnap.docs.filter(
        (doc) => doc.id !== targetUid && isFirestoreAdminDocActive(doc.data())
      );
      if (otherFsSupers.length > 0) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'conflict_firestore_super_admin', leaseExpiresAt: now, updatedAt: new Date() } }
        );
        return res.status(409).json({
          error: 'Another active Super Admin account already exists in Firestore.'
        });
      }

      if (handleOwner) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'conflict_duplicate_username', leaseExpiresAt: now, updatedAt: new Date() } }
        );
        return res.status(409).json({
          error: 'That admin username is already registered to another account.'
        });
      }

      // Validate merged custom claims payload size BEFORE mutating any database record.
      const existingClaims = fbUser.customClaims && typeof fbUser.customClaims === 'object'
        ? { ...fbUser.customClaims }
        : {};
      const nextClaims = {
        ...existingClaims,
        admin: true,
        adminRole: 'super_admin'
      };
      if (!nextClaims.username) {
        nextClaims.username = normalizedUsername;
      }
      if (Buffer.byteLength(JSON.stringify(nextClaims), 'utf8') > 1000) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'firebase_claims_size', leaseExpiresAt: now, updatedAt: new Date() } }
        );
        return res.status(400).json({ error: 'Merged Firebase custom claims exceed 1000-byte limit.' });
      }

      // 8. Stage 1 — Create/update and verify Firestore admins/{uid} BEFORE granting Firebase admin claims.
      currentStage = 'firestore_admin';
      const adminRef = firestoreDb.collection('admins').doc(targetUid);
      const existingAdminSnap = await adminRef.get();
      const fsPayload = {
        uid: targetUid,
        username: normalizedUsername,
        displayName: cleanDisplayName,
        role: 'super_admin',
        active: true,
        status: 'active',
        updatedAt: serverTimestamp()
      };
      if (existingAdminSnap.exists) {
        await adminRef.update(fsPayload);
      } else {
        await adminRef.set({ ...fsPayload, createdAt: serverTimestamp() });
      }

      const verifiedPreFsSnap = await adminRef.get();
      const verifiedPreFsData = verifiedPreFsSnap?.exists ? verifiedPreFsSnap.data() || {} : null;
      const preFsOk = Boolean(
        verifiedPreFsData &&
          verifiedPreFsData.uid === targetUid &&
          verifiedPreFsData.role === 'super_admin' &&
          verifiedPreFsData.active === true &&
          verifiedPreFsData.status === 'active'
      );
      if (!preFsOk) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'firestore_admin_verify', leaseExpiresAt: new Date(), updatedAt: new Date() } }
        );
        return res.status(500).json({
          error: 'Firestore admin record verification failed before setting claims. Same UID may safely retry.',
          failedStage: 'firestore_admin_verify'
        });
      }

      // 9. Stage 2 — Create/update and verify MongoDB admin_accounts BEFORE granting Firebase admin claims.
      currentStage = 'mongo_admin';
      const passwordHash = await hashPassword(req.body.password);
      const mongoNow = new Date();
      try {
        await adminAccountsCol.updateOne(
          { uid: targetUid },
          {
            $setOnInsert: {
              uid: targetUid,
              createdAt: mongoNow
            },
            $set: {
              username: normalizedUsername,
              displayName: cleanDisplayName,
              email: fbUser.email ? String(fbUser.email).toLowerCase() : '',
              role: 'super_admin',
              status: 'active',
              passwordHash,
              failedAttempts: 0,
              lockedUntil: null,
              updatedAt: mongoNow
            }
          },
          { upsert: true }
        );
      } catch (err) {
        if (err?.code === 11000) {
          await bootstrapStateCol.updateOne(
            { key: BOOTSTRAP_STATE_KEY, targetUid },
            { $set: { status: 'failed', lastErrorStage: 'mongo_duplicate_key', leaseExpiresAt: now, updatedAt: new Date() } }
          );
          return res.status(409).json({
            error: 'Duplicate username or UID constraint violated in admin_accounts.'
          });
        }
        throw err;
      }

      const verifiedPreMongoDoc = await adminAccountsCol.findOne(
        { uid: targetUid },
        { projection: { passwordHash: 0 } }
      );
      const preMongoOk = Boolean(
        verifiedPreMongoDoc &&
          verifiedPreMongoDoc.uid === targetUid &&
          verifiedPreMongoDoc.username === normalizedUsername &&
          verifiedPreMongoDoc.role === 'super_admin' &&
          verifiedPreMongoDoc.status === 'active'
      );
      if (!preMongoOk) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          { $set: { status: 'failed', lastErrorStage: 'mongo_admin_verify', leaseExpiresAt: new Date(), updatedAt: new Date() } }
        );
        return res.status(500).json({
          error: 'MongoDB admin record verification failed before setting claims. Same UID may safely retry.',
          failedStage: 'mongo_admin_verify'
        });
      }

      // 10. Stage 3 — Only after BOTH Firestore and MongoDB records are verified, set Firebase custom claims.
      currentStage = 'firebase_claims';
      await firebaseAuth.setCustomUserClaims(targetUid, nextClaims);

      // 11. Stage 4 — Final cross-store verification before completing.
      currentStage = 'verification';
      const [verifiedFbUser, verifiedFsSnap, verifiedMongoDoc] = await Promise.all([
        firebaseAuth.getUser(targetUid),
        adminRef.get(),
        adminAccountsCol.findOne({ uid: targetUid }, { projection: { passwordHash: 0 } })
      ]);

      const verifiedClaims = verifiedFbUser?.customClaims || {};
      const verifiedFsData = verifiedFsSnap?.exists ? verifiedFsSnap.data() || {} : null;

      const claimsOk =
        !verifiedFbUser?.disabled &&
        verifiedClaims.admin === true &&
        verifiedClaims.adminRole === 'super_admin';
      const firestoreOk = Boolean(
        verifiedFsData &&
          verifiedFsData.uid === targetUid &&
          verifiedFsData.role === 'super_admin' &&
          verifiedFsData.active === true &&
          verifiedFsData.status === 'active'
      );
      const mongoOk = Boolean(
        verifiedMongoDoc &&
          verifiedMongoDoc.uid === targetUid &&
          verifiedMongoDoc.username === normalizedUsername &&
          verifiedMongoDoc.role === 'super_admin' &&
          verifiedMongoDoc.status === 'active'
      );

      if (!claimsOk || !firestoreOk || !mongoOk) {
        await bootstrapStateCol.updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          {
            $set: {
              status: 'failed',
              lastErrorStage: 'verification',
              leaseExpiresAt: new Date(),
              updatedAt: new Date()
            }
          }
        );
        return res.status(500).json({
          error: 'Super Admin post-activation verification failed. Same UID may safely retry.',
          verification: { claimsOk, firestoreOk, mongoOk }
        });
      }

      // 12. Revoke refresh tokens so the account receives fresh claims on next login.
      currentStage = 'revoke_tokens';
      if (typeof firebaseAuth.revokeRefreshTokens === 'function') {
        await firebaseAuth.revokeRefreshTokens(targetUid);
      }

      // 13. Permanently mark one-time bootstrap as completed.
      currentStage = 'finalize_state';
      const completedAt = new Date();
      await bootstrapStateCol.updateOne(
        { key: BOOTSTRAP_STATE_KEY, targetUid },
        {
          $set: {
            status: 'completed',
            completedAt,
            leaseExpiresAt: null,
            lastErrorStage: '',
            updatedAt: completedAt
          }
        }
      );

      await Promise.all([
        writeActivityLog({
          adminUid: targetUid,
          adminName: cleanDisplayName,
          adminRole: 'super_admin',
          action: 'ADMIN_BOOTSTRAP',
          targetType: 'admin_role',
          targetId: targetUid,
          details: `One-time secure activation completed for existing UID ${targetUid} (@${normalizedUsername})`
        }),
        writeSecurityEvent({
          eventType: 'ADMIN_BOOTSTRAP',
          severity: 'info',
          actorUid: targetUid,
          targetUid,
          description: `One-time secure Super Admin activation verified for UID ${targetUid}`
        })
      ]);

      return res.status(200).json({
        ok: true,
        uid: targetUid,
        username: normalizedUsername,
        displayName: cleanDisplayName,
        role: 'super_admin',
        status: 'active',
        verification: {
          firebaseClaimsVerified: true,
          claimAdmin: verifiedClaims.admin,
          claimAdminRole: verifiedClaims.adminRole,
          firestoreAdminVerified: true,
          mongoAdminVerified: true,
          refreshTokensRevoked: typeof firebaseAuth.revokeRefreshTokens === 'function'
        },
        nextStep:
          'Disable this endpoint immediately on Render by setting SUPER_ADMIN_BOOTSTRAP_ENABLED=false and deleting SUPER_ADMIN_BOOTSTRAP_SECRET.'
      });
    } catch {
      await bootstrapStateCol
        .updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid },
          {
            $set: {
              status: 'failed',
              lastErrorStage: currentStage,
              leaseExpiresAt: new Date(),
              updatedAt: new Date()
            }
          }
        )
        .catch(() => {});
      return res.status(500).json({
        error: `Super Admin activation failed during '${currentStage}'. The same authorized UID may safely retry.`,
        failedStage: currentStage
      });
    }
  });

  // POST /admin/login
  router.post('/login', async (req, res) => {
    try {
      const userCheck = validateAdminUsername(req.body?.username);
      if (!userCheck.valid) return res.status(400).json({ error: userCheck.error });

      const password = String(req.body?.password || '');
      if (!password) return res.status(400).json({ error: 'Enter your admin password.' });

      const normalizedUsername = userCheck.normalized;

      // Only already-provisioned MongoDB admin_accounts may authenticate (ADMIN_BOOTSTRAP_* env fallback permanently removed).
      const adminDoc = await adminAccountsCol.findOne({ username: normalizedUsername });

      if (!adminDoc || !adminDoc.passwordHash) {
        await writeSecurityEvent({
          eventType: 'ADMIN_LOGIN_FAILED',
          severity: 'warning',
          description: `Failed admin login attempt for handle @${normalizedUsername}`
        });
        return res.status(401).json({ error: 'Invalid admin credentials.' });
      }

      if (String(adminDoc.status || '').toLowerCase() !== 'active') {
        await writeSecurityEvent({
          eventType: 'SUSPENDED_ADMIN_LOGIN_BLOCKED',
          severity: 'warning',
          actorUid: adminDoc.uid,
          description: `Suspended or inactive admin @${normalizedUsername} attempted sign-in`
        });
        return res.status(403).json({ error: 'This admin account has been suspended or is inactive.' });
      }

      if (adminDoc.lockedUntil && new Date(adminDoc.lockedUntil).getTime() > Date.now()) {
        return res.status(429).json({
          error: 'Admin sign-in temporarily locked after repeated failures. Try again in 15 minutes.'
        });
      }

      const validPassword = await verifyPassword(adminDoc.passwordHash, password).catch(() => false);
      if (!validPassword) {
        const nextFailed = (adminDoc.failedAttempts || 0) + 1;
        const updateDoc = {
          failedAttempts: nextFailed,
          updatedAt: new Date()
        };
        if (nextFailed >= MAX_FAILED_ATTEMPTS) {
          updateDoc.lockedUntil = new Date(Date.now() + LOCKOUT_MS);
        }
        await adminAccountsCol.updateOne({ _id: adminDoc._id }, { $set: updateDoc });
        await writeSecurityEvent({
          eventType: 'ADMIN_LOGIN_FAILED',
          severity: nextFailed >= MAX_FAILED_ATTEMPTS ? 'critical' : 'warning',
          actorUid: adminDoc.uid,
          description: `Invalid admin password attempt (${nextFailed}/${MAX_FAILED_ATTEMPTS}) for @${normalizedUsername}`
        });
        return res.status(401).json({ error: 'Invalid admin credentials.' });
      }

      if (!VALID_ADMIN_ROLES.has(adminDoc.role)) {
        return res.status(403).json({ error: 'Administrator account does not have a valid role.' });
      }
      const role = adminDoc.role;

      const customToken = await syncAdminSessionClaims({
        uid: adminDoc.uid,
        username: normalizedUsername,
        role
      });

      await adminAccountsCol.updateOne(
        { _id: adminDoc._id },
        { $set: { failedAttempts: 0, lockedUntil: null, lastLoginAt: new Date(), updatedAt: new Date() } }
      );

      await writeActivityLog({
        adminUid: adminDoc.uid,
        adminName: adminDoc.displayName || normalizedUsername,
        adminRole: role,
        action: 'ADMIN_LOGIN',
        targetType: 'session',
        targetId: adminDoc.uid,
        details: `Admin portal login (${role})`
      });

      return res.json({
        customToken,
        uid: adminDoc.uid,
        username: normalizedUsername,
        displayName: adminDoc.displayName || normalizedUsername,
        role,
        message: 'Admin portal session authenticated.'
      });
    } catch (err) {
      if (err?.statusCode) {
        return res.status(err.statusCode).json({ error: err.message });
      }
      return res.status(500).json({ error: 'Unable to authenticate admin session.' });
    }
  });

  // GET /admin/overview — Real aggregate counts via Firebase Auth + Firestore Admin SDK (Zero plaintext message reads)
  router.get('/overview', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res);
      if (!adminActor) return;

      let totalAuthUsers = 0;
      let disabledUsersCount = 0;
      let nextPageToken;
      let authPages = 0;
      do {
        const listRes = await firebaseAuth.listUsers(1000, nextPageToken);
        const users = Array.isArray(listRes?.users) ? listRes.users : [];
        totalAuthUsers += users.length;
        disabledUsersCount += users.filter((u) => Boolean(u.disabled)).length;
        nextPageToken = listRes?.pageToken;
        authPages += 1;
      } while (nextPageToken && authPages < 10);

      let totalMessages = 0;
      let messagesIndexReady = true;
      let indexError = '';
      const dailyMessages = [];

      if (firestoreDb) {
        try {
          const totalSnap = await firestoreDb.collectionGroup('messages').count().get();
          totalMessages = totalSnap?.data()?.count ?? 0;

          const now = new Date();
          const utcTodayStart = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
          const dayPromises = [];
          for (let offset = 6; offset >= 0; offset -= 1) {
            const startMs = utcTodayStart - offset * 86_400_000;
            const endMs = startMs + 86_400_000;
            const startDate = new Date(startMs);
            const endDate = new Date(endMs);
            const label = startDate.toISOString().slice(5, 10);
            dayPromises.push(
              firestoreDb
                .collectionGroup('messages')
                .where('createdAt', '>=', timestampFromDate(startDate))
                .where('createdAt', '<', timestampFromDate(endDate))
                .count()
                .get()
                .then((snap) => ({
                  dateLabel: label,
                  count: snap?.data()?.count ?? 0
                }))
            );
          }
          const resolvedDays = await Promise.all(dayPromises);
          dailyMessages.push(...resolvedDays);
        } catch (err) {
          messagesIndexReady = false;
          indexError = err?.message || 'Collection group index required for messages.';
        }
      }

      return res.json({
        ok: true,
        totalAuthUsers,
        disabledUsersCount,
        totalMessages,
        messagesIndexReady,
        indexError,
        dailyMessages,
        generatedAtEpochMs: Date.now()
      });
    } catch {
      return res.status(500).json({ error: 'Unable to compute admin overview metrics.' });
    }
  });

  // POST /admin/users/:uid/status — Suspend, Flag, or Reactivate user account
  router.post('/users/:uid/status', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator']);
      if (!adminActor) return;

      const targetUid = String(req.params.uid || '').trim();
      if (!SAFE_ID_REGEX.test(targetUid)) {
        return res.status(400).json({ error: 'Invalid user ID.' });
      }
      if (targetUid === adminActor.uid) {
        return res.status(400).json({ error: 'You cannot modify your own moderation status.' });
      }

      const nextStatus = String(req.body?.status || '').trim().toLowerCase();
      if (!['suspended', 'flagged', 'active'].includes(nextStatus)) {
        return res.status(400).json({ error: "Status must be 'suspended', 'flagged', or 'active'." });
      }
      const reason = String(req.body?.reason || '').trim().slice(0, 300);

      const targetAdmin = await adminAccountsCol.findOne({ uid: targetUid }).catch(() => null);
      if (targetAdmin?.role === 'super_admin' && adminActor.role !== 'super_admin') {
        return res.status(403).json({ error: 'Only a Super Admin can modify another Super Admin.' });
      }

      // Flagged accounts remain enabled and keep active sessions; only suspended accounts are disabled & revoked.
      const disableAccount = nextStatus === 'suspended';
      let priorDisabled = null;
      let authUpdated = false;
      try {
        const existingAuthUser = await firebaseAuth.getUser(targetUid);
        priorDisabled = Boolean(existingAuthUser.disabled);
        await firebaseAuth.updateUser(targetUid, { disabled: disableAccount });
        authUpdated = true;
        if (disableAccount) {
          await firebaseAuth.revokeRefreshTokens(targetUid);
        }
      } catch (err) {
        if (err?.code !== 'auth/user-not-found') {
          throw err;
        }
      }

      if (firestoreDb) {
        try {
          const modRef = firestoreDb.collection('user_moderation').doc(targetUid);
          const modSnap = await modRef.get().catch(() => null);
          const payload = {
            userId: targetUid,
            status: nextStatus,
            reason,
            updatedByUid: adminActor.uid,
            updatedByName: adminActor.displayName,
            updatedAt: serverTimestamp()
          };
          if (modSnap && modSnap.exists) {
            await modRef.update(payload);
          } else {
            await modRef.set({ ...payload, createdAt: serverTimestamp() });
          }
        } catch (fsErr) {
          if (authUpdated && priorDisabled !== null && priorDisabled !== disableAccount) {
            await firebaseAuth.updateUser(targetUid, { disabled: priorDisabled }).catch(() => {});
          }
          console.error('[admin] Failed to persist user_moderation state:', fsErr?.message || fsErr);
          return res.status(502).json({
            error: 'Failed to synchronize moderation status to Firestore. Firebase Auth state was rolled back.'
          });
        }
      }

      const actionName =
        nextStatus === 'suspended'
          ? 'USER_SUSPENDED'
          : nextStatus === 'flagged'
            ? 'USER_FLAGGED'
            : 'USER_REACTIVATED';
      const defaultDetail =
        nextStatus === 'suspended'
          ? 'Account suspended'
          : nextStatus === 'flagged'
            ? 'Account flagged for review'
            : 'Account reactivated';
      const severity = nextStatus === 'active' ? 'info' : 'warning';

      await Promise.all([
        writeActivityLog({
          adminUid: adminActor.uid,
          adminName: adminActor.displayName,
          adminRole: adminActor.role,
          action: actionName,
          targetType: 'user',
          targetId: targetUid,
          details: reason || defaultDetail
        }),
        writeSecurityEvent({
          eventType: actionName,
          severity,
          actorUid: adminActor.uid,
          targetUid,
          description: reason || `${actionName} by ${adminActor.displayName}`
        })
      ]);

      return res.json({
        ok: true,
        userId: targetUid,
        status: nextStatus,
        reason
      });
    } catch {
      return res.status(500).json({ error: 'Unable to update user account status.' });
    }
  });

  // DELETE /admin/groups/:chatId — Remove abusive group cleanly
  router.delete('/groups/:chatId', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator']);
      if (!adminActor) return;

      const chatId = String(req.params.chatId || '').trim();
      if (!SAFE_ID_REGEX.test(chatId)) {
        return res.status(400).json({ error: 'Invalid group ID.' });
      }
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const chatRef = firestoreDb.collection('chats').doc(chatId);
      const chatSnap = await chatRef.get();
      if (!chatSnap.exists) {
        return res.status(404).json({ error: 'Group not found.' });
      }
      const chatData = chatSnap.data() || {};
      if (chatData.type !== 'group') {
        return res.status(400).json({ error: 'Only group conversations can be removed from Groups Management.' });
      }

      const reason = String(req.body?.reason || req.query?.reason || 'Removed by moderation').trim().slice(0, 300);
      if (typeof firestoreDb.recursiveDelete === 'function') {
        await firestoreDb.recursiveDelete(chatRef);
      } else {
        await chatRef.delete();
      }

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'GROUP_DELETED',
        targetType: 'group',
        targetId: chatId,
        details: `${chatData.title || chatId} — ${reason}`
      });

      return res.json({ ok: true, chatId, deleted: true });
    } catch {
      return res.status(500).json({ error: 'Unable to remove group.' });
    }
  });

  // POST /admin/notifications/broadcast — Real FCM admin announcement dispatch or schedule
  router.post('/notifications/broadcast', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin']);
      if (!adminActor) return;

      const title = String(req.body?.title || '').trim().slice(0, 100);
      const body = String(req.body?.body || '').trim().slice(0, 500);
      if (!title || !body) {
        return res.status(400).json({ error: 'Announcement title and message are required.' });
      }

      const rawAudience = String(req.body?.targetAudience || 'all').trim().toLowerCase();
      const targetAudience = VALID_AUDIENCES.has(rawAudience) ? rawAudience : 'all';
      const targetGroupId = String(req.body?.targetGroupId || '').trim();
      const rawSelectedIds = Array.isArray(req.body?.targetUserIds)
        ? req.body.targetUserIds.filter((u) => typeof u === 'string' && SAFE_ID_REGEX.test(u)).slice(0, 100)
        : [];
      const scheduledAtEpochMs =
        typeof req.body?.scheduledAtEpochMs === 'number' && Number.isFinite(req.body.scheduledAtEpochMs)
          ? Math.floor(req.body.scheduledAtEpochMs)
          : 0;
      const announcementId =
        typeof req.body?.announcementId === 'string' && SAFE_ID_REGEX.test(req.body.announcementId.trim())
          ? req.body.announcementId.trim()
          : `ann_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;

      if (targetAudience === 'group' && !SAFE_ID_REGEX.test(targetGroupId)) {
        return res.status(400).json({ error: 'Select a valid group for group announcements.' });
      }
      if (targetAudience === 'selected' && rawSelectedIds.length === 0) {
        return res.status(400).json({ error: 'Select at least one recipient user.' });
      }

      // Save pending scheduled announcement (no automated background scheduler configured)
      if (scheduledAtEpochMs > Date.now() + 30_000) {
        const deliveryNote =
          'Pending manual dispatch — automated scheduled sending is not configured yet.';
        if (firestoreDb) {
          await firestoreDb.collection('admin_notifications').doc(announcementId).set({
            title,
            body,
            targetAudience,
            targetGroupId,
            targetUserIds: rawSelectedIds,
            status: 'scheduled',
            deliveryPending: true,
            deliveryNote,
            scheduledAtEpochMs,
            sentCount: 0,
            failedCount: 0,
            recipientCount: 0,
            createdByUid: adminActor.uid,
            createdByName: adminActor.displayName,
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp()
          });
        }
        await writeActivityLog({
          adminUid: adminActor.uid,
          adminName: adminActor.displayName,
          adminRole: adminActor.role,
          action: 'NOTIFICATION_SCHEDULED',
          targetType: 'notification',
          targetId: announcementId,
          details: `Saved pending scheduled announcement '${title}' for ${targetAudience} (manual dispatch required)`
        });
        return res.json({
          ok: true,
          announcementId,
          status: 'scheduled',
          deliveryPending: true,
          deliveryNote,
          sentCount: 0,
          failedCount: 0,
          recipientCount: 0
        });
      }

      // Resolve recipient UIDs
      const recipientUidSet = new Set();
      if (targetAudience === 'selected') {
        rawSelectedIds.forEach((uid) => recipientUidSet.add(uid));
      } else if (targetAudience === 'group' && firestoreDb) {
        const groupSnap = await firestoreDb.collection('chats').doc(targetGroupId).get();
        const members = Array.isArray(groupSnap.data()?.memberUids) ? groupSnap.data().memberUids : [];
        members.forEach((uid) => {
          if (typeof uid === 'string' && SAFE_ID_REGEX.test(uid)) recipientUidSet.add(uid);
        });
      } else if (firestoreDb) {
        const pubQuery =
          targetAudience === 'online'
            ? firestoreDb.collection('public_profiles').where('isOnline', '==', true)
            : firestoreDb.collection('public_profiles');
        const pubSnap = await pubQuery.limit(500).get();
        pubSnap.docs.forEach((d) => recipientUidSet.add(d.id));
      }

      // Also include any users with registered tokens in Mongo when audience is 'all'
      if (targetAudience === 'all' && fcmTokensCol) {
        const tokenUids = await fcmTokensCol.distinct('uid').catch(() => []);
        tokenUids.forEach((uid) => {
          if (typeof uid === 'string' && SAFE_ID_REGEX.test(uid)) recipientUidSet.add(uid);
        });
      }

      const recipientUids = Array.from(recipientUidSet);
      const tokenEntries = new Map();

      if (fcmTokensCol && recipientUids.length > 0) {
        const mongoDocs = await fcmTokensCol.find({ uid: { $in: recipientUids } }).toArray();
        for (const doc of mongoDocs) {
          const check = validateFcmToken(doc.token);
          if (check.valid) {
            tokenEntries.set(check.token, {
              token: check.token,
              uid: doc.uid,
              deviceId: doc.deviceId || '',
              inFirestore: false
            });
          }
        }
      }

      if (firestoreDb && recipientUids.length > 0) {
        const fsTokenPromises = recipientUids.map((uid) =>
          firestoreDb
            .collection('users')
            .doc(uid)
            .collection('fcm_tokens')
            .get()
            .then((snap) => ({ uid, snap }))
            .catch(() => ({ uid, snap: null }))
        );
        const fsResults = await Promise.all(fsTokenPromises);
        for (const { uid, snap } of fsResults) {
          if (!snap) continue;
          for (const doc of snap.docs) {
            const check = validateFcmToken(doc.data()?.token);
            if (check.valid) {
              const existing = tokenEntries.get(check.token);
              if (existing) {
                existing.inFirestore = true;
                if (!existing.deviceId) existing.deviceId = doc.id;
              } else {
                tokenEntries.set(check.token, {
                  token: check.token,
                  uid,
                  deviceId: doc.id,
                  inFirestore: true
                });
              }
            }
          }
        }
      }

      const targets = Array.from(tokenEntries.values());
      let sentCount = 0;
      let failedCount = 0;

      if (targets.length > 0 && firebaseMessaging) {
        for (let i = 0; i < targets.length; i += 500) {
          const chunk = targets.slice(i, i + 500);
          const batchResponse = await firebaseMessaging.sendEachForMulticast({
            tokens: chunk.map((t) => t.token),
            notification: { title, body },
            data: {
              type: 'admin_announcement',
              announcementId,
              title,
              body,
              sentAtEpochMs: String(Date.now())
            },
            android: {
              priority: 'high'
            }
          });
          sentCount += batchResponse.successCount || 0;
          failedCount += batchResponse.failureCount || 0;

          if (Array.isArray(batchResponse.responses)) {
            for (let idx = 0; idx < batchResponse.responses.length; idx += 1) {
              const resp = batchResponse.responses[idx];
              if (resp && !resp.success && PERMANENT_INVALID_TOKEN_CODES.has(resp.error?.code || '')) {
                const bad = chunk[idx];
                if (bad) {
                  if (fcmTokensCol) await fcmTokensCol.deleteMany({ token: bad.token }).catch(() => {});
                  if (firestoreDb && bad.inFirestore && bad.deviceId) {
                    await firestoreDb
                      .collection('users')
                      .doc(bad.uid)
                      .collection('fcm_tokens')
                      .doc(bad.deviceId)
                      .delete()
                      .catch(() => {});
                  }
                }
              }
            }
          }
        }
      }

      const deliveryStatus =
        targets.length === 0 ? 'failed' : failedCount > 0 && sentCount === 0 ? 'failed' : 'sent';

      if (firestoreDb) {
        await firestoreDb.collection('admin_notifications').doc(announcementId).set({
          title,
          body,
          targetAudience,
          targetGroupId,
          targetUserIds: rawSelectedIds,
          status: deliveryStatus,
          scheduledAtEpochMs: 0,
          sentCount,
          failedCount,
          recipientCount: recipientUids.length,
          createdByUid: adminActor.uid,
          createdByName: adminActor.displayName,
          sentAtEpochMs: Date.now(),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
      }

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'NOTIFICATION_CREATED',
        targetType: 'notification',
        targetId: announcementId,
        details: `Broadcast '${title}' to ${targetAudience} (${sentCount} delivered, ${failedCount} failed)`
      });

      return res.json({
        ok: true,
        announcementId,
        status: deliveryStatus,
        sentCount,
        failedCount,
        recipientCount: recipientUids.length
      });
    } catch {
      return res.status(500).json({ error: 'Unable to dispatch admin announcement.' });
    }
  });

  // GET /admin/roles — List admin accounts & permission roles (No hashes/passwords ever returned)
  router.get('/roles', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin']);
      if (!adminActor) return;

      const mongoAdmins = await adminAccountsCol
        .find({}, { projection: { passwordHash: 0 } })
        .sort({ createdAt: -1 })
        .toArray();
      const map = new Map();
      for (const doc of mongoAdmins) {
        const sanitized = sanitizeAdminPublic(doc);
        if (sanitized?.uid) map.set(sanitized.uid, sanitized);
      }

      if (firestoreDb) {
        const fsSnap = await firestoreDb.collection('admins').get().catch(() => null);
        if (fsSnap) {
          for (const d of fsSnap.docs) {
            const data = d.data() || {};
            if (!map.has(d.id)) {
              const isSuspended =
                data.active === false ||
                String(data.status || '').trim().toLowerCase() === 'suspended';
              const createdMs = typeof data.createdAt?.toMillis === 'function'
                ? data.createdAt.toMillis()
                : Number(data.createdAtEpochMs || 0) || 0;
              const lastLoginMs = typeof data.lastLoginAt?.toMillis === 'function'
                ? data.lastLoginAt.toMillis()
                : Number(data.lastLoginAtEpochMs || 0) || 0;
              map.set(d.id, {
                uid: d.id,
                username: data.username || d.id,
                displayName: data.displayName || 'Admin',
                email: '',
                role: VALID_ADMIN_ROLES.has(data.role) ? data.role : 'admin',
                status: isSuspended ? 'suspended' : 'active',
                lastLoginAtEpochMs: lastLoginMs,
                createdAtEpochMs: createdMs
              });
            }
          }
        }
      }

      return res.json({
        ok: true,
        admins: Array.from(map.values())
      });
    } catch {
      return res.status(500).json({ error: 'Unable to load admin roles.' });
    }
  });

  // POST /admin/roles — Super Admin ONLY: create privileged admin account with full rollback
  router.post('/roles', async (req, res) => {
    let uid = '';
    let fbUserCreated = false;
    let mongoInserted = false;
    let fsWritten = false;
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;

      const userCheck = validateAdminUsername(req.body?.username);
      if (!userCheck.valid) return res.status(400).json({ error: userCheck.error });

      const nameCheck = validateDisplayName(req.body?.displayName);
      if (!nameCheck.valid) return res.status(400).json({ error: nameCheck.error });

      const roleCheck = validateAdminRole(req.body?.role);
      if (!roleCheck.valid) return res.status(400).json({ error: roleCheck.error });

      const pwCheck = validatePasswordStrength(req.body?.password);
      if (!pwCheck.valid) return res.status(400).json({ error: pwCheck.error });

      const existing = await adminAccountsCol.findOne(
        { username: userCheck.normalized },
        { projection: { _id: 1 } }
      );
      if (existing) {
        return res.status(409).json({ error: 'An admin account with that username already exists.' });
      }

      uid = `adm_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
      const passwordHash = await hashPassword(req.body.password);
      const now = new Date();

      await firebaseAuth.createUser({ uid, displayName: nameCheck.normalized });
      fbUserCreated = true;

      await firebaseAuth.setCustomUserClaims(uid, {
        admin: true,
        adminRole: roleCheck.normalized,
        username: userCheck.normalized
      });

      const doc = {
        uid,
        username: userCheck.normalized,
        displayName: nameCheck.normalized,
        email: '',
        role: roleCheck.normalized,
        status: 'active',
        passwordHash,
        failedAttempts: 0,
        lockedUntil: null,
        lastLoginAt: null,
        createdAt: now,
        updatedAt: now
      };
      await adminAccountsCol.insertOne(doc);
      mongoInserted = true;

      await syncFirestoreAdminRecord({
        uid,
        username: userCheck.normalized,
        displayName: nameCheck.normalized,
        role: roleCheck.normalized,
        active: true
      });
      fsWritten = true;

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'ROLE_ASSIGNED',
        targetType: 'admin_role',
        targetId: uid,
        details: `Created @${userCheck.normalized} with role ${roleCheck.normalized}`
      });

      return res.status(201).json({
        ok: true,
        admin: sanitizeAdminPublic(doc)
      });
    } catch (err) {
      // Roll back in reverse order so no partial privileged accounts remain
      const rollbackWarnings = [];
      if (fsWritten && firestoreDb && uid) {
        await firestoreDb.collection('admins').doc(uid).delete().catch(() => {
          rollbackWarnings.push('firestore_admin_delete');
        });
      }
      if (mongoInserted && uid) {
        await adminAccountsCol.deleteOne({ uid }).catch(() => {
          rollbackWarnings.push('mongo_admin_delete');
        });
      }
      if (fbUserCreated && uid && typeof firebaseAuth.deleteUser === 'function') {
        await firebaseAuth.deleteUser(uid).catch(() => {
          rollbackWarnings.push('firebase_user_delete');
        });
      } else if (fbUserCreated && uid) {
        await firebaseAuth.updateUser(uid, { disabled: true }).catch(() => {
          rollbackWarnings.push('firebase_user_disable');
        });
        await firebaseAuth.setCustomUserClaims(uid, { admin: false, adminRole: null }).catch(() => {
          rollbackWarnings.push('firebase_claims_clear');
        });
      }
      if (err?.code === 11000) {
        return res.status(409).json({ error: 'Admin username already exists.' });
      }
      return res.status(err?.statusCode === 503 ? 503 : 500).json({
        error: 'Unable to create admin account. Changes were rolled back.',
        rolledBack: rollbackWarnings.length === 0,
        rollbackWarnings
      });
    }
  });

  // PATCH /admin/roles/:uid — Super Admin ONLY: change role or active/suspended status with rollback
  router.patch('/roles/:uid', async (req, res) => {
    let targetUid = '';
    let targetDoc = null;
    let priorClaims = null;
    let priorDisabled = false;
    let priorFsData = null;
    let fbUpdated = false;
    let fsUpdated = false;
    let mongoUpdated = false;
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;

      targetUid = String(req.params.uid || '').trim();
      if (!SAFE_ID_REGEX.test(targetUid)) {
        return res.status(400).json({ error: 'Invalid admin UID.' });
      }

      targetDoc = await adminAccountsCol.findOne({ uid: targetUid });
      if (!targetDoc) {
        return res.status(404).json({ error: 'Admin account not found.' });
      }

      let nextRole = targetDoc.role;
      if (req.body?.role !== undefined) {
        const roleCheck = validateAdminRole(req.body.role);
        if (!roleCheck.valid) return res.status(400).json({ error: roleCheck.error });
        nextRole = roleCheck.normalized;
      }

      let nextStatus = targetDoc.status || 'active';
      if (req.body?.status !== undefined) {
        const candidateStatus = String(req.body.status).trim().toLowerCase();
        if (!['active', 'suspended'].includes(candidateStatus)) {
          return res.status(400).json({ error: "Status must be 'active' or 'suspended'." });
        }
        nextStatus = candidateStatus;
      }

      if (targetUid === adminActor.uid && (nextRole !== 'super_admin' || nextStatus === 'suspended')) {
        return res.status(400).json({ error: 'You cannot demote or suspend your own Super Admin session.' });
      }

      const isActive = nextStatus === 'active';
      const existingFbUser = await firebaseAuth.getUser(targetUid);
      priorClaims =
        existingFbUser?.customClaims && typeof existingFbUser.customClaims === 'object'
          ? { ...existingFbUser.customClaims }
          : {};
      priorDisabled = Boolean(existingFbUser?.disabled);

      if (firestoreDb) {
        const priorSnap = await firestoreDb.collection('admins').doc(targetUid).get();
        if (priorSnap && priorSnap.exists) {
          priorFsData = priorSnap.data() || null;
        }
      }

      const nextClaims = {
        ...priorClaims,
        admin: isActive,
        adminRole: isActive ? nextRole : null,
        username: targetDoc.username
      };

      await firebaseAuth.updateUser(targetUid, { disabled: !isActive });
      await firebaseAuth.setCustomUserClaims(targetUid, nextClaims);
      if (!isActive) {
        await firebaseAuth.revokeRefreshTokens(targetUid);
      }
      fbUpdated = true;

      await syncFirestoreAdminRecord({
        uid: targetUid,
        username: targetDoc.username,
        displayName: targetDoc.displayName,
        role: nextRole,
        active: isActive
      });
      fsUpdated = true;

      await adminAccountsCol.updateOne(
        { uid: targetUid },
        { $set: { role: nextRole, status: nextStatus, updatedAt: new Date() } }
      );
      mongoUpdated = true;

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'ROLE_UPDATED',
        targetType: 'admin_role',
        targetId: targetUid,
        details: `Updated @${targetDoc.username}: role=${nextRole}, status=${nextStatus}`
      });

      const updated = await adminAccountsCol.findOne(
        { uid: targetUid },
        { projection: { passwordHash: 0 } }
      );
      return res.json({ ok: true, admin: sanitizeAdminPublic(updated) });
    } catch (err) {
      const rollbackWarnings = [];
      if (mongoUpdated && targetDoc) {
        await adminAccountsCol
          .updateOne(
            { uid: targetUid },
            { $set: { role: targetDoc.role, status: targetDoc.status || 'active', updatedAt: new Date() } }
          )
          .catch(() => rollbackWarnings.push('mongo_role_restore'));
      }
      if (fsUpdated && firestoreDb && targetUid) {
        const ref = firestoreDb.collection('admins').doc(targetUid);
        if (priorFsData) {
          await ref.set(priorFsData).catch(() => rollbackWarnings.push('firestore_admin_restore'));
        } else {
          await ref.delete().catch(() => rollbackWarnings.push('firestore_admin_delete'));
        }
      }
      if (fbUpdated && targetUid && priorClaims !== null) {
        await firebaseAuth.updateUser(targetUid, { disabled: priorDisabled }).catch(() => {
          rollbackWarnings.push('firebase_disabled_restore');
        });
        await firebaseAuth.setCustomUserClaims(targetUid, priorClaims).catch(() => {
          rollbackWarnings.push('firebase_claims_restore');
        });
      }
      return res.status(err?.statusCode === 503 ? 503 : 502).json({
        error: 'Role synchronization failed across auth stores. Previous state restoration attempted.',
        rolledBack: rollbackWarnings.length === 0,
        rollbackWarnings
      });
    }
  });

  // DELETE /admin/roles/:uid — Super Admin ONLY: revoke admin privileges with rollback
  router.delete('/roles/:uid', async (req, res) => {
    let targetUid = '';
    let targetDoc = null;
    let priorClaims = null;
    let priorFsData = null;
    let fbUpdated = false;
    let fsDeleted = false;
    let mongoDeleted = false;
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;

      targetUid = String(req.params.uid || '').trim();
      if (!SAFE_ID_REGEX.test(targetUid)) {
        return res.status(400).json({ error: 'Invalid admin UID.' });
      }
      if (targetUid === adminActor.uid) {
        return res.status(400).json({ error: 'You cannot revoke your own Super Admin access.' });
      }

      targetDoc = await adminAccountsCol.findOne({ uid: targetUid });
      if (!targetDoc) {
        return res.status(404).json({ error: 'Admin account not found.' });
      }

      const existingFbUser = await firebaseAuth.getUser(targetUid);
      priorClaims =
        existingFbUser?.customClaims && typeof existingFbUser.customClaims === 'object'
          ? { ...existingFbUser.customClaims }
          : {};

      if (firestoreDb) {
        const priorSnap = await firestoreDb.collection('admins').doc(targetUid).get();
        if (priorSnap && priorSnap.exists) {
          priorFsData = priorSnap.data() || null;
        }
      }

      await firebaseAuth.setCustomUserClaims(targetUid, { ...priorClaims, admin: false, adminRole: null });
      await firebaseAuth.revokeRefreshTokens(targetUid);
      fbUpdated = true;

      if (firestoreDb) {
        await firestoreDb.collection('admins').doc(targetUid).delete();
        fsDeleted = true;
      }

      await adminAccountsCol.deleteOne({ uid: targetUid });
      mongoDeleted = true;

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'ROLE_REVOKED',
        targetType: 'admin_role',
        targetId: targetUid,
        details: `Revoked admin privileges for @${targetDoc?.username || targetUid}`
      });

      return res.json({ ok: true, revokedUid: targetUid });
    } catch {
      const rollbackWarnings = [];
      if (mongoDeleted && targetDoc) {
        await adminAccountsCol.insertOne(targetDoc).catch(() => rollbackWarnings.push('mongo_admin_restore'));
      }
      if (fsDeleted && firestoreDb && priorFsData && targetUid) {
        await firestoreDb
          .collection('admins')
          .doc(targetUid)
          .set(priorFsData)
          .catch(() => rollbackWarnings.push('firestore_admin_restore'));
      }
      if (fbUpdated && targetUid && priorClaims !== null) {
        await firebaseAuth.setCustomUserClaims(targetUid, priorClaims).catch(() => {
          rollbackWarnings.push('firebase_claims_restore');
        });
      }
      return res.status(502).json({
        error: 'Unable to revoke admin privileges across auth stores. Previous state restoration attempted.',
        rolledBack: rollbackWarnings.length === 0,
        rollbackWarnings
      });
    }
  });

  // --- Super Admin ONLY: Admin Whitelist Management ---
  function sanitizeWhitelistDoc(id, d = {}) {
    return {
      entryId: id,
      email: String(d.email || '').trim().toLowerCase(),
      uid: String(d.uid || '').trim(),
      displayName: String(d.displayName || '').trim().slice(0, 60),
      role: VALID_ADMIN_ROLES.has(d.role) ? d.role : 'moderator',
      active: d.active === true,
      notes: String(d.notes || '').trim().slice(0, 200),
      addedByUid: String(d.addedByUid || '').trim(),
      createdAtEpochMs: toEpochMs(d.createdAt),
      updatedAtEpochMs: toEpochMs(d.updatedAt)
    };
  }

  function isValidEmailFormat(value) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
  }

  // GET /admin/whitelist — Super Admin ONLY
  router.get('/whitelist', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }
      const snap = await firestoreDb.collection('admin_whitelist').limit(200).get();
      const entries = (snap.docs || [])
        .map((doc) => sanitizeWhitelistDoc(doc.id, doc.data() || {}))
        .sort((a, b) => (b.updatedAtEpochMs || b.createdAtEpochMs) - (a.updatedAtEpochMs || a.createdAtEpochMs));
      return res.json({ ok: true, entries });
    } catch {
      return res.status(500).json({ error: 'Unable to load admin whitelist.' });
    }
  });

  // POST /admin/whitelist — Super Admin ONLY
  router.post('/whitelist', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const email = String(req.body?.email || '').trim().toLowerCase().slice(0, 120);
      const uid = String(req.body?.uid || '').trim().slice(0, 128);
      const displayName = String(req.body?.displayName || '').trim().slice(0, 60);
      const notes = String(req.body?.notes || '').trim().slice(0, 200);
      const active = req.body?.active !== false;

      if (!email && !uid) {
        return res.status(400).json({ error: 'Provide either a valid email address or Firebase UID.' });
      }
      if (email && !isValidEmailFormat(email)) {
        return res.status(400).json({ error: 'Invalid email address.' });
      }
      if (uid && !SAFE_ID_REGEX.test(uid)) {
        return res.status(400).json({ error: 'Invalid Firebase UID.' });
      }

      const roleCheck = validateAdminRole(req.body?.role);
      if (!roleCheck.valid) return res.status(400).json({ error: roleCheck.error });

      const entryId = `wl_${crypto.randomUUID().replace(/-/g, '').slice(0, 16)}`;
      const payload = {
        email,
        uid,
        displayName,
        role: roleCheck.normalized,
        active,
        notes,
        addedByUid: adminActor.uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      await firestoreDb.collection('admin_whitelist').doc(entryId).set(payload);

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'WHITELIST_ENTRY_ADDED',
        targetType: 'admin_whitelist',
        targetId: entryId,
        details: `Whitelisted ${email || uid} as ${roleCheck.normalized} (active=${active})`
      });

      const nowMs = Date.now();
      return res.status(201).json({
        ok: true,
        entry: {
          entryId,
          email,
          uid,
          displayName,
          role: roleCheck.normalized,
          active,
          notes,
          addedByUid: adminActor.uid,
          createdAtEpochMs: nowMs,
          updatedAtEpochMs: nowMs
        }
      });
    } catch {
      return res.status(500).json({ error: 'Unable to add whitelist entry.' });
    }
  });

  // PATCH /admin/whitelist/:entryId — Super Admin ONLY
  router.patch('/whitelist/:entryId', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const entryId = String(req.params.entryId || '').trim();
      if (!SAFE_ID_REGEX.test(entryId)) {
        return res.status(400).json({ error: 'Invalid whitelist entry ID.' });
      }

      const ref = firestoreDb.collection('admin_whitelist').doc(entryId);
      const snap = await ref.get();
      if (!snap || !snap.exists) {
        return res.status(404).json({ error: 'Whitelist entry not found.' });
      }
      const existing = snap.data() || {};
      const updates = { updatedAt: serverTimestamp() };

      if (req.body?.role !== undefined) {
        const roleCheck = validateAdminRole(req.body.role);
        if (!roleCheck.valid) return res.status(400).json({ error: roleCheck.error });
        updates.role = roleCheck.normalized;
      }
      if (req.body?.active !== undefined) {
        updates.active = Boolean(req.body.active);
      }
      if (req.body?.displayName !== undefined) {
        updates.displayName = String(req.body.displayName || '').trim().slice(0, 60);
      }
      if (req.body?.notes !== undefined) {
        updates.notes = String(req.body.notes || '').trim().slice(0, 200);
      }

      await ref.update(updates);
      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'WHITELIST_ENTRY_UPDATED',
        targetType: 'admin_whitelist',
        targetId: entryId,
        details: `Updated ${existing.email || existing.uid || entryId}: role=${updates.role || existing.role}, active=${updates.active !== undefined ? updates.active : existing.active}`
      });

      const merged = { ...existing, ...updates };
      return res.json({
        ok: true,
        entry: {
          ...sanitizeWhitelistDoc(entryId, merged),
          createdAtEpochMs: toEpochMs(existing.createdAt),
          updatedAtEpochMs: Date.now()
        }
      });
    } catch {
      return res.status(500).json({ error: 'Unable to update whitelist entry.' });
    }
  });

  // DELETE /admin/whitelist/:entryId — Super Admin ONLY
  router.delete('/whitelist/:entryId', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin']);
      if (!adminActor) return;
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const entryId = String(req.params.entryId || '').trim();
      if (!SAFE_ID_REGEX.test(entryId)) {
        return res.status(400).json({ error: 'Invalid whitelist entry ID.' });
      }

      const ref = firestoreDb.collection('admin_whitelist').doc(entryId);
      const snap = await ref.get();
      if (!snap || !snap.exists) {
        return res.status(404).json({ error: 'Whitelist entry not found.' });
      }
      const existing = snap.data() || {};
      await ref.delete();

      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'WHITELIST_ENTRY_DELETED',
        targetType: 'admin_whitelist',
        targetId: entryId,
        details: `Removed ${existing.email || existing.uid || entryId} from whitelist`
      });

      return res.json({ ok: true, deletedEntryId: entryId });
    } catch {
      return res.status(500).json({ error: 'Unable to delete whitelist entry.' });
    }
  });

  function toEpochMs(value) {
    if (!value) return 0;
    if (typeof value === 'number' && Number.isFinite(value)) return Math.floor(value);
    if (typeof value.toMillis === 'function') return value.toMillis();
    if (typeof value.toDate === 'function') return value.toDate().getTime();
    if (value instanceof Date) return value.getTime();
    if (typeof value === 'object' && typeof value._seconds === 'number') {
      return Math.floor(value._seconds * 1000);
    }
    if (typeof value === 'object' && typeof value.seconds === 'number') {
      return Math.floor(value.seconds * 1000);
    }
    return 0;
  }

  function sanitizeHandle(raw) {
    return String(raw || '').trim().replace(/^@+/, '').slice(0, 40);
  }

  // GET /admin/blocked-users — Paginated blocking oversight via Firebase Admin SDK (no rules weakening, zero fake data)
  router.get('/blocked-users', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, [
        'super_admin',
        'admin',
        'moderator',
        'support_agent'
      ]);
      if (!adminActor) return;

      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const rawSearch = String(req.query?.search || '').trim().toLowerCase().slice(0, 100);
      const rawStatus = String(req.query?.status || 'all').trim().toLowerCase();
      const statusFilter = ['all', 'active', 'blocked', 'unblocked'].includes(rawStatus)
        ? rawStatus
        : 'all';
      const page = Math.max(Math.floor(Number(req.query?.page || 1) || 1), 1);
      const pageSize = Math.min(Math.max(Math.floor(Number(req.query?.pageSize || 50) || 50), 1), 100);

      const profileMap = new Map();
      const userIdSet = new Set();

      async function collectCollectionDocs(collectionName, maxDocs = 2500) {
        const docs = [];
        const batchSize = 250;
        let lastDoc = null;
        let truncated = false;
        while (docs.length < maxDocs) {
          let query = firestoreDb.collection(collectionName).limit(batchSize);
          if (lastDoc && typeof query.startAfter === 'function') {
            query = query.startAfter(lastDoc);
          }
          const snap = await query.get().catch(() => ({ docs: [] }));
          const batchDocs = snap?.docs || [];
          if (batchDocs.length === 0) break;
          docs.push(...batchDocs);
          if (batchDocs.length < batchSize) break;
          const nextLast = batchDocs[batchDocs.length - 1];
          if (!nextLast || nextLast === lastDoc || typeof query.startAfter !== 'function') {
            truncated = true;
            break;
          }
          lastDoc = nextLast;
        }
        if (docs.length >= maxDocs) truncated = true;
        return { docs: docs.slice(0, maxDocs), truncated };
      }

      const [pubResult, usersResult] = await Promise.all([
        collectCollectionDocs('public_profiles', 2500),
        collectCollectionDocs('users', 2500)
      ]);
      const truncated = Boolean(pubResult.truncated || usersResult.truncated);

      for (const doc of pubResult.docs) {
        const d = doc.data() || {};
        userIdSet.add(doc.id);
        profileMap.set(doc.id, {
          displayName: String(d.displayName || '').trim(),
          username: sanitizeHandle(d.handle || d.username || '')
        });
      }

      for (const doc of usersResult.docs) {
        const d = doc.data() || {};
        userIdSet.add(doc.id);
        const existing = profileMap.get(doc.id) || { displayName: '', username: '' };
        profileMap.set(doc.id, {
          displayName: existing.displayName || String(d.displayName || '').trim(),
          username: existing.username || sanitizeHandle(d.username || d.handle || '')
        });
      }

      function resolveUserMeta(uid, fallbackName = '', fallbackHandle = '') {
        const meta = profileMap.get(uid) || {};
        return {
          displayName: meta.displayName || String(fallbackName || '').trim() || uid.slice(0, 12),
          username: meta.username || sanitizeHandle(fallbackHandle)
        };
      }

      const userIds = Array.from(userIdSet);
      const activeBlocks = [];
      const historyEvents = [];
      const BATCH_SIZE = 15;

      for (let i = 0; i < userIds.length; i += BATCH_SIZE) {
        const batch = userIds.slice(i, i + BATCH_SIZE);
        const results = await Promise.all(
          batch.map(async (uid) => {
            const userRef = firestoreDb.collection('users').doc(uid);
            const [blkSnap, histSnap] = await Promise.all([
              userRef.collection('blocked_users').get().catch(() => ({ docs: [] })),
              userRef.collection('block_history').get().catch(() => ({ docs: [] }))
            ]);
            return { uid, blkSnap, histSnap };
          })
        );

        for (const { uid, blkSnap, histSnap } of results) {
          for (const doc of blkSnap?.docs || []) {
            const d = doc.data() || {};
            const blockerUid = String(d.blockerUid || uid).trim();
            const blockedUid = String(d.blockedUid || doc.id).trim();
            if (!blockerUid || !blockedUid) continue;
            const blockerMeta = resolveUserMeta(blockerUid);
            const blockedMeta = resolveUserMeta(blockedUid, d.blockedDisplayName, d.blockedHandle);
            activeBlocks.push({
              id: `${blockerUid}_${blockedUid}`,
              blockerUid,
              blockerUsername: blockerMeta.username,
              blockerDisplayName: blockerMeta.displayName,
              blockedUid,
              blockedUsername: blockedMeta.username,
              blockedDisplayName: blockedMeta.displayName,
              reason: String(d.reason || 'Blocked by user').trim().slice(0, 200),
              blockedAtEpochMs: toEpochMs(d.createdAt) || toEpochMs(d.updatedAt),
              updatedAtEpochMs: toEpochMs(d.updatedAt) || toEpochMs(d.createdAt),
              status: 'active'
            });
          }

          for (const doc of histSnap?.docs || []) {
            const d = doc.data() || {};
            const blockerUid = String(d.blockerUid || uid).trim();
            const targetUid = String(d.targetUid || '').trim();
            const action = String(d.action || '').trim().toLowerCase();
            if (!blockerUid || !targetUid || !['blocked', 'unblocked'].includes(action)) continue;
            const blockerMeta = resolveUserMeta(blockerUid);
            const targetMeta = resolveUserMeta(targetUid, d.targetDisplayName);
            historyEvents.push({
              id: doc.id,
              blockerUid,
              blockerUsername: blockerMeta.username,
              blockerDisplayName: blockerMeta.displayName,
              targetUid,
              targetUsername: targetMeta.username,
              targetDisplayName: targetMeta.displayName,
              action,
              reason: String(d.reason || '').trim().slice(0, 200),
              createdAtEpochMs: toEpochMs(d.createdAt)
            });
          }
        }
      }

      activeBlocks.sort((a, b) => (b.blockedAtEpochMs || 0) - (a.blockedAtEpochMs || 0));
      historyEvents.sort((a, b) => (b.createdAtEpochMs || 0) - (a.createdAtEpochMs || 0));

      const statsMap = new Map();
      function ensureStat(uid, fallbackName = '', fallbackHandle = '') {
        if (!statsMap.has(uid)) {
          const meta = resolveUserMeta(uid, fallbackName, fallbackHandle);
          statsMap.set(uid, {
            uid,
            username: meta.username,
            displayName: meta.displayName,
            activeBlocksIssued: 0,
            activeTimesBlocked: 0,
            historyBlockedIssued: 0,
            historyTimesBlocked: 0,
            totalUnblocksIssued: 0
          });
        }
        return statsMap.get(uid);
      }

      for (const blk of activeBlocks) {
        ensureStat(blk.blockerUid, blk.blockerDisplayName, blk.blockerUsername).activeBlocksIssued += 1;
        ensureStat(blk.blockedUid, blk.blockedDisplayName, blk.blockedUsername).activeTimesBlocked += 1;
      }

      for (const ev of historyEvents) {
        if (ev.action === 'blocked') {
          ensureStat(ev.blockerUid, ev.blockerDisplayName, ev.blockerUsername).historyBlockedIssued += 1;
          ensureStat(ev.targetUid, ev.targetDisplayName, ev.targetUsername).historyTimesBlocked += 1;
        } else if (ev.action === 'unblocked') {
          ensureStat(ev.blockerUid, ev.blockerDisplayName, ev.blockerUsername).totalUnblocksIssued += 1;
        }
      }

      const userBlockStats = Array.from(statsMap.values())
        .map((s) => ({
          uid: s.uid,
          username: s.username,
          displayName: s.displayName,
          activeBlocksCount: s.activeBlocksIssued,
          activeTimesBlocked: s.activeTimesBlocked,
          totalBlockedByUser: Math.max(s.activeBlocksIssued, s.historyBlockedIssued),
          totalTimesBlocked: Math.max(s.activeTimesBlocked, s.historyTimesBlocked),
          totalUnblocksIssued: s.totalUnblocksIssued
        }))
        .sort((a, b) =>
          (b.totalTimesBlocked + b.totalBlockedByUser) - (a.totalTimesBlocked + a.totalBlockedByUser)
        );

      const matchesQuery = (fields) => {
        if (!rawSearch) return true;
        return fields.some((f) => String(f || '').toLowerCase().includes(rawSearch));
      };

      const filteredActive = statusFilter === 'unblocked'
        ? []
        : activeBlocks.filter((b) =>
            matchesQuery([
              b.blockerUid,
              b.blockerUsername,
              b.blockerDisplayName,
              b.blockedUid,
              b.blockedUsername,
              b.blockedDisplayName,
              b.reason
            ])
          );

      const filteredHistory = historyEvents.filter((h) => {
        if (statusFilter === 'active' || statusFilter === 'blocked') {
          if (h.action !== 'blocked') return false;
        } else if (statusFilter === 'unblocked') {
          if (h.action !== 'unblocked') return false;
        }
        return matchesQuery([
          h.blockerUid,
          h.blockerUsername,
          h.blockerDisplayName,
          h.targetUid,
          h.targetUsername,
          h.targetDisplayName,
          h.reason,
          h.action
        ]);
      });

      const filteredStats = userBlockStats.filter((s) =>
        matchesQuery([s.uid, s.username, s.displayName])
      );

      const offset = (page - 1) * pageSize;
      const pagedActive = filteredActive.slice(offset, offset + pageSize);
      const pagedHistory = filteredHistory.slice(offset, offset + pageSize);
      const pagedStats = filteredStats.slice(offset, offset + pageSize);

      return res.json({
        ok: true,
        activeBlocks: pagedActive,
        historyEvents: pagedHistory,
        userBlockStats: pagedStats,
        pagination: {
          page,
          pageSize,
          totalActiveBlocks: filteredActive.length,
          totalHistoryEvents: filteredHistory.length,
          totalStats: filteredStats.length,
          hasMoreActive: offset + pageSize < filteredActive.length,
          hasMoreHistory: offset + pageSize < filteredHistory.length,
          hasMoreStats: offset + pageSize < filteredStats.length,
          scannedUsers: userIds.length,
          truncated
        },
        summary: {
          totalActiveBlocks: activeBlocks.length,
          totalHistoryEvents: historyEvents.length,
          totalUnblockedEvents: historyEvents.filter((h) => h.action === 'unblocked').length,
          uniqueBlockers: new Set(activeBlocks.map((b) => b.blockerUid)).size,
          uniqueBlockedUsers: new Set(activeBlocks.map((b) => b.blockedUid)).size
        },
        generatedAtEpochMs: Date.now()
      });
    } catch {
      return res.status(500).json({ error: 'Unable to load blocked user records.' });
    }
  });

  // POST /admin/blocked-users/review — Immutable audit-logged administrative review (never alters user block lists)
  router.post('/blocked-users/review', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator']);
      if (!adminActor) return;

      const blockerUid = String(req.body?.blockerUid || '').trim();
      const targetUid = String(req.body?.targetUid || '').trim();
      const reviewNotes = String(req.body?.reviewNotes || '').trim().slice(0, 400);
      const flagForSecurity = Boolean(req.body?.flagForSecurity);

      if (!SAFE_ID_REGEX.test(blockerUid) || !SAFE_ID_REGEX.test(targetUid)) {
        return res.status(400).json({ error: 'Valid blocker and target user IDs are required.' });
      }
      if (blockerUid === targetUid) {
        return res.status(400).json({ error: 'Blocker and target user IDs must differ.' });
      }
      if (reviewNotes.length < 3) {
        return res.status(400).json({ error: 'Please enter brief review notes (at least 3 characters).' });
      }

      const auditTargetId = `${blockerUid}_${targetUid}`.slice(0, 128);
      await writeActivityLog({
        adminUid: adminActor.uid,
        adminName: adminActor.displayName,
        adminRole: adminActor.role,
        action: 'BLOCK_ACTIVITY_REVIEWED',
        targetType: 'blocked_users',
        targetId: auditTargetId,
        details: `${flagForSecurity ? '[FLAGGED] ' : ''}Reviewed block ${blockerUid} -> ${targetUid}: ${reviewNotes}`
      });

      if (flagForSecurity) {
        await writeSecurityEvent({
          eventType: 'BLOCK_ACTIVITY_FLAGGED',
          severity: 'warning',
          actorUid: adminActor.uid,
          targetUid,
          description: `Block relationship ${blockerUid} -> ${targetUid} flagged by ${adminActor.displayName}: ${reviewNotes}`
        });
      }

      return res.json({
        ok: true,
        reviewed: true,
        auditTargetId,
        modifiedUserBlocks: false,
        flaggedForSecurity: flagForSecurity
      });
    } catch {
      return res.status(500).json({ error: 'Unable to record blocking review.' });
    }
  });

  // GET /admin/chats/:chatId/summary — Strictly metadata-only chat inspection (ZERO message bodies, ciphertext, or keys)
  router.get('/chats/:chatId/summary', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, [
        'super_admin',
        'admin',
        'moderator',
        'support_agent'
      ]);
      if (!adminActor) return;

      const chatId = String(req.params.chatId || '').trim();
      if (!SAFE_ID_REGEX.test(chatId)) {
        return res.status(400).json({ error: 'Invalid chat ID.' });
      }
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const chatRef = firestoreDb.collection('chats').doc(chatId);
      const chatSnap = await chatRef.get();
      if (!chatSnap.exists) {
        return res.status(404).json({ error: 'Conversation not found.' });
      }
      const chatData = chatSnap.data() || {};
      const memberUids = Array.isArray(chatData.memberUids)
        ? chatData.memberUids.filter((u) => typeof u === 'string').slice(0, 200)
        : [];
      const memberNamesRaw =
        chatData.memberNames && typeof chatData.memberNames === 'object'
          ? chatData.memberNames
          : {};
      const participants = memberUids.map((uid) => ({
        uid,
        displayName: String(memberNamesRaw[uid] || uid.slice(0, 12)).slice(0, 60)
      }));

      let messageCount = 0;
      try {
        const countSnap = await chatRef.collection('messages').count().get();
        messageCount = countSnap?.data()?.count ?? 0;
      } catch {
        messageCount = 0;
      }

      return res.json({
        ok: true,
        chatId,
        type: chatData.type === 'group' ? 'group' : 'direct',
        title: chatData.type === 'group' ? String(chatData.title || 'Untitled Group').slice(0, 80) : 'Direct Conversation',
        participantCount: memberUids.length,
        participants,
        messageCount,
        createdAtEpochMs: toEpochMs(chatData.createdAt),
        lastActivityEpochMs: toEpochMs(chatData.lastMessageAt) || toEpochMs(chatData.updatedAt) || toEpochMs(chatData.createdAt),
        encryptionStatus: 'end_to_end_encrypted',
        contentNotice:
          'Private messages are end-to-end encrypted. Administrators can inspect metadata only and cannot decrypt private messages, media, or encryption keys.'
      });
    } catch {
      return res.status(500).json({ error: 'Unable to load conversation metadata.' });
    }
  });

  async function resolveParticipantDirectory(uids) {
    const unique = [...new Set((uids || []).filter((u) => typeof u === 'string' && SAFE_ID_REGEX.test(u)))];
    const dir = new Map();
    if (!firestoreDb || unique.length === 0) return dir;

    const batches = [];
    for (let i = 0; i < unique.length; i += 30) {
      batches.push(unique.slice(i, i + 30));
    }
    for (const chunk of batches) {
      const refs = chunk.map((uid) => firestoreDb.collection('public_profiles').doc(uid));
      const snaps = await firestoreDb.getAll(...refs).catch(() => []);
      for (const snap of snaps) {
        if (!snap?.exists) continue;
        const d = snap.data() || {};
        dir.set(snap.id, {
          uid: snap.id,
          username: String(d.handle || '').slice(0, 40),
          displayName: String(d.displayName || '').slice(0, 60)
        });
      }
    }
    return dir;
  }

  async function loadParticipantConsentMap(uids) {
    const map = new Map();
    const unique = [...new Set((uids || []).filter((u) => typeof u === 'string' && SAFE_ID_REGEX.test(u)))];
    for (const uid of unique) map.set(uid, 'pending');

    if (userConsentsCol && unique.length > 0) {
      const docs = await userConsentsCol
        .find({ uid: { $in: unique } }, { projection: { uid: 1, migrationConsentStatus: 1 } })
        .toArray()
        .catch(() => []);
      for (const doc of docs) {
        if (doc?.uid && doc.migrationConsentStatus) {
          map.set(doc.uid, String(doc.migrationConsentStatus));
        }
      }
    }

    if (firestoreDb) {
      const missing = unique.filter((u) => map.get(u) === 'pending');
      if (missing.length > 0) {
        const refs = missing.map((uid) =>
          firestoreDb.collection('users').doc(uid).collection('security').doc('privacy_settings')
        );
        const snaps = await firestoreDb.getAll(...refs).catch(() => []);
        snaps.forEach((snap, idx) => {
          if (snap?.exists) {
            const st = String(snap.data()?.migrationConsentStatus || '').trim().toLowerCase();
            if (st === 'accepted' || st === 'declined') {
              map.set(missing[idx], st);
            }
          }
        });
      }
    }
    return map;
  }

  // GET /admin/chats — Paginated metadata-only conversation search (zero message content, zero decryption)
  router.get('/chats', async (req, res) => {
    try {
      const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator', 'support_agent']);
      if (!adminActor) return;
      if (!firestoreDb) {
        return res.status(503).json({ error: 'Firestore Admin is not configured.' });
      }

      const rawSearch = String(req.query?.search || '').trim().toLowerCase();
      const typeFilter = String(req.query?.type || 'all').trim().toLowerCase();
      const limitCount = Math.min(Math.max(Math.floor(Number(req.query?.limit || 40) || 40), 1), 100);
      const cursorRaw = String(req.query?.cursor || '').trim();
      const SCAN_BATCH_SIZE = 100;
      const MAX_SCAN_PER_REQUEST = 1000;

      let cursorDoc = null;
      if (cursorRaw) {
        if (!SAFE_ID_REGEX.test(cursorRaw)) {
          return res.status(400).json({ error: 'Invalid pagination cursor.' });
        }
        const snap = await firestoreDb.collection('chats').doc(cursorRaw).get().catch(() => null);
        if (snap && snap.exists) {
          cursorDoc = snap;
        }
      }

      const matched = [];
      let scannedCount = 0;
      let lastScannedDoc = cursorDoc;
      let hasMore = false;
      let useOrderBy = true;

      while (matched.length < limitCount && scannedCount < MAX_SCAN_PER_REQUEST) {
        let snap;
        if (useOrderBy) {
          let query = firestoreDb.collection('chats').orderBy('lastMessageAt', 'desc').limit(SCAN_BATCH_SIZE);
          if (lastScannedDoc && typeof query.startAfter === 'function') {
            query = query.startAfter(lastScannedDoc);
          }
          try {
            snap = await query.get();
          } catch {
            useOrderBy = false;
            continue;
          }
        } else {
          let query = firestoreDb.collection('chats').limit(SCAN_BATCH_SIZE);
          if (lastScannedDoc && typeof query.startAfter === 'function') {
            query = query.startAfter(lastScannedDoc);
          }
          snap = await query.get();
        }

        const docs = snap?.docs || [];
        if (docs.length === 0) {
          hasMore = false;
          break;
        }

        const batchUids = [];
        const batchItems = [];
        for (const doc of docs) {
          const d = doc.data() || {};
          const memberUids = Array.isArray(d.memberUids)
            ? d.memberUids.filter((u) => typeof u === 'string').slice(0, 200)
            : [];
          batchUids.push(...memberUids);
          batchItems.push({ doc, id: doc.id, data: d, memberUids });
        }

        const directory = await resolveParticipantDirectory(batchUids);
        let stoppedEarly = false;

        for (let i = 0; i < batchItems.length; i += 1) {
          const item = batchItems[i];
          scannedCount += 1;
          lastScannedDoc = item.doc;

          const chatType = item.data.type === 'group' ? 'group' : 'direct';
          if ((typeFilter === 'direct' || typeFilter === 'group') && chatType !== typeFilter) {
            continue;
          }
          const memberNamesRaw =
            item.data.memberNames && typeof item.data.memberNames === 'object'
              ? item.data.memberNames
              : {};
          const participants = item.memberUids.map((uid) => {
            const profile = directory.get(uid);
            return {
              uid,
              username: profile?.username || '',
              displayName: String(memberNamesRaw[uid] || profile?.displayName || uid.slice(0, 12)).slice(0, 60)
            };
          });

          if (rawSearch) {
            const fields = [
              item.id,
              item.data.title || '',
              ...participants.flatMap((p) => [p.uid, p.username, p.displayName])
            ];
            const hit = fields.some((f) => String(f || '').toLowerCase().includes(rawSearch));
            if (!hit) continue;
          }

          matched.push({ item, chatType, participants });
          if (matched.length >= limitCount) {
            hasMore = i < batchItems.length - 1 || docs.length === SCAN_BATCH_SIZE;
            stoppedEarly = true;
            break;
          }
        }

        if (stoppedEarly) break;
        if (docs.length < SCAN_BATCH_SIZE) {
          hasMore = false;
          break;
        }
        hasMore = true;
      }

      const chats = await Promise.all(
        matched.map(async ({ item, chatType, participants }) => {
          let messageCount = 0;
          try {
            const countSnap = await firestoreDb
              .collection('chats')
              .doc(item.id)
              .collection('messages')
              .count()
              .get();
            messageCount = countSnap?.data()?.count ?? 0;
          } catch {
            messageCount = 0;
          }

          return {
            chatId: item.id,
            type: chatType,
            title:
              chatType === 'group'
                ? String(item.data.title || 'Untitled Group').slice(0, 80)
                : participants.map((p) => p.displayName).join(' • ').slice(0, 80) || 'Direct Conversation',
            participantCount: participants.length,
            participants,
            messageCount,
            lastMessageType: String(item.data.lastMessageType || 'text'),
            lastActivityEpochMs:
              toEpochMs(item.data.lastMessageAt) ||
              toEpochMs(item.data.updatedAt) ||
              toEpochMs(item.data.createdAt),
            createdAtEpochMs: toEpochMs(item.data.createdAt),
            encryptionStatus: 'end_to_end_encrypted'
          };
        })
      );

      return res.json({
        ok: true,
        chats,
        totalMatched: chats.length,
        scannedCount,
        hasMore,
        nextCursor: hasMore && lastScannedDoc ? lastScannedDoc.id : null,
        encryptionStatus: 'end_to_end_encrypted',
        contentNotice:
          'Private messages are end-to-end encrypted. Administrators can search metadata only.',
        generatedAtEpochMs: Date.now()
      });
    } catch {
      return res.status(500).json({ error: 'Unable to load conversation metadata.' });
    }
  });

  // GET /admin/chats/:chatId/messages — Disabled under strict zero-knowledge E2EE policy
  router.get('/chats/:chatId/messages', async (req, res) => {
    const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator', 'support_agent']);
    if (!adminActor) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Disabled: private messages are end-to-end encrypted. Administrators cannot decrypt or read private message content.'
    });
  });

  // GET /admin/chats/:chatId/messages/:messageId/media — Disabled under strict zero-knowledge E2EE policy
  router.get('/chats/:chatId/messages/:messageId/media', async (req, res) => {
    const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator', 'support_agent']);
    if (!adminActor) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Disabled: private media attachments are end-to-end encrypted. Administrators cannot decrypt or download private media.'
    });
  });

  // POST /admin/chats/:chatId/migrate — Disabled to prevent migrating user conversations away from client-side E2EE
  router.post('/chats/:chatId/migrate', async (req, res) => {
    const adminActor = await requireAdminBearer(req, res, ['super_admin', 'admin', 'moderator', 'support_agent']);
    if (!adminActor) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Disabled: administrators cannot migrate private user conversations to server-managed encryption.'
    });
  });

  return router;
}
