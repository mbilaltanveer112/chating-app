import { initializeApp, getApps } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';
import { logger } from 'firebase-functions';
import { onDocumentWritten } from 'firebase-functions/v2/firestore';
import { HttpsError, onCall } from 'firebase-functions/v2/https';
import {
  NAMED_FIRESTORE_DATABASE_ID,
  handleAdminRoleDocWrite,
  handleAdminWhitelistWrite,
  handleSyncAdminClaimsCallable,
} from './src/claimsSync.js';

const app = getApps().length > 0 ? getApps()[0] : initializeApp();
const databaseId = (process.env.FIRESTORE_DATABASE_ID || NAMED_FIRESTORE_DATABASE_ID).trim();
const db = getFirestore(app, databaseId);
const auth = getAuth(app);

const deps = {
  auth,
  db,
  FieldValue,
  logger,
};

/**
 * Automatically grants, updates, or revokes Firebase Auth custom claims (`admin`, `adminRole`)
 * whenever a document in `admin_whitelist/{entryId}` is created, updated, or deleted.
 */
export const onAdminWhitelistWritten = onDocumentWritten(
  {
    document: 'admin_whitelist/{entryId}',
    database: databaseId,
    region: 'us-central1',
  },
  async (event) => {
    const entryId = event.params.entryId;
    const beforeData = event.data?.before?.exists ? event.data.before.data() : null;
    const afterData = event.data?.after?.exists ? event.data.after.data() : null;

    return handleAdminWhitelistWrite(deps, {
      entryId,
      beforeData,
      afterData,
    });
  }
);

/**
 * Fail-closed revocation listener: revokes Firebase Auth custom claims and refresh tokens
 * when `/admins/{userId}` is deleted or marked suspended/inactive.
 * Never grants admin claims from `/admins/{userId}` writes (Spark-compatible backend
 * activation verifies both Firestore and MongoDB before setting custom claims).
 */
export const onAdminRoleDocWritten = onDocumentWritten(
  {
    document: 'admins/{userId}',
    database: databaseId,
    region: 'us-central1',
  },
  async (event) => {
    const userId = event.params.userId;
    const afterData = event.data?.after?.exists ? event.data.after.data() : null;

    return handleAdminRoleDocWrite(deps, {
      userId,
      afterData,
    });
  }
);

/**
 * Callable Cloud Function invoked after client authentication to verify and sync
 * custom claims against `admin_whitelist` (by UID or verified email) before ID token refresh.
 */
export const syncAdminClaims = onCall(
  {
    region: 'us-central1',
  },
  async (request) => {
    try {
      return await handleSyncAdminClaimsCallable(deps, {
        authContext: request.auth,
        data: request.data || {},
      });
    } catch (err) {
      if (err?.code === 'unauthenticated') {
        throw new HttpsError('unauthenticated', err.message);
      }
      if (err?.code === 'permission-denied') {
        throw new HttpsError('permission-denied', err.message);
      }
      if (err?.code === 'auth/user-not-found') {
        throw new HttpsError('not-found', 'Target user was not found.');
      }
      logger.error('syncAdminClaims failed', err);
      throw new HttpsError('internal', 'Failed to synchronize admin claims.');
    }
  }
);
