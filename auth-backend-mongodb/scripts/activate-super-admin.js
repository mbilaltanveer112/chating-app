import 'dotenv/config';
import crypto from 'node:crypto';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import admin from 'firebase-admin';
import { FieldValue } from 'firebase-admin/firestore';
import {
  DEFAULT_FIRESTORE_DATABASE_ID,
  getFirestoreDb,
  initFirebaseAdmin,
  resolveFirestoreDatabaseId
} from '../src/firebaseAdmin.js';
import {
  REQUIRED_ADMIN_UNIQUE_INDEXES,
  closeMongo,
  connectMongo,
  connectMongoReadOnly,
  verifyRequiredIndexesReadOnly
} from '../src/db.js';
import {
  validateAdminUsername,
  validateDisplayName,
  validatePasswordStrength
} from '../src/validators.js';

export const BOOTSTRAP_STATE_KEY = 'initial_super_admin';
export const BOOTSTRAP_LEASE_MS = 60 * 1000;
const SAFE_UID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

export function parseArgs(argv, env = process.env) {
  const args = {
    uid: String(env.TARGET_SUPER_ADMIN_UID || env.SUPER_ADMIN_BOOTSTRAP_UID || '').trim(),
    username: String(env.SUPER_ADMIN_USERNAME || '').trim(),
    displayName: String(env.SUPER_ADMIN_DISPLAY_NAME || '').trim(),
    confirm: false,
    dryRun: false,
    linkMongo: false,
    help: false
  };

  for (let i = 0; i < argv.length; i += 1) {
    const token = argv[i];
    if (token === '--confirm') {
      args.confirm = true;
    } else if (token === '--dry-run') {
      args.dryRun = true;
    } else if (token === '--link-mongo') {
      args.linkMongo = true;
    } else if (token === '--uid' && argv[i + 1]) {
      args.uid = String(argv[++i]).trim();
    } else if (token.startsWith('--uid=')) {
      args.uid = token.slice('--uid='.length).trim();
    } else if (token === '--username' && argv[i + 1]) {
      args.username = String(argv[++i]).trim();
    } else if (token.startsWith('--username=')) {
      args.username = token.slice('--username='.length).trim();
    } else if (token === '--display-name' && argv[i + 1]) {
      args.displayName = String(argv[++i]).trim();
    } else if (token.startsWith('--display-name=')) {
      args.displayName = token.slice('--display-name='.length).trim();
    } else if (token === '--help' || token === '-h') {
      args.help = true;
    } else {
      throw new Error(`Unknown or incomplete argument: ${token}`);
    }
  }
  return args;
}

function printUsage() {
  console.log(`
PulseChat One-Time Super Admin Activation Script
(Consistent with POST /admin/bootstrap/activate • Atomic lock • Rollback safe • No secrets printed)

Usage:
  node scripts/activate-super-admin.js --uid <FIREBASE_UID> --dry-run [--username "<HANDLE>"]
  node scripts/activate-super-admin.js --uid <FIREBASE_UID> --username "<HANDLE>" --confirm [--display-name "<NAME>"]

Flags:
  --uid <uid>             Target Firebase Authentication UID (must match SUPER_ADMIN_BOOTSTRAP_UID)
  --username <handle>     Admin username (required for --confirm; optional check in --dry-run)
  --display-name <name>   Optional Firestore admins/{uid}.displayName (max 50 chars)
  --dry-run               Strictly read-only preflight across Auth, Firestore, and MongoDB (zero writes/indexes)
  --confirm               REQUIRED to apply changes; syncs Firestore, MongoDB, and Firebase Auth with rollback
  --link-mongo            Accepted for backward compatibility (MongoDB linking is always enforced on --confirm)

Required Environment Variables:
  FIREBASE_SERVICE_ACCOUNT_JSON or GOOGLE_APPLICATION_CREDENTIALS
  FIREBASE_DATABASE_ID (optional; defaults to ${DEFAULT_FIRESTORE_DATABASE_ID}; whitespace-only rejected)
  MONGODB_URI (required for BOTH --dry-run preflight and --confirm activation)
  SUPER_ADMIN_BOOTSTRAP_UID (required for --confirm; if set in --dry-run, must match --uid)
  SUPER_ADMIN_LOGIN_PASSWORD (required for --confirm; Argon2id hashed; never pass on CLI)
`);
}

function isFirestoreAdminActive(data) {
  if (!data) return false;
  const activeFlag = data.active !== false;
  const statusVal = String(data.status || '').toLowerCase();
  return activeFlag && statusVal !== 'suspended';
}

function makeStageError(message, { failedStage, rolledBack = false, rollbackWarnings = [] } = {}) {
  const err = new Error(message);
  if (failedStage) err.failedStage = failedStage;
  err.rolledBack = Boolean(rolledBack);
  err.rollbackWarnings = rollbackWarnings;
  return err;
}

async function defaultHashPassword(password) {
  const argon2 = await import('argon2');
  return argon2.default.hash(password, {
    type: argon2.default.argon2id,
    memoryCost: 65536,
    timeCost: 3,
    parallelism: 1
  });
}

function clonePlainObject(obj) {
  if (!obj || typeof obj !== 'object') return null;
  return { ...obj };
}

function stripMongoId(doc) {
  if (!doc || typeof doc !== 'object') return null;
  const copy = { ...doc };
  delete copy._id;
  return copy;
}

export async function runActivation({
  args,
  env = process.env,
  deps = {}
}) {
  if (!SAFE_UID_REGEX.test(args.uid)) {
    throw new Error('A valid target Firebase UID is required via --uid <uid> or SUPER_ADMIN_BOOTSTRAP_UID.');
  }
  if (!args.confirm && !args.dryRun) {
    throw new Error('Refusing to modify production data without --confirm (use --dry-run to preview safely).');
  }
  if (args.confirm && args.dryRun) {
    throw new Error('Cannot combine --dry-run and --confirm in the same invocation.');
  }

  // Strictly validate Firestore database ID upfront (rejects whitespace-only and invalid IDs).
  const databaseId = resolveFirestoreDatabaseId(env);

  // Enforce configured UID binding matching POST /admin/bootstrap/activate.
  const configuredUid = String(env.SUPER_ADMIN_BOOTSTRAP_UID || '').trim();
  if (configuredUid) {
    if (!SAFE_UID_REGEX.test(configuredUid)) {
      throw new Error('SUPER_ADMIN_BOOTSTRAP_UID is invalid.');
    }
    if (args.uid !== configuredUid) {
      throw new Error(
        `Unauthorized UID: --uid (${args.uid}) does not match configured SUPER_ADMIN_BOOTSTRAP_UID.`
      );
    }
  } else if (args.confirm) {
    throw new Error(
      'SUPER_ADMIN_BOOTSTRAP_UID must be set in the environment and match --uid before running --confirm.'
    );
  }

  // Require MONGODB_URI for both complete dry-run preflight and activation.
  const hasMongoUri = Boolean(String(env.MONGODB_URI || '').trim());
  if (!hasMongoUri) {
    throw new Error('MONGODB_URI is required for both --dry-run preflight and --confirm activation.');
  }

  let normalizedUsername = '';
  if (args.username || args.confirm || args.linkMongo) {
    const userCheck = validateAdminUsername(args.username);
    if (!userCheck.valid) {
      throw new Error(`Invalid --username: ${userCheck.error}`);
    }
    normalizedUsername = userCheck.normalized;
  }

  const loginPassword = String(env.SUPER_ADMIN_LOGIN_PASSWORD || '');
  if (args.confirm || args.linkMongo) {
    const pwCheck = validatePasswordStrength(loginPassword);
    if (!pwCheck.valid) {
      throw new Error(
        `Activation requires a strong SUPER_ADMIN_LOGIN_PASSWORD env var: ${pwCheck.error}`
      );
    }
  }

  const {
    initFirebase = initFirebaseAdmin,
    getAuth = () => admin.auth(),
    getDb = getFirestoreDb,
    connectMongoReadOnlyFn = () =>
      connectMongoReadOnly({
        uri: env.MONGODB_URI,
        dbName: env.MONGODB_DB_NAME
      }),
    connectMongoFn = connectMongo,
    closeMongoFn = closeMongo,
    verifyIndexesFn = verifyRequiredIndexesReadOnly,
    hashPassword = defaultHashPassword,
    serverTimestamp = () => FieldValue.serverTimestamp(),
    nowFn = () => new Date()
  } = deps;

  if (!deps.getAuth || !deps.getDb) {
    initFirebase();
  }
  const firebaseAuth = getAuth();
  const firestoreDb = getDb();

  let mongoClient = null;
  let mongoDb = null;

  try {
    // Connect read-only in --dry-run (never calls createIndex / createCollection);
    // connect with index initialization only in --confirm.
    const conn = args.dryRun ? await connectMongoReadOnlyFn() : await connectMongoFn();
    mongoClient = conn?.client || null;
    mongoDb = conn?.db || null;
    if (!mongoDb) {
      throw new Error('MongoDB connection succeeded without returning a database handle.');
    }

    const adminAccountsCol = mongoDb.collection('admin_accounts');
    const bootstrapStateCol = mongoDb.collection('admin_bootstrap_state');

    // 1. Verify target user exists and is enabled in Firebase Authentication.
    let fbUser;
    try {
      fbUser = await firebaseAuth.getUser(args.uid);
    } catch (err) {
      throw new Error(
        `Firebase Authentication user '${args.uid}' was not found or could not be fetched (${err?.code || 'lookup_failed'}).`
      );
    }
    if (fbUser.disabled) {
      throw new Error(`Firebase Authentication user '${args.uid}' is disabled. Enable the account first.`);
    }

    const displayNameCandidate = args.displayName || fbUser.displayName || 'PulseChat Super Admin';
    const nameCheck = validateDisplayName(displayNameCandidate);
    if (!nameCheck.valid) {
      throw new Error(`Invalid displayName: ${nameCheck.error}`);
    }
    const cleanDisplayName = nameCheck.normalized;

    // Build merged custom claims without mutating unrelated claims.
    const existingClaims =
      fbUser.customClaims && typeof fbUser.customClaims === 'object'
        ? { ...fbUser.customClaims }
        : {};
    const nextClaims = {
      ...existingClaims,
      admin: true,
      adminRole: 'super_admin'
    };
    if (normalizedUsername && !nextClaims.username) {
      nextClaims.username = normalizedUsername;
    }
    const claimsBytes = Buffer.byteLength(JSON.stringify(nextClaims), 'utf8');
    if (claimsBytes > 1000) {
      throw new Error(`Merged customClaims exceed Firebase's 1000-byte limit (${claimsBytes} bytes).`);
    }

    // 2. Read-only conflict and state checks across Firestore and MongoDB.
    const adminRef = firestoreDb.collection('admins').doc(args.uid);
    const [existingSupersSnap, existingAdminDoc, otherMongoSuper, existingStateDoc, handleOwner] =
      await Promise.all([
        firestoreDb.collection('admins').where('role', '==', 'super_admin').get(),
        adminRef.get(),
        adminAccountsCol.findOne(
          { role: 'super_admin', status: { $ne: 'suspended' }, uid: { $ne: args.uid } },
          { projection: { uid: 1, status: 1, role: 1 } }
        ),
        bootstrapStateCol.findOne({ key: BOOTSTRAP_STATE_KEY }),
        normalizedUsername
          ? adminAccountsCol.findOne(
              { username: normalizedUsername, uid: { $ne: args.uid } },
              { projection: { uid: 1 } }
            )
          : Promise.resolve(null)
      ]);

    const conflictingFirestoreAdmins = (existingSupersSnap.docs || [])
      .filter((doc) => doc.id !== args.uid && isFirestoreAdminActive(doc.data()))
      .map((doc) => doc.id);

    // 3. Strictly read-only dry-run report (zero writes to Auth, Firestore, or MongoDB).
    if (args.dryRun) {
      const indexReport = await verifyIndexesFn(mongoDb, REQUIRED_ADMIN_UNIQUE_INDEXES);
      const stateCompleted = existingStateDoc?.status === 'completed';
      const stateOtherUid =
        Boolean(existingStateDoc?.targetUid) && existingStateDoc.targetUid !== args.uid;
      const nowMs = nowFn().getTime();
      const stateLeaseActive =
        existingStateDoc?.status === 'in_progress' &&
        (existingStateDoc.leaseExpiresAt
          ? new Date(existingStateDoc.leaseExpiresAt).getTime() > nowMs
          : false);

      const blockers = [];
      if (conflictingFirestoreAdmins.length > 0) {
        blockers.push(
          `Another active Super Admin exists in Firestore admins (${conflictingFirestoreAdmins.join(', ')}).`
        );
      }
      if (otherMongoSuper) {
        blockers.push(
          `Another active Super Admin exists in MongoDB admin_accounts (uid=${otherMongoSuper.uid}).`
        );
      }
      if (handleOwner) {
        blockers.push(
          `Username '${normalizedUsername}' is already assigned to a different MongoDB admin UID (${handleOwner.uid}).`
        );
      }
      if (stateCompleted) {
        blockers.push('Initial Super Admin activation is already marked completed.');
      }
      if (stateOtherUid) {
        blockers.push('Bootstrap activation state is locked to a different UID.');
      }
      if (stateLeaseActive) {
        blockers.push('Bootstrap activation is currently in progress (active lease).');
      }
      if (!indexReport.ok) {
        blockers.push(
          `Missing required unique MongoDB index(es): ${indexReport.missing
            .map((m) => `${m.collection}.${m.expectedName}`)
            .join(', ')}.`
        );
      }

      const dryRunSummary = {
        ok: blockers.length === 0,
        mode: 'dry-run',
        writesPerformed: 0,
        indexesCreated: 0,
        uid: args.uid,
        configuredUidMatches: configuredUid ? configuredUid === args.uid : null,
        databaseId,
        firebaseUserEnabled: !fbUser.disabled,
        hasEmailProvider: Boolean(fbUser.email),
        existingClaimKeys: Object.keys(existingClaims),
        plannedClaimKeys: Object.keys(nextClaims),
        plannedClaimsAdmin: nextClaims.admin,
        plannedClaimsAdminRole: nextClaims.adminRole,
        firestoreAdminDocExists: Boolean(existingAdminDoc?.exists),
        conflictingFirestoreSuperAdmins: conflictingFirestoreAdmins.length,
        mongoChecked: true,
        conflictingMongoSuperAdmin: Boolean(otherMongoSuper),
        usernameAvailable: normalizedUsername ? !handleOwner : null,
        bootstrapStateStatus: existingStateDoc?.status || 'none',
        indexesVerified: indexReport.ok,
        checkedIndexes: indexReport.checked,
        missingIndexes: indexReport.missing,
        blockers
      };
      return dryRunSummary;
    }

    // 4. Reject conflicts BEFORE acquiring/mutating any privileged records.
    if (conflictingFirestoreAdmins.length > 0) {
      throw new Error(
        `Aborted: another active Super Admin already exists in Firestore admins (${conflictingFirestoreAdmins.join(', ')}).`
      );
    }
    if (otherMongoSuper) {
      throw new Error(
        `Aborted: another active Super Admin already exists in MongoDB admin_accounts (uid=${otherMongoSuper.uid}).`
      );
    }
    if (handleOwner) {
      throw new Error(
        `Aborted: username '${normalizedUsername}' is already assigned to a different MongoDB admin UID (${handleOwner.uid}).`
      );
    }

    // 5. Acquire atomic admin_bootstrap_state lock (same key & lease semantics as POST /admin/bootstrap/activate).
    const now = nowFn();
    const leaseExpiresAt = new Date(now.getTime() + BOOTSTRAP_LEASE_MS);
    let lockAcquired = false;
    let stateDoc = existingStateDoc;

    if (!stateDoc) {
      try {
        await bootstrapStateCol.insertOne({
          key: BOOTSTRAP_STATE_KEY,
          status: 'in_progress',
          targetUid: args.uid,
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
          throw new Error('Unable to acquire bootstrap activation lock.');
        }
        stateDoc = await bootstrapStateCol.findOne({ key: BOOTSTRAP_STATE_KEY });
      }
    }

    if (!lockAcquired) {
      if (!stateDoc) {
        throw new Error('Bootstrap activation lock conflict. Please retry.');
      }
      if (stateDoc.status === 'completed') {
        throw new Error('Initial Super Admin activation has already been completed.');
      }
      if (stateDoc.targetUid && stateDoc.targetUid !== args.uid) {
        throw new Error('Bootstrap activation state is locked to a different UID.');
      }
      const leaseTime = stateDoc.leaseExpiresAt ? new Date(stateDoc.leaseExpiresAt).getTime() : 0;
      if (stateDoc.status === 'in_progress' && leaseTime > now.getTime()) {
        throw new Error(
          'Super Admin activation is already in progress. Wait for the current attempt to finish.'
        );
      }

      const reclaimRes = await bootstrapStateCol.updateOne(
        {
          key: BOOTSTRAP_STATE_KEY,
          targetUid: args.uid,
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
        throw new Error('Super Admin activation is already completed or in progress.');
      }
    }

    // Snapshot previous state for full rollback on partial failure.
    const priorClaims = clonePlainObject(existingClaims) || {};
    const priorFsData = existingAdminDoc?.exists ? clonePlainObject(existingAdminDoc.data()) : null;
    const priorMongoDoc = stripMongoId(await adminAccountsCol.findOne({ uid: args.uid }));

    let currentStage = 'conflict_recheck';
    let fsUpdated = false;
    let mongoUpdated = false;
    let claimsUpdated = false;
    let tokensRevoked = false;
    let stateCompleted = false;

    try {
      // Re-check conflicts after acquiring the atomic lock to prevent race windows.
      const [recheckFsSupers, recheckMongoSuper, recheckHandleOwner] = await Promise.all([
        firestoreDb.collection('admins').where('role', '==', 'super_admin').get(),
        adminAccountsCol.findOne(
          { role: 'super_admin', status: { $ne: 'suspended' }, uid: { $ne: args.uid } },
          { projection: { uid: 1 } }
        ),
        adminAccountsCol.findOne(
          { username: normalizedUsername, uid: { $ne: args.uid } },
          { projection: { uid: 1 } }
        )
      ]);
      const recheckConflictingFs = (recheckFsSupers.docs || []).filter(
        (doc) => doc.id !== args.uid && isFirestoreAdminActive(doc.data())
      );
      if (recheckConflictingFs.length > 0) {
        throw new Error('Another active Super Admin already exists in Firestore admins.');
      }
      if (recheckMongoSuper) {
        throw new Error('Another active Super Admin already exists in MongoDB admin_accounts.');
      }
      if (recheckHandleOwner) {
        throw new Error('That admin username is already registered to another account.');
      }

      // Stage 1 — Write and verify Firestore admins/{uid} BEFORE setting Firebase custom claims.
      currentStage = 'firestore_admin';
      const fsPayload = {
        uid: args.uid,
        username: normalizedUsername,
        displayName: cleanDisplayName,
        role: 'super_admin',
        active: true,
        status: 'active',
        updatedAt: serverTimestamp()
      };
      if (priorFsData) {
        await adminRef.update(fsPayload);
      } else {
        await adminRef.set({
          ...fsPayload,
          createdAt: serverTimestamp()
        });
      }
      fsUpdated = true;

      const preFsSnap = await adminRef.get();
      const preFsData = preFsSnap?.exists ? preFsSnap.data() || {} : null;
      const preFsOk = Boolean(
        preFsData &&
          preFsData.uid === args.uid &&
          preFsData.username === normalizedUsername &&
          preFsData.role === 'super_admin' &&
          preFsData.active === true &&
          preFsData.status === 'active'
      );
      if (!preFsOk) {
        currentStage = 'firestore_admin_verify';
        throw new Error('Firestore admin record verification failed before setting claims.');
      }

      // Stage 2 — Write and verify MongoDB admin_accounts BEFORE setting Firebase custom claims.
      currentStage = 'mongo_admin';
      const passwordHash = await hashPassword(loginPassword);
      const mongoNow = nowFn();
      await adminAccountsCol.updateOne(
        { uid: args.uid },
        {
          $setOnInsert: {
            uid: args.uid,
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
      mongoUpdated = true;

      const preMongoDoc = await adminAccountsCol.findOne(
        { uid: args.uid },
        { projection: { passwordHash: 0 } }
      );
      const preMongoOk = Boolean(
        preMongoDoc &&
          preMongoDoc.uid === args.uid &&
          preMongoDoc.username === normalizedUsername &&
          preMongoDoc.role === 'super_admin' &&
          preMongoDoc.status === 'active'
      );
      if (!preMongoOk) {
        currentStage = 'mongo_admin_verify';
        throw new Error('MongoDB admin record verification failed before setting claims.');
      }

      // Stage 3 — Only after BOTH Firestore and MongoDB records are verified, set Firebase custom claims.
      currentStage = 'firebase_claims';
      await firebaseAuth.setCustomUserClaims(args.uid, nextClaims);
      claimsUpdated = true;

      // Stage 4 — Cross-store readback verification BEFORE revoking tokens, finalizing, or logging success.
      currentStage = 'verification';
      const [verifiedUser, verifiedDocSnap, verifiedMongo] = await Promise.all([
        firebaseAuth.getUser(args.uid),
        adminRef.get(),
        adminAccountsCol.findOne({ uid: args.uid }, { projection: { passwordHash: 0 } })
      ]);

      const verifiedClaims = verifiedUser?.customClaims || {};
      const verifiedDoc = verifiedDocSnap?.exists ? verifiedDocSnap.data() || {} : null;

      const expectedClaimUsername = existingClaims.username || normalizedUsername;
      const claimsOk = Boolean(
        verifiedUser &&
          verifiedUser.uid === args.uid &&
          !verifiedUser.disabled &&
          verifiedClaims.admin === true &&
          verifiedClaims.adminRole === 'super_admin' &&
          verifiedClaims.username === expectedClaimUsername
      );
      const firestoreOk = Boolean(
        verifiedDoc &&
          verifiedDoc.uid === args.uid &&
          verifiedDoc.username === normalizedUsername &&
          verifiedDoc.role === 'super_admin' &&
          verifiedDoc.active === true &&
          verifiedDoc.status === 'active'
      );
      const mongoOk = Boolean(
        verifiedMongo &&
          verifiedMongo.uid === args.uid &&
          verifiedMongo.username === normalizedUsername &&
          verifiedMongo.role === 'super_admin' &&
          verifiedMongo.status === 'active'
      );

      if (!claimsOk || !firestoreOk || !mongoOk) {
        throw new Error(
          `Post-write verification failed (claimsOk=${claimsOk}, firestoreOk=${firestoreOk}, mongoOk=${mongoOk}).`
        );
      }

      // Stage 5 — Revoke refresh tokens so client obtains fresh claims on next sign-in.
      currentStage = 'revoke_tokens';
      await firebaseAuth.revokeRefreshTokens(args.uid);
      tokensRevoked = true;

      // Stage 6 — Permanently mark bootstrap state as completed ONLY after full verification & revocation.
      currentStage = 'finalize_state';
      const completedAt = nowFn();
      await bootstrapStateCol.updateOne(
        { key: BOOTSTRAP_STATE_KEY, targetUid: args.uid },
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
      stateCompleted = true;

      // Stage 7 — Write immutable success audit logs ONLY after completion succeeded.
      currentStage = 'audit_logs';
      const logId = `log_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
      const eventId = `sec_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
      const ts = serverTimestamp();
      const details = `One-time CLI activation verified for initial Super Admin UID ${args.uid} (@${normalizedUsername})`;

      await Promise.all([
        firestoreDb.collection('admin_logs').doc(logId).set({
          adminUid: args.uid,
          actionType: 'ADMIN_BOOTSTRAP',
          timestamp: ts,
          targetDocumentId: args.uid,
          targetCollection: 'admins',
          adminName: cleanDisplayName,
          adminRole: 'super_admin',
          details
        }),
        firestoreDb.collection('admin_activity_logs').doc(logId).set({
          adminUid: args.uid,
          adminName: cleanDisplayName,
          adminRole: 'super_admin',
          action: 'ADMIN_BOOTSTRAP',
          targetType: 'admin_role',
          targetId: args.uid,
          details,
          createdAt: ts
        }),
        firestoreDb.collection('security_events').doc(eventId).set({
          eventType: 'ADMIN_BOOTSTRAP',
          severity: 'info',
          actorUid: args.uid,
          targetUid: args.uid,
          description: details,
          createdAt: ts
        })
      ]);

      return {
        ok: true,
        mode: 'confirm',
        uid: args.uid,
        username: normalizedUsername,
        databaseId,
        claimsVerified: claimsOk,
        claimAdmin: verifiedClaims.admin,
        claimAdminRole: verifiedClaims.adminRole,
        preservedClaimKeys: Object.keys(verifiedClaims),
        firestoreAdminVerified: firestoreOk,
        firestoreRole: verifiedDoc.role,
        firestoreActive: verifiedDoc.active,
        firestoreStatus: verifiedDoc.status,
        mongoLinked: true,
        mongoVerified: mongoOk,
        auditLogId: logId,
        securityEventId: eventId,
        refreshTokensRevoked: tokensRevoked,
        bootstrapStateStatus: 'completed'
      };
    } catch (err) {
      if (stateCompleted) {
        throw makeStageError(
          `Super Admin activation completed and verified, but writing audit logs failed during '${currentStage}': ${err?.message || 'Unknown error'}`,
          {
            failedStage: currentStage,
            rolledBack: false,
            rollbackWarnings: ['audit_logs_write_failed_after_completion']
          }
        );
      }

      const rollbackWarnings = [];

      // Reverse-order rollback so a failed activation cannot leave an unauthorized active Super Admin.
      if (claimsUpdated) {
        try {
          await firebaseAuth.setCustomUserClaims(args.uid, priorClaims);
          if (typeof firebaseAuth.revokeRefreshTokens === 'function') {
            await firebaseAuth.revokeRefreshTokens(args.uid).catch(() => {});
          }
        } catch {
          rollbackWarnings.push('firebase_claims_restore');
        }
      }

      if (mongoUpdated) {
        try {
          if (priorMongoDoc) {
            await adminAccountsCol.updateOne(
              { uid: args.uid },
              { $set: priorMongoDoc },
              { upsert: true }
            );
          } else {
            await adminAccountsCol.deleteOne({ uid: args.uid });
          }
        } catch {
          rollbackWarnings.push('mongo_admin_restore');
        }
      }

      if (fsUpdated) {
        try {
          if (priorFsData) {
            await adminRef.set(priorFsData);
          } else {
            await adminRef.delete();
          }
        } catch {
          rollbackWarnings.push('firestore_admin_restore');
        }
      }

      await bootstrapStateCol
        .updateOne(
          { key: BOOTSTRAP_STATE_KEY, targetUid: args.uid },
          {
            $set: {
              status: 'failed',
              lastErrorStage: currentStage,
              leaseExpiresAt: nowFn(),
              updatedAt: nowFn()
            }
          }
        )
        .catch(() => rollbackWarnings.push('bootstrap_state_mark_failed'));

      const rolledBack = rollbackWarnings.length === 0;
      throw makeStageError(
        `Super Admin activation failed during '${currentStage}': ${err?.message || 'Unknown error'} (rolledBack=${rolledBack}${rollbackWarnings.length ? `, warnings=${rollbackWarnings.join(',')}` : ''})`,
        {
          failedStage: currentStage,
          rolledBack,
          rollbackWarnings
        }
      );
    }
  } finally {
    if (mongoClient) {
      await closeMongoFn(mongoClient).catch(() => {});
    } else if (mongoDb) {
      await closeMongoFn().catch(() => {});
    }
  }
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help) {
    printUsage();
    return;
  }

  const summary = await runActivation({ args, env: process.env });
  console.log(
    summary.mode === 'dry-run'
      ? summary.ok
        ? 'DRY RUN OK — zero writes performed, zero indexes created.'
        : 'DRY RUN FAILED — zero writes performed, zero indexes created. Resolve blockers below.'
      : 'ACTIVATION VERIFIED AND COMPLETED.'
  );
  console.log(JSON.stringify(summary, null, 2));
  if (!summary.ok) {
    process.exitCode = 1;
  }
}

function isDirectExecution() {
  if (!process.argv[1]) return false;
  return path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));
}

if (isDirectExecution()) {
  main().catch((err) => {
    console.error(`Activation failed: ${err?.message || 'Unexpected error'}`);
    process.exitCode = 1;
  });
}
