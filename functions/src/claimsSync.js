import crypto from 'node:crypto';

export const NAMED_FIRESTORE_DATABASE_ID =
  'ai-studio-android-pulsecha-7ae01177-62f7-47f4-a11e-83df8983dbad';

export const VALID_ADMIN_ROLES = [
  'super_admin',
  'admin',
  'moderator',
  'support_agent',
];

const ROLE_PRIORITY = {
  super_admin: 4,
  admin: 3,
  moderator: 2,
  support_agent: 1,
};

const RESERVED_JWT_CLAIMS = new Set([
  'acr',
  'amr',
  'at_hash',
  'aud',
  'auth_time',
  'azp',
  'cnf',
  'c_hash',
  'exp',
  'firebase',
  'iat',
  'iss',
  'jti',
  'nbf',
  'nonce',
  'sub',
]);

export function normalizeRole(value) {
  if (typeof value !== 'string') return null;
  const clean = value.trim().toLowerCase();
  return VALID_ADMIN_ROLES.includes(clean) ? clean : null;
}

export function normalizeEmail(value) {
  if (typeof value !== 'string') return null;
  const clean = value.trim().toLowerCase();
  if (!clean || clean.length > 200 || !clean.includes('@')) return null;
  return clean;
}

export function normalizeUid(value) {
  if (typeof value !== 'string') return null;
  const clean = value.trim();
  if (!clean || clean.length > 128) return null;
  return clean;
}

export function highestRole(roles) {
  let best = null;
  let bestScore = -1;
  for (const r of roles) {
    const normalized = normalizeRole(r);
    if (!normalized) continue;
    const score = ROLE_PRIORITY[normalized] ?? 0;
    if (score > bestScore) {
      bestScore = score;
      best = normalized;
    }
  }
  return best;
}

export function sanitizeExistingClaims(existingClaims) {
  const clean = {};
  if (!existingClaims || typeof existingClaims !== 'object') {
    return clean;
  }
  for (const [key, val] of Object.entries(existingClaims)) {
    if (!RESERVED_JWT_CLAIMS.has(key) && val !== undefined) {
      clean[key] = val;
    }
  }
  return clean;
}

export function buildMergedAdminClaims(existingClaims, targetRoleOrNull) {
  const next = sanitizeExistingClaims(existingClaims);

  if (targetRoleOrNull) {
    const validRole = normalizeRole(targetRoleOrNull);
    if (!validRole) {
      throw new Error(`Invalid admin role: ${String(targetRoleOrNull)}`);
    }
    next.admin = true;
    next.adminRole = validRole;
    if (typeof next.role === 'string' && normalizeRole(next.role)) {
      delete next.role;
    }
    return next;
  }

  const hadAdminFlag = next.admin === true || next.admin === false;
  const hadAdminRole =
    typeof next.adminRole === 'string' ||
    (typeof next.role === 'string' && Boolean(normalizeRole(next.role)));

  if (hadAdminFlag || hadAdminRole) {
    next.admin = false;
    delete next.adminRole;
    if (typeof next.role === 'string' && normalizeRole(next.role)) {
      delete next.role;
    }
  }

  return next;
}

export function stableClaimsEqual(a, b) {
  const keysA = Object.keys(a || {}).sort();
  const keysB = Object.keys(b || {}).sort();
  if (keysA.length !== keysB.length) return false;
  for (let i = 0; i < keysA.length; i += 1) {
    const key = keysA[i];
    if (key !== keysB[i]) return false;
    if (a[key] !== b[key]) return false;
  }
  return true;
}

export function pickDisplayName(userRecord, whitelistData) {
  if (typeof whitelistData?.displayName === 'string' && whitelistData.displayName.trim()) {
    return whitelistData.displayName.trim().slice(0, 50);
  }
  if (typeof userRecord?.displayName === 'string' && userRecord.displayName.trim()) {
    return userRecord.displayName.trim().slice(0, 50);
  }
  const usernameClaim = userRecord?.customClaims?.username;
  if (typeof usernameClaim === 'string' && usernameClaim.trim()) {
    return usernameClaim.trim().slice(0, 50);
  }
  if (typeof userRecord?.email === 'string' && userRecord.email.trim()) {
    return userRecord.email.split('@')[0].slice(0, 50);
  }
  return 'PulseChat Admin';
}

function getDocsList(snapshot) {
  if (!snapshot || !Array.isArray(snapshot.docs)) return [];
  return snapshot.docs;
}

export async function findActiveWhitelistMatches({ db, userRecord, logger }) {
  const uid = normalizeUid(userRecord?.uid);
  const email = normalizeEmail(userRecord?.email);
  const emailVerified = userRecord?.emailVerified === true;

  const matchedDocs = new Map();

  if (uid) {
    const uidSnap = await db
      .collection('admin_whitelist')
      .where('uid', '==', uid)
      .where('active', '==', true)
      .get();
    for (const doc of getDocsList(uidSnap)) {
      matchedDocs.set(doc.id, doc);
    }
  }

  if (email) {
    const emailSnap = await db
      .collection('admin_whitelist')
      .where('email', '==', email)
      .where('active', '==', true)
      .get();

    const emailDocs = getDocsList(emailSnap);
    if (emailDocs.length > 0 && !emailVerified) {
      logger?.warn?.(
        `Skipping email-based admin_whitelist match for uid=${uid ?? 'unknown'} because email is not verified.`
      );
    } else if (emailVerified) {
      for (const doc of emailDocs) {
        matchedDocs.set(doc.id, doc);
      }
    }
  }

  const validEntries = [];
  for (const doc of matchedDocs.values()) {
    const data = typeof doc.data === 'function' ? doc.data() : doc.data;
    if (!data || data.active !== true) continue;
    const role = normalizeRole(data.role);
    if (!role) continue;
    validEntries.push({ id: doc.id, data, role });
  }

  if (validEntries.length === 0) {
    return {
      whitelisted: false,
      role: null,
      matchedEntries: [],
      preferredEntry: null,
    };
  }

  const bestRole = highestRole(validEntries.map((e) => e.role));
  const preferredEntry =
    validEntries.find((e) => e.role === bestRole && normalizeUid(e.data.uid) === uid) ||
    validEntries.find((e) => e.role === bestRole) ||
    validEntries[0];

  return {
    whitelisted: true,
    role: bestRole,
    matchedEntries: validEntries,
    preferredEntry,
  };
}

async function writeAuditTrail({ db, FieldValue, uid, role, action, details, severity = 'info' }) {
  const suffix = crypto.randomUUID().replace(/-/g, '').slice(0, 18);
  const logId = `log_${suffix}`;
  const eventId = `sec_${suffix}`;
  const ts = FieldValue.serverTimestamp();

  await Promise.all([
    db.collection('admin_logs').doc(logId).set({
      adminUid: 'system_cloud_function',
      actionType: action,
      timestamp: ts,
      targetDocumentId: uid,
      targetCollection: 'admins',
      adminName: 'Claims Sync Function',
      adminRole: 'super_admin',
      details: details.slice(0, 500),
    }),
    db.collection('admin_activity_logs').doc(logId).set({
      adminUid: 'system_cloud_function',
      adminName: 'Claims Sync Function',
      adminRole: 'super_admin',
      action,
      targetType: 'admin_claims',
      targetId: uid,
      details: details.slice(0, 500),
      createdAt: ts,
    }),
    db.collection('security_events').doc(eventId).set({
      eventType: action,
      severity,
      actorUid: 'system_cloud_function',
      targetUid: uid,
      description: `${details} (role=${role || 'none'})`.slice(0, 500),
      createdAt: ts,
    }),
  ]);
}

/**
 * Synchronizes a Firebase Auth user's custom claims (`admin`, `adminRole`) and `/admins/{uid}`
 * metadata against `/admin_whitelist`.
 */
export async function syncUserAdminClaims(
  { auth, db, FieldValue, logger },
  uid,
  { reason = 'sync', allowLegacyAdminDocFallback = false } = {}
) {
  const cleanUid = normalizeUid(uid);
  if (!cleanUid) {
    return { status: 'skipped', reason: 'invalid_uid', uid: null, admin: false, role: null };
  }

  let userRecord;
  try {
    userRecord = await auth.getUser(cleanUid);
  } catch (err) {
    if (err?.code === 'auth/user-not-found') {
      logger?.info?.(`syncUserAdminClaims: user ${cleanUid} not found in Firebase Auth.`);
      return { status: 'user_not_found', uid: cleanUid, admin: false, role: null };
    }
    throw err;
  }

  const existingClaims = sanitizeExistingClaims(userRecord.customClaims);
  const match = await findActiveWhitelistMatches({ db, userRecord, logger });

  let effectiveRole = match.whitelisted ? match.role : null;
  let source = match.whitelisted ? 'admin_whitelist' : 'none';

  const adminDocRef = db.collection('admins').doc(cleanUid);
  const adminDocSnap = await adminDocRef.get();
  const adminDocData = adminDocSnap?.exists
    ? typeof adminDocSnap.data === 'function'
      ? adminDocSnap.data()
      : adminDocSnap.data
    : null;

  // Optional compatibility: if user was bootstrapped in /admins/{uid} before whitelist existed
  // and is NOT whitelistManaged, allow syncAdminClaims callable to honor active /admins/{uid}.
  if (
    !effectiveRole &&
    allowLegacyAdminDocFallback &&
    adminDocData &&
    adminDocData.whitelistManaged !== true &&
    adminDocData.active !== false &&
    String(adminDocData.status || '').toLowerCase() !== 'suspended'
  ) {
    const legacyRole = normalizeRole(adminDocData.role);
    if (legacyRole) {
      effectiveRole = legacyRole;
      source = 'admins_doc';
    }
  }

  if (effectiveRole) {
    const nextClaims = buildMergedAdminClaims(existingClaims, effectiveRole);
    const claimsModified = !stableClaimsEqual(existingClaims, nextClaims);

    if (claimsModified) {
      await auth.setCustomUserClaims(cleanUid, nextClaims);
    }

    const displayName = pickDisplayName(userRecord, match.preferredEntry?.data);
    const username =
      typeof existingClaims.username === 'string' && existingClaims.username.trim()
        ? existingClaims.username.trim().slice(0, 50)
        : (adminDocData?.username || '');

    const shouldUpsertAdminDoc =
      source === 'admin_whitelist' &&
      (!adminDocData ||
        adminDocData.role !== effectiveRole ||
        adminDocData.active !== true ||
        adminDocData.status !== 'active' ||
        adminDocData.whitelistManaged !== true ||
        (displayName && !adminDocData.displayName));

    if (shouldUpsertAdminDoc) {
      const payload = {
        uid: cleanUid,
        role: effectiveRole,
        status: 'active',
        active: true,
        whitelistManaged: true,
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (username) payload.username = username;
      if (displayName) payload.displayName = displayName;
      if (userRecord.email) payload.email = normalizeEmail(userRecord.email) || '';
      if (!adminDocData) {
        payload.createdAt = FieldValue.serverTimestamp();
        await adminDocRef.set(payload);
      } else {
        await adminDocRef.set(payload, { merge: true });
      }
    }

    // Record lastSyncedUid on matched email whitelist docs for clean revocation later
    if (source === 'admin_whitelist') {
      await Promise.all(
        match.matchedEntries
          .filter((entry) => entry.data?.lastSyncedUid !== cleanUid)
          .map((entry) =>
            db
              .collection('admin_whitelist')
              .doc(entry.id)
              .set(
                {
                  lastSyncedUid: cleanUid,
                  lastSyncedAt: FieldValue.serverTimestamp(),
                },
                { merge: true }
              )
          )
      );
    }

    if (claimsModified) {
      await writeAuditTrail({
        db,
        FieldValue,
        uid: cleanUid,
        role: effectiveRole,
        action: 'ADMIN_CLAIMS_GRANTED',
        details: `Synced admin claims (${effectiveRole}) from ${source} [${reason}]`,
        severity: 'info',
      });
    }

    return {
      status: claimsModified ? 'granted' : 'unchanged',
      source,
      uid: cleanUid,
      admin: true,
      role: effectiveRole,
      claimsUpdated: claimsModified,
    };
  }

  // Not whitelisted (or deactivated/deleted): revoke any active admin claims
  const hasPrivilegedClaims =
    existingClaims.admin === true ||
    typeof existingClaims.adminRole === 'string' ||
    (typeof existingClaims.role === 'string' && Boolean(normalizeRole(existingClaims.role)));

  let claimsUpdated = false;
  if (hasPrivilegedClaims) {
    const nextClaims = buildMergedAdminClaims(existingClaims, null);
    if (!stableClaimsEqual(existingClaims, nextClaims)) {
      await auth.setCustomUserClaims(cleanUid, nextClaims);
      await auth.revokeRefreshTokens(cleanUid);
      claimsUpdated = true;
    }
  }

  if (
    adminDocData &&
    (adminDocData.active !== false || adminDocData.status !== 'suspended') &&
    (adminDocData.whitelistManaged === true || !allowLegacyAdminDocFallback)
  ) {
    await adminDocRef.set(
      {
        active: false,
        status: 'suspended',
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }

  if (claimsUpdated) {
    await writeAuditTrail({
      db,
      FieldValue,
      uid: cleanUid,
      role: null,
      action: 'ADMIN_CLAIMS_REVOKED',
      details: `Revoked admin claims and refresh tokens [${reason}]`,
      severity: 'warning',
    });
  }

  return {
    status: claimsUpdated ? 'revoked' : 'not_whitelisted',
    source: 'admin_whitelist',
    uid: cleanUid,
    admin: false,
    role: null,
    claimsUpdated,
  };
}

async function resolveCandidateUidsFromEntry({ auth, logger }, data) {
  const uids = new Set();
  const explicitUid = normalizeUid(data?.uid);
  if (explicitUid) uids.add(explicitUid);

  const syncedUid = normalizeUid(data?.lastSyncedUid);
  if (syncedUid) uids.add(syncedUid);

  const email = normalizeEmail(data?.email);
  if (email) {
    try {
      const userRecord = await auth.getUserByEmail(email);
      if (userRecord?.uid) {
        uids.add(userRecord.uid);
      }
    } catch (err) {
      if (err?.code !== 'auth/user-not-found') {
        logger?.warn?.(`resolveCandidateUidsFromEntry failed for ${email}: ${err?.message}`);
      }
    }
  }

  return Array.from(uids);
}

export function isMetadataOnlyWhitelistUpdate(beforeData, afterData) {
  if (!beforeData || !afterData) return false;
  return (
    normalizeUid(beforeData.uid) === normalizeUid(afterData.uid) &&
    normalizeEmail(beforeData.email) === normalizeEmail(afterData.email) &&
    normalizeRole(beforeData.role) === normalizeRole(afterData.role) &&
    beforeData.active === afterData.active &&
    (beforeData.displayName || '') === (afterData.displayName || '')
  );
}

/**
 * Handles Firestore `admin_whitelist/{entryId}` create, update, and delete triggers.
 */
export async function handleAdminWhitelistWrite(
  { auth, db, FieldValue, logger },
  { entryId, beforeData, afterData }
) {
  if (beforeData && afterData && isMetadataOnlyWhitelistUpdate(beforeData, afterData)) {
    return { status: 'ignored_metadata_only', entryId, results: [] };
  }

  const candidateUids = new Set();
  for (const uid of await resolveCandidateUidsFromEntry({ auth, logger }, beforeData)) {
    candidateUids.add(uid);
  }
  for (const uid of await resolveCandidateUidsFromEntry({ auth, logger }, afterData)) {
    candidateUids.add(uid);
  }

  if (candidateUids.size === 0) {
    logger?.info?.(
      `admin_whitelist/${entryId} changed, but no matching Firebase Auth user exists yet (will sync on sign-in).`
    );
    return { status: 'deferred_no_auth_user', entryId, results: [] };
  }

  const results = [];
  for (const uid of candidateUids) {
    const res = await syncUserAdminClaims(
      { auth, db, FieldValue, logger },
      uid,
      { reason: `whitelist_trigger:${entryId}`, allowLegacyAdminDocFallback: false }
    );
    results.push(res);
  }

  return { status: 'processed', entryId, results };
}

/**
 * Handles `/admins/{userId}` writes from Super Admin console or backend so Auth custom
 * claims remain aligned with `/admins/{userId}` even when modified directly.
 * Never writes back to `/admins/{userId}` to prevent trigger loops.
 */
export async function handleAdminRoleDocWrite(
  { auth, db, FieldValue, logger },
  { userId, afterData }
) {
  const cleanUid = normalizeUid(userId);
  if (!cleanUid) {
    return { status: 'skipped', reason: 'invalid_uid' };
  }

  let userRecord;
  try {
    userRecord = await auth.getUser(cleanUid);
  } catch (err) {
    if (err?.code === 'auth/user-not-found') {
      return { status: 'user_not_found', uid: cleanUid };
    }
    throw err;
  }

  const existingClaims = sanitizeExistingClaims(userRecord.customClaims);
  const isDocActive =
    Boolean(afterData) &&
    afterData.active !== false &&
    String(afterData.status || '').toLowerCase() !== 'suspended';
  const docRole = isDocActive ? normalizeRole(afterData.role) : null;

  if (docRole) {
    const nextClaims = buildMergedAdminClaims(existingClaims, docRole);
    if (stableClaimsEqual(existingClaims, nextClaims)) {
      return { status: 'unchanged', uid: cleanUid, admin: true, role: docRole };
    }
    await auth.setCustomUserClaims(cleanUid, nextClaims);
    await writeAuditTrail({
      db,
      FieldValue,
      uid: cleanUid,
      role: docRole,
      action: 'ADMIN_CLAIMS_SYNCED_FROM_ROLE_DOC',
      details: `Synchronized custom claims from /admins/${cleanUid}`,
      severity: 'info',
    });
    return { status: 'granted', uid: cleanUid, admin: true, role: docRole };
  }

  const nextClaims = buildMergedAdminClaims(existingClaims, null);
  if (stableClaimsEqual(existingClaims, nextClaims)) {
    return { status: 'unchanged', uid: cleanUid, admin: false, role: null };
  }
  await auth.setCustomUserClaims(cleanUid, nextClaims);
  await auth.revokeRefreshTokens(cleanUid);
  await writeAuditTrail({
    db,
    FieldValue,
    uid: cleanUid,
    role: null,
    action: 'ADMIN_CLAIMS_REVOKED_FROM_ROLE_DOC',
    details: `Revoked custom claims after /admins/${cleanUid} removal or suspension`,
    severity: 'warning',
  });
  return { status: 'revoked', uid: cleanUid, admin: false, role: null };
}

/**
 * Authenticated HTTPS Callable handler (`syncAdminClaims`).
 * Syncs custom claims for the authenticated caller (`request.auth.uid`), or for a target
 * UID/email ONLY when the caller is an active `super_admin`.
 */
export async function handleSyncAdminClaimsCallable(
  { auth, db, FieldValue, logger },
  { authContext, data = {} }
) {
  if (!authContext || !normalizeUid(authContext.uid)) {
    const err = new Error('Authentication required to synchronize admin claims.');
    err.code = 'unauthenticated';
    throw err;
  }

  const callerUid = normalizeUid(authContext.uid);
  const requestedTargetUid = normalizeUid(data?.targetUid);
  const requestedTargetEmail = normalizeEmail(data?.targetEmail);

  let targetUid = callerUid;
  if (
    (requestedTargetUid && requestedTargetUid !== callerUid) ||
    requestedTargetEmail
  ) {
    const callerClaims = authContext.token || {};
    const callerIsSuperAdmin =
      callerClaims.admin === true && normalizeRole(callerClaims.adminRole) === 'super_admin';
    if (!callerIsSuperAdmin) {
      const err = new Error('Only Super Admins may sync claims for another user.');
      err.code = 'permission-denied';
      throw err;
    }
    if (requestedTargetUid) {
      targetUid = requestedTargetUid;
    } else if (requestedTargetEmail) {
      const targetUser = await auth.getUserByEmail(requestedTargetEmail);
      targetUid = targetUser.uid;
    }
  }

  const isSelfSync = targetUid === callerUid;
  const result = await syncUserAdminClaims(
    { auth, db, FieldValue, logger },
    targetUid,
    {
      reason: isSelfSync ? 'callable_self_sync' : `callable_super_admin:${callerUid}`,
      allowLegacyAdminDocFallback: isSelfSync,
    }
  );

  return {
    ok: true,
    uid: targetUid,
    isAdmin: result.admin,
    adminRole: result.role,
    status: result.status,
    claimsUpdated: Boolean(result.claimsUpdated),
  };
}
