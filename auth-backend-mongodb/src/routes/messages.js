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
    const configured = isCryptoConfigured();
    res.json({
      ok: true,
      mode: ENCRYPTION_MODE_SERVER_V1,
      configured,
      isEndToEndEncrypted: false,
      disclosure:
        'PulseChat uses server-managed encryption (TLS in transit and AES-256-GCM at rest). Verified Super Admins can access message content for moderation and security.'
    });
  });

  // POST /messages/send-encrypted — Encrypts content on server and stores server_managed_v1 envelope
  router.post('/send-encrypted', async (req, res) => {
    try {
      const user = await requireUserBearer(req, res);
      if (!user) return;

      if (!isCryptoConfigured()) {
        return res.status(503).json({
          error: 'Server-managed message encryption key is not configured on the backend.'
        });
      }

      const chatId = String(req.body?.chatId || '').trim();
      const ctx = await requireChatMember(chatId, user.uid, res);
      if (!ctx) return;

      if (ctx.chatData.type === 'direct' && (await isDirectChatBlocked(firestoreDb, ctx.memberUids))) {
        return res.status(403).json({ error: 'Messaging is disabled because one participant has blocked the other.' });
      }

      const messageIdRaw = String(req.body?.messageId || '').trim();
      const messageId = messageIdRaw
        ? (SAFE_ID_REGEX.test(messageIdRaw) ? messageIdRaw : null)
        : `msg_${crypto.randomUUID().replace(/-/g, '').slice(0, 20)}`;
      if (!messageId) {
        return res.status(400).json({ error: 'Invalid message ID.' });
      }

      const type = String(req.body?.type || 'text').trim();
      if (!VALID_MESSAGE_TYPES.has(type)) {
        return res.status(400).json({ error: 'Unsupported message type.' });
      }

      const text = String(req.body?.text || '').slice(0, MAX_TEXT_LENGTH);
      const mediaData = typeof req.body?.mediaData === 'string' ? req.body.mediaData : '';
      if (mediaData.length > MAX_MEDIA_DATA_LENGTH) {
        return res.status(413).json({ error: 'Inline media attachment exceeds maximum allowed size.' });
      }

      const replyToPreview = String(req.body?.replyToPreview || '').slice(0, 200);
      const replyToMessageId = String(req.body?.replyToMessageId || '').trim().slice(0, 128);
      const replyToSenderName = String(req.body?.replyToSenderName || '').trim().slice(0, 50);
      const senderName = String(
        req.body?.senderName ||
          ctx.chatData.memberNames?.[user.uid] ||
          user.name ||
          'PulseChat User'
      )
        .trim()
        .slice(0, 50) || 'PulseChat User';

      const keyConfig = getKeyConfig();
      const envelope = encryptMessageEnvelope({
        chatId,
        messageId,
        senderId: user.uid,
        text,
        replyToPreview,
        mediaData,
        keyConfig
      });

      const ts = serverTimestamp();
      const messageDoc = {
        chatId,
        senderId: user.uid,
        senderName,
        memberUids: ctx.memberUids,
        type,
        // Never persist plaintext message body when server_managed_v1 envelope is stored
        text: '',
        mediaData: '',
        deliveredByUids: [user.uid],
        readByUids: [user.uid],
        reactions: {},
        deleted: false,
        isEncrypted: true,
        encryptionVersion: 2,
        encryptionMode: envelope.encryptionMode,
        serverKeyId: envelope.serverKeyId,
        serverEncryptedPayload: envelope.serverEncryptedPayload,
        serverEncryptedMedia: envelope.serverEncryptedMedia,
        serverWrappedDek: envelope.serverWrappedDek,
        migratedFromLegacy: false,
        expiresAtEpochMs: Math.max(0, Number(req.body?.expiresAtEpochMs || 0) || 0),
        createdAt: ts,
        updatedAt: ts
      };

      const mediaUrl = typeof req.body?.mediaUrl === 'string' ? req.body.mediaUrl.trim().slice(0, 2048) : '';
      const mediaStoragePath =
        typeof req.body?.mediaStoragePath === 'string' ? req.body.mediaStoragePath.trim().slice(0, 300) : '';
      const mediaFileName =
        typeof req.body?.mediaFileName === 'string' ? req.body.mediaFileName.trim().slice(0, 200) : '';
      const mediaMimeType =
        typeof req.body?.mediaMimeType === 'string' ? req.body.mediaMimeType.trim().slice(0, 100) : '';
      const mediaSizeBytes = Number(req.body?.mediaSizeBytes);
      const durationMs = Number(req.body?.durationMs);
      const forwardedFrom =
        typeof req.body?.forwardedFrom === 'string' ? req.body.forwardedFrom.trim().slice(0, 50) : '';
      const systemEventType =
        typeof req.body?.systemEventType === 'string' ? req.body.systemEventType.trim().slice(0, 40) : '';

      if (mediaUrl) messageDoc.mediaUrl = mediaUrl;
      if (mediaStoragePath) messageDoc.mediaStoragePath = mediaStoragePath;
      if (mediaFileName) messageDoc.mediaFileName = mediaFileName;
      if (mediaMimeType) messageDoc.mediaMimeType = mediaMimeType;
      if (Number.isFinite(mediaSizeBytes) && mediaSizeBytes >= 0) messageDoc.mediaSizeBytes = Math.round(mediaSizeBytes);
      if (Number.isFinite(durationMs) && durationMs >= 0 && durationMs <= 600_000) {
        messageDoc.durationMs = Math.round(durationMs);
      }
      if (Array.isArray(req.body?.waveform)) {
        messageDoc.waveform = req.body.waveform
          .slice(0, 64)
          .map((n) => Math.max(0, Math.min(100, Math.round(Number(n) || 0))));
      }
      if (replyToMessageId && SAFE_ID_REGEX.test(replyToMessageId)) {
        messageDoc.replyToMessageId = replyToMessageId;
        messageDoc.replyToSenderName = replyToSenderName;
        // Keep replyToPreview encrypted inside serverEncryptedPayload
        messageDoc.replyToPreview = '';
      }
      if (forwardedFrom) messageDoc.forwardedFrom = forwardedFrom;
      if (systemEventType) messageDoc.systemEventType = systemEventType;

      const msgRef = ctx.chatRef.collection('messages').doc(messageId);
      const preview = sanitizePreview(type, ''); // Do not store plaintext preview in unencrypted chat summary

      const batch = firestoreDb.batch();
      batch.set(msgRef, messageDoc);
      batch.update(ctx.chatRef, {
        lastMessageText: type === 'text' ? 'Encrypted message' : preview,
        lastMessageType: type,
        lastMessageSenderId: user.uid,
        lastMessageAt: ts,
        deliveredByUids: [user.uid],
        readByUids: [user.uid],
        updatedAt: ts
      });
      await batch.commit();

      return res.status(201).json({
        ok: true,
        messageId,
        chatId,
        encryptionMode: envelope.encryptionMode,
        serverKeyId: envelope.serverKeyId
      });
    } catch {
      return res.status(500).json({ error: 'Unable to encrypt and store message.' });
    }
  });

  // POST /messages/decrypt-batch — Decrypts server_managed_v1 messages for an authorized chat participant
  router.post('/decrypt-batch', async (req, res) => {
    try {
      const user = await requireUserBearer(req, res);
      if (!user) return;

      if (!isCryptoConfigured()) {
        return res.status(503).json({
          error: 'Server-managed message encryption key is not configured on the backend.'
        });
      }

      const chatId = String(req.body?.chatId || '').trim();
      const ctx = await requireChatMember(chatId, user.uid, res);
      if (!ctx) return;

      const messageIdsRaw = Array.isArray(req.body?.messageIds) ? req.body.messageIds : [];
      const messageIds = [...new Set(messageIdsRaw.map((id) => String(id || '').trim()).filter((id) => SAFE_ID_REGEX.test(id)))]
        .slice(0, MAX_DECRYPT_BATCH_SIZE);

      if (messageIds.length === 0) {
        return res.json({ ok: true, items: {} });
      }

      const includeMedia = Boolean(req.body?.includeMedia);
      const keyConfig = getKeyConfig();
      const refs = messageIds.map((id) => ctx.chatRef.collection('messages').doc(id));
      const snaps = await firestoreDb.getAll(...refs);

      const items = {};
      for (const snap of snaps) {
        if (!snap.exists) continue;
        const data = snap.data() || {};
        const memberUids = Array.isArray(data.memberUids) ? data.memberUids : ctx.memberUids;
        if (!memberUids.includes(user.uid)) continue;
        if (data.deleted === true) {
          items[snap.id] = { ok: false, deleted: true };
          continue;
        }

        const mode = classifyMessageEncryptionMode(data);
        if (mode !== ENCRYPTION_MODE_SERVER_V1) {
          items[snap.id] = { ok: false, encryptionMode: mode };
          continue;
        }

        try {
          const decrypted = decryptMessageEnvelope({
            chatId,
            messageId: snap.id,
            senderId: data.senderId || '',
            serverKeyId: data.serverKeyId || '',
            serverEncryptedPayload: data.serverEncryptedPayload || '',
            serverEncryptedMedia: data.serverEncryptedMedia || '',
            serverWrappedDek: data.serverWrappedDek || '',
            includeMedia,
            keyConfig
          });
          items[snap.id] = {
            ok: true,
            encryptionMode: ENCRYPTION_MODE_SERVER_V1,
            text: decrypted.text,
            replyToPreview: decrypted.replyToPreview,
            hasEncryptedMedia: decrypted.hasEncryptedMedia,
            ...(includeMedia && decrypted.mediaData ? { mediaData: decrypted.mediaData } : {})
          };
        } catch {
          items[snap.id] = { ok: false, encryptionMode: mode, error: 'decryption_failed' };
        }
      }

      return res.json({ ok: true, chatId, items });
    } catch {
      return res.status(500).json({ error: 'Unable to decrypt messages.' });
    }
  });

  // GET /messages/:chatId/:messageId/media — Authorized participant retrieval of decrypted inline media
  router.get('/:chatId/:messageId/media', async (req, res) => {
    try {
      const user = await requireUserBearer(req, res);
      if (!user) return;

      if (!isCryptoConfigured()) {
        return res.status(503).json({
          error: 'Server-managed message encryption key is not configured on the backend.'
        });
      }

      const chatId = String(req.params.chatId || '').trim();
      const messageId = String(req.params.messageId || '').trim();
      if (!SAFE_ID_REGEX.test(messageId)) {
        return res.status(400).json({ error: 'Invalid message ID.' });
      }

      const ctx = await requireChatMember(chatId, user.uid, res);
      if (!ctx) return;

      const msgSnap = await ctx.chatRef.collection('messages').doc(messageId).get();
      if (!msgSnap.exists) {
        return res.status(404).json({ error: 'Message not found.' });
      }
      const data = msgSnap.data() || {};
      const mode = classifyMessageEncryptionMode(data);
      if (mode !== ENCRYPTION_MODE_SERVER_V1) {
        return res.status(409).json({
          error: 'Message media is not in server-managed encrypted format.',
          encryptionMode: mode
        });
      }

      const decrypted = decryptMessageEnvelope({
        chatId,
        messageId,
        senderId: data.senderId || '',
        serverKeyId: data.serverKeyId || '',
        serverEncryptedPayload: '',
        serverEncryptedMedia: data.serverEncryptedMedia || '',
        serverWrappedDek: data.serverWrappedDek || '',
        includeMedia: true,
        keyConfig: getKeyConfig()
      });

      return res.json({
        ok: true,
        chatId,
        messageId,
        mediaData: decrypted.mediaData || '',
        mediaUrl: data.mediaUrl || '',
        mediaMimeType: data.mediaMimeType || '',
        mediaFileName: data.mediaFileName || '',
        durationMs: Number(data.durationMs || 0)
      });
    } catch {
      return res.status(500).json({ error: 'Unable to retrieve decrypted media.' });
    }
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
      const policyVersion = 'server_managed_v1';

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
            e2eeEnabled: false,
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
        migrationConsentStatus: consentRaw || 'pending',
        recordedAtEpochMs: nowMs
      });
    } catch {
      return res.status(500).json({ error: 'Unable to record privacy consent.' });
    }
  });

  return router;
}
