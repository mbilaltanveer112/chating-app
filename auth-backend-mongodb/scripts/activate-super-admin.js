import 'dotenv/config';
import crypto from 'node:crypto';
import admin from 'firebase-admin';
import { FieldValue } from 'firebase-admin/firestore';
import { getFirestoreDb, initFirebaseAdmin } from '../src/firebaseAdmin.js';
import { closeMongo, connectMongo } from '../src/db.js';
import {
  validateAdminUsername,
  validateDisplayName,
  validatePasswordStrength
} from '../src/validators.js';

const SAFE_UID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

function parseArgs(argv) {
  const args = {
    uid: (process.env.TARGET_SUPER_ADMIN_UID || '').trim(),
    username: (process.env.SUPER_ADMIN_USERNAME || '').trim(),
    displayName: (process.env.SUPER_ADMIN_DISPLAY_NAME || '').trim(),
    confirm: false,
    dryRun: false,
    linkMongo: false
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
(Firebase Spark compatible • No public endpoint • No secrets printed)

Usage:
  node scripts/activate-super-admin.js --uid <FIREBASE_UID> --dry-run
  node scripts/activate-super-admin.js --uid <FIREBASE_UID> --confirm [--display-name "<NAME>"] [--username "<HANDLE>"]
  node scripts/activate-super-admin.js --uid <FIREBASE_UID> --username "<HANDLE>" --link-mongo --confirm

Flags:
  --uid <uid>             Target Firebase Authentication UID (or TARGET_SUPER_ADMIN_UID env var)
  --confirm               REQUIRED to apply changes (aborts without it unless --dry-run)
  --dry-run               Read-only verification; makes no writes to Auth, Firestore, or MongoDB
  --display-name <name>   Optional Firestore admins/{uid}.displayName (max 50 chars)
  --username <handle>     Optional handle metadata (never used alone to grant privileges)
  --link-mongo            Also link this exact UID in MongoDB admin_accounts using
                          SUPER_ADMIN_LOGIN_PASSWORD from env (Argon2id hashed; no synthetic UID)

Required Environment Variables:
  FIREBASE_SERVICE_ACCOUNT_JSON or GOOGLE_APPLICATION_CREDENTIALS
  FIREBASE_DATABASE_ID (defaults to ai-studio-android-pulsecha-7ae01177-62f7-47f4-a11e-83df8983dbad)
  MONGODB_URI (checked automatically if set; required when --link-mongo is passed)
  SUPER_ADMIN_LOGIN_PASSWORD (only required when --link-mongo is passed; never pass on CLI)
`);
}

function isFirestoreAdminActive(data) {
  if (!data) return false;
  const activeFlag = data.active !== false;
  const statusVal = String(data.status || '').toLowerCase();
  return activeFlag && statusVal !== 'suspended';
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help) {
    printUsage();
    return;
  }

  if (!SAFE_UID_REGEX.test(args.uid)) {
    printUsage();
    throw new Error('A valid target Firebase UID is required via --uid <uid> or TARGET_SUPER_ADMIN_UID.');
  }

  if (!args.confirm && !args.dryRun) {
    printUsage();
    throw new Error('Refusing to modify production data without --confirm (use --dry-run to preview safely).');
  }

  let normalizedUsername = '';
  if (args.username || args.linkMongo) {
    const userCheck = validateAdminUsername(args.username);
    if (!userCheck.valid) {
      throw new Error(`Invalid --username: ${userCheck.error}`);
    }
    normalizedUsername = userCheck.normalized;
  }

  if (args.linkMongo) {
    if (!(process.env.MONGODB_URI || '').trim()) {
      throw new Error('--link-mongo requires MONGODB_URI to be set in the environment.');
    }
    const loginPw = process.env.SUPER_ADMIN_LOGIN_PASSWORD || '';
    const pwCheck = validatePasswordStrength(loginPw);
    if (!pwCheck.valid) {
      throw new Error(
        `--link-mongo requires a strong SUPER_ADMIN_LOGIN_PASSWORD env var: ${pwCheck.error}`
      );
    }
  }

  initFirebaseAdmin();
  const firebaseAuth = admin.auth();
  const firestoreDb = getFirestoreDb();
  const databaseId = (
    process.env.FIREBASE_DATABASE_ID ||
    'ai-studio-android-pulsecha-7ae01177-62f7-47f4-a11e-83df8983dbad'
  ).trim();

  // 1. Verify target user exists and is enabled in Firebase Authentication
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

  // 2. Abort if another active Super Admin exists in Firestore
  const existingSupersSnap = await firestoreDb
    .collection('admins')
    .where('role', '==', 'super_admin')
    .get();
  const conflictingFirestoreAdmins = existingSupersSnap.docs
    .filter((doc) => doc.id !== args.uid && isFirestoreAdminActive(doc.data()))
    .map((doc) => doc.id);

  if (conflictingFirestoreAdmins.length > 0) {
    throw new Error(
      `Aborted: another active Super Admin already exists in Firestore admins (${conflictingFirestoreAdmins.join(', ')}).`
    );
  }

  // 3. Check MongoDB admin_accounts if MONGODB_URI is available (or required by --link-mongo)
  let mongoDb = null;
  const hasMongoUri = Boolean((process.env.MONGODB_URI || '').trim());
  try {
    if (hasMongoUri) {
      const conn = await connectMongo();
      mongoDb = conn.db;
      const adminAccountsCol = mongoDb.collection('admin_accounts');
      const otherMongoSuper = await adminAccountsCol.findOne(
        {
          role: 'super_admin',
          status: { $ne: 'suspended' },
          uid: { $ne: args.uid }
        },
        { projection: { uid: 1, status: 1, role: 1 } }
      );
      if (otherMongoSuper) {
        throw new Error(
          `Aborted: another active Super Admin already exists in MongoDB admin_accounts (uid=${otherMongoSuper.uid}).`
        );
      }
      if (args.linkMongo && normalizedUsername) {
        const handleOwner = await adminAccountsCol.findOne(
          { username: normalizedUsername, uid: { $ne: args.uid } },
          { projection: { uid: 1 } }
        );
        if (handleOwner) {
          throw new Error(
            `Aborted: username '${normalizedUsername}' is already assigned to a different MongoDB admin UID (${handleOwner.uid}).`
          );
        }
      }
    }

    const displayNameCandidate = args.displayName || fbUser.displayName || 'PulseChat Super Admin';
    const nameCheck = validateDisplayName(displayNameCandidate);
    if (!nameCheck.valid) {
      throw new Error(`Invalid displayName: ${nameCheck.error}`);
    }
    const cleanDisplayName = nameCheck.normalized;

    const existingClaims = fbUser.customClaims && typeof fbUser.customClaims === 'object'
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

    const adminRef = firestoreDb.collection('admins').doc(args.uid);
    const existingAdminDoc = await adminRef.get();

    if (args.dryRun) {
      console.log('DRY RUN OK — no data was modified.');
      console.log(
        JSON.stringify(
          {
            uid: args.uid,
            databaseId,
            firebaseUserEnabled: !fbUser.disabled,
            hasEmailProvider: Boolean(fbUser.email),
            existingClaimKeys: Object.keys(existingClaims),
            plannedClaimKeys: Object.keys(nextClaims),
            plannedClaimsAdmin: nextClaims.admin,
            plannedClaimsAdminRole: nextClaims.adminRole,
            firestoreAdminDocExists: existingAdminDoc.exists,
            conflictingFirestoreSuperAdmins: conflictingFirestoreAdmins.length,
            mongoChecked: Boolean(mongoDb),
            willLinkMongo: args.linkMongo
          },
          null,
          2
        )
      );
      return;
    }

    // 4. Preserve existing custom claims and set exact required Super Admin claims
    await firebaseAuth.setCustomUserClaims(args.uid, nextClaims);

    // 5. Create or activate Firestore admins/{uid} in the named database
    const existingData = existingAdminDoc.exists ? existingAdminDoc.data() || {} : {};
    const finalUsername = String(normalizedUsername || existingData.username || '').slice(0, 50);
    const fsPayload = {
      uid: args.uid,
      username: finalUsername,
      displayName: cleanDisplayName,
      role: 'super_admin',
      active: true,
      status: 'active',
      updatedAt: FieldValue.serverTimestamp()
    };
    if (existingAdminDoc.exists) {
      await adminRef.update(fsPayload);
    } else {
      await adminRef.set({
        ...fsPayload,
        createdAt: FieldValue.serverTimestamp()
      });
    }

    // 6. Optional MongoDB admin_accounts link using the exact same Firebase UID (no synthetic UID)
    let linkedMongo = false;
    if (args.linkMongo && mongoDb) {
      const argon2 = await import('argon2');
      const passwordHash = await argon2.default.hash(process.env.SUPER_ADMIN_LOGIN_PASSWORD, {
        type: argon2.default.argon2id,
        memoryCost: 65536,
        timeCost: 3,
        parallelism: 1
      });
      const now = new Date();
      await mongoDb.collection('admin_accounts').updateOne(
        { uid: args.uid },
        {
          $setOnInsert: {
            uid: args.uid,
            createdAt: now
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
            updatedAt: now
          }
        },
        { upsert: true }
      );
      linkedMongo = true;
    }

    // 7. Revoke refresh tokens so client must obtain fresh claims on next sign-in
    await firebaseAuth.revokeRefreshTokens(args.uid);

    // 8. Record activation in immutable audit logs + security events
    const logId = `log_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
    const eventId = `sec_${crypto.randomUUID().replace(/-/g, '').slice(0, 18)}`;
    const ts = FieldValue.serverTimestamp();
    const details = `One-time CLI activation of initial Super Admin UID ${args.uid}${linkedMongo ? ' (linked in MongoDB admin_accounts)' : ''}`;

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

    // 9. Post-write verification readback (never prints secrets)
    const verifiedUser = await firebaseAuth.getUser(args.uid);
    const verifiedClaims = verifiedUser.customClaims || {};
    const verifiedDocSnap = await adminRef.get();
    const verifiedDoc = verifiedDocSnap.exists ? verifiedDocSnap.data() || {} : null;

    const claimsOk =
      verifiedClaims.admin === true && verifiedClaims.adminRole === 'super_admin';
    const firestoreOk = Boolean(
      verifiedDoc &&
        verifiedDoc.uid === args.uid &&
        verifiedDoc.role === 'super_admin' &&
        verifiedDoc.active === true &&
        verifiedDoc.status === 'active'
    );

    let mongoOk = !args.linkMongo;
    if (args.linkMongo && mongoDb) {
      const verifiedMongo = await mongoDb.collection('admin_accounts').findOne(
        { uid: args.uid },
        { projection: { passwordHash: 0 } }
      );
      mongoOk = Boolean(
        verifiedMongo &&
          verifiedMongo.uid === args.uid &&
          verifiedMongo.role === 'super_admin' &&
          verifiedMongo.status === 'active'
      );
    }

    const summary = {
      ok: claimsOk && firestoreOk && mongoOk,
      uid: args.uid,
      databaseId,
      claimsVerified: claimsOk,
      claimAdmin: verifiedClaims.admin,
      claimAdminRole: verifiedClaims.adminRole,
      preservedClaimKeys: Object.keys(verifiedClaims),
      firestoreAdminVerified: firestoreOk,
      firestoreRole: verifiedDoc?.role || null,
      firestoreActive: verifiedDoc?.active ?? null,
      firestoreStatus: verifiedDoc?.status || null,
      mongoLinked: linkedMongo,
      mongoVerified: mongoOk,
      auditLogId: logId,
      securityEventId: eventId,
      refreshTokensRevoked: true
    };

    console.log(JSON.stringify(summary, null, 2));
    if (!summary.ok) {
      throw new Error('Post-write verification failed. Inspect the summary above.');
    }
  } finally {
    if (mongoDb) {
      await closeMongo();
    }
  }
}

main().catch((err) => {
  console.error(`Activation failed: ${err?.message || 'Unexpected error'}`);
  process.exitCode = 1;
});
