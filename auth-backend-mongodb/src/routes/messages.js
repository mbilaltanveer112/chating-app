import crypto from 'node:crypto';
import express from 'express';
import { FieldValue } from 'firebase-admin/firestore';
import {
  ENCRYPTION_MODE_SERVER_V1,
  classifyMessageEncryptionMode,
  decryptMessageEnvelope,
  encryptMessageEnvelope,
  getActiveKeyConfig,
  isMessageCryptoConfigured
} from '../messageCrypto.js';

const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;
const VALID_MESSAGE_TYPES = new Set([
  'text',
  'image',
  'video',
  'document',
  'voice',
  'ai_image',
  'call',
  'system'
]);
const VALID_CONSENT_STATUSES = new Set(['accepted', 'declined']);
const MAX_DECRYPT_BATCH_SIZE = 100;
const MAX_TEXT_LENGTH = 4000;
const MAX_MEDIA_DATA_LENGTH = 900_000;

function sanitizePreview(type, text) {
  switch (type) {
    case 'image':
      return 'Photo';
    case 'ai_image':
      return 'AI Image';
    case 'video':
      return 'Video';
    case 'voice':
      return 'Voice message';
    case 'document':
      return 'Document';
    case 'call':
      return 'Call';
    default: {
      const clean = String(text || '').trim().replace(/\s+/g, ' ');
      return clean ? clean.slice(0, 80) : 'Message';
    }
  }
}

async function isDirectChatBlocked(firestoreDb, memberUids) {
  if (!firestoreDb || !Array.isArray(memberUids) || memberUids.length !== 2) return false;
  const [uidA, uidB] = memberUids;
  const [aBlocksB, bBlocksA] = await Promise.all([
    firestoreDb.collection('users').doc(uidA).collection('blocked_users').doc(uidB).get().catch(() => null),
    firestoreDb.collection('users').doc(uidB).collection('blocked_users').doc(uidA).get().catch(() => null)
  ]);
  return Boolean(aBlocksB?.exists || bBlocksA?.exists);
}

export function createMessagesRouter({
  firebaseAuth,
  firestoreDb = null,
  userConsentsCol = null,
  getKeyConfig = () => getActiveKeyConfig(),
  isCryptoConfigured = () => isMessageCryptoConfigured(),
  serverTimestamp = () => FieldValue.serverTimestamp()
}) {
  const router = express.Router();
  router.use(express.json({ limit: '2mb' }));

  async function requireUserBearer(req, res) {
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
    try {
      const decoded = await firebaseAuth.verifyIdToken(idToken);
      return {
        uid: decoded.uid,
        name: decoded.name || decoded.username || ''
      };
    } catch {
      res.status(401).json({ error: 'Session expired. Please sign in again.' });
      return null;
    }
  }

  async function requireChatMember(chatId, uid, res) {
    if (!SAFE_ID_REGEX.test(chatId)) {
      res.status(400).json({ error: 'Invalid chat ID.' });
      return null;
    }
    if (!firestoreDb) {
      res.status(503).json({ error: 'Firestore Admin is not configured.' });
      return null;
    }
    const chatRef = firestoreDb.collection('chats').doc(chatId);
    const chatSnap = await chatRef.get();
    if (!chatSnap.exists) {
      res.status(404).json({ error: 'Conversation not found.' });
      return null;
    }
    const chatData = chatSnap.data() || {};
    const memberUids = Array.isArray(chatData.memberUids)
      ? chatData.memberUids.filter((u) => typeof u === 'string' && SAFE_ID_REGEX.test(u))
      : [];
    if (!memberUids.includes(uid)) {
      res.status(403).json({ error: 'You are not a member of this conversation.' });
      return null;
    }
    return { chatRef, chatData, memberUids };
  }

  // GET /messages/encryption-status — Public-safe status (never leaks key material)
  router.get('/encryption-status', (_req, res) => {
    res.json({
      ok: true,
      mode: 'e2ee_x3dh_aes256gcm_v1',
      configured: false,
      isEndToEndEncrypted: true,
      serverManagedEncryptionDisabled: true,
      disclosure:
        'PulseChat uses strict client-side end-to-end encryption (ECDH P-256 + HKDF-SHA256 + AES-256-GCM). Messages and media are encrypted on your device before upload, and neither the server nor administrators can decrypt them.'
    });
  });

  // POST /messages/send-encrypted — Disabled under strict client-side E2EE policy
  router.post('/send-encrypted', async (req, res) => {
    const user = await requireUserBearer(req, res);
    if (!user) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Server-managed encryption is disabled. PulseChat enforces strict client-side end-to-end encryption.'
    });
  });

  // POST /messages/decrypt-batch — Disabled under strict client-side E2EE policy
  router.post('/decrypt-batch', async (req, res) => {
    const user = await requireUserBearer(req, res);
    if (!user) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Server-managed decryption is disabled. Private messages use client-side end-to-end encryption.'
    });
  });

  // GET /messages/:chatId/:messageId/media — Disabled under strict client-side E2EE policy
  router.get('/:chatId/:messageId/media', async (req, res) => {
    const user = await requireUserBearer(req, res);
    if (!user) return;
    return res.status(403).json({
      ok: false,
      e2eeEnforced: true,
      error:
        'Server-managed media decryption is disabled. Private media uses client-side end-to-end encryption.'
    });
  });

  // POST /messages/consent — Records explicit user acknowledgment / migration consent
  router.post('/consent', async (req, res) => {
    try {
      const user = await requireUserBearer(req, res);
      if (!user) return;

      const consentRaw = String(req.body?.migrationConsentStatus || '').trim().toLowerCase();
      if (consentRaw && !VALID_CONSENT_STATUSES.has(consentRaw)) {
        return res.status(400).json({ error: 'Invalid consent status. Use accepted or declined.' });
      }
      const disclosureAccepted = Boolean(req.body?.disclosureAccepted);
      const nowMs = Date.now();
      const policyVersion = 'e2ee_x3dh_aes256gcm_v1';

      if (userConsentsCol) {
        await userConsentsCol.updateOne(
          { uid: user.uid },
          {
            $set: {
              uid: user.uid,
              policyVersion,
              ...(disclosureAccepted ? { adminAccessDisclosureAcceptedAtEpochMs: nowMs } : {}),
              ...(consentRaw ? { migrationConsentStatus: consentRaw, migrationConsentUpdatedAtEpochMs: nowMs } : {}),
              updatedAt: new Date(nowMs)
            },
            $setOnInsert: {
              createdAt: new Date(nowMs)
            }
          },
          { upsert: true }
        );
      }

      if (firestoreDb) {
        const privacyRef = firestoreDb
          .collection('users')
          .doc(user.uid)
          .collection('security')
          .doc('privacy_settings');
        const snap = await privacyRef.get().catch(() => null);
        const updateFields = {
          encryptionPolicyVersion: policyVersion,
          e2eeEnabled: true,
          updatedAt: serverTimestamp()
        };
        if (disclosureAccepted) {
          updateFields.adminAccessDisclosureAcceptedAtEpochMs = nowMs;
        }
        if (consentRaw) {
          updateFields.migrationConsentStatus = consentRaw;
        }
        if (snap && snap.exists) {
          await privacyRef.update(updateFields);
        } else {
          await privacyRef.set({
            docType: 'privacy_settings',
            lastSeenVisibility: 'everyone',
            onlineVisibility: 'everyone',
            screenshotMode: 'allow',
            defaultDisappearingSeconds: 0,
            spamProtectionLevel: 'standard',
            e2eeEnabled: true,
            ...updateFields,
            createdAt: serverTimestamp()
          });
        }
      }

      return res.json({
        ok: true,
        uid: user.uid,
        policyVersion,
        disclosureAccepted,
        migrationConsentStatus: consentRaw || 'declined',
        recordedAtEpochMs: nowMs
      });
    } catch {
      return res.status(500).json({ error: 'Unable to record privacy consent.' });
    }
  });

  return router;
}
