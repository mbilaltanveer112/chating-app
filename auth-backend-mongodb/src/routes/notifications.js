import express from 'express';

const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;
const SAFE_DEVICE_ID_REGEX = /^[a-zA-Z0-9._-]{1,128}$/;
const VALID_PLATFORMS = new Set(['android', 'ios', 'web']);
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

const PERMANENT_INVALID_TOKEN_CODES = new Set([
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token',
  'messaging/invalid-argument'
]);

export function validateFcmToken(raw) {
  if (typeof raw !== 'string') {
    return { valid: false, error: 'FCM token must be a string.' };
  }
  const token = raw.trim();
  if (token.length < 20 || token.length > 4096 || /\s/.test(token)) {
    return { valid: false, error: 'Invalid FCM registration token format.' };
  }
  return { valid: true, token };
}

export function validateDeviceId(raw) {
  if (typeof raw !== 'string') {
    return { valid: false, error: 'Device ID is required.' };
  }
  const deviceId = raw.trim();
  if (!SAFE_DEVICE_ID_REGEX.test(deviceId)) {
    return { valid: false, error: 'Invalid device ID format.' };
  }
  return { valid: true, deviceId };
}

export function sanitizeHttpsUrl(raw) {
  if (typeof raw !== 'string') return '';
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 500) return '';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return '';
    const host = parsed.hostname.toLowerCase();
    if (
      host === 'localhost' ||
      host === '::1' ||
      host.startsWith('127.') ||
      host.startsWith('10.') ||
      host.startsWith('169.254.') ||
      host.startsWith('192.168.') ||
      /^172\.(1[6-9]|2\d|3[0-1])\./.test(host)
    ) {
      return '';
    }
    return parsed.toString();
  } catch {
    return '';
  }
}

export function buildNotificationPreview({ messageType, preview, isEncrypted }) {
  const cleanPreview = typeof preview === 'string' ? preview.trim().slice(0, 220) : '';
  if (isEncrypted) {
    switch (messageType) {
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
      default:
        return 'New encrypted message';
    }
  }
  if (cleanPreview) return cleanPreview;
  switch (messageType) {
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
    default:
      return 'Sent you a message';
  }
}

async function defaultResolveChatPushContext({ firestoreDb, chatId, senderUid }) {
  if (!firestoreDb) {
    throw new Error('Firestore Admin is not configured on backend.');
  }

  const chatSnap = await firestoreDb.collection('chats').doc(chatId).get();
  if (!chatSnap.exists) {
    return { allowed: false, status: 404, error: 'Conversation not found.' };
  }
  const chatData = chatSnap.data() || {};
  const memberUids = Array.isArray(chatData.memberUids)
    ? chatData.memberUids.filter((u) => typeof u === 'string' && SAFE_ID_REGEX.test(u))
    : [];
  if (!memberUids.includes(senderUid)) {
    return { allowed: false, status: 403, error: 'Not authorized to notify members of this conversation.' };
  }

  const memberNames =
    chatData.memberNames && typeof chatData.memberNames === 'object' ? chatData.memberNames : {};

  let senderName =
    typeof memberNames[senderUid] === 'string' && memberNames[senderUid].trim()
      ? memberNames[senderUid].trim().slice(0, 60)
      : '';
  let senderPhotoUrl = '';

  const senderPublicSnap = await firestoreDb.collection('public_profiles').doc(senderUid).get();
  if (senderPublicSnap.exists) {
    const pub = senderPublicSnap.data() || {};
    if (!senderName && typeof pub.displayName === 'string' && pub.displayName.trim()) {
      senderName = pub.displayName.trim().slice(0, 60);
    }
    senderPhotoUrl = sanitizeHttpsUrl(pub.photoUrl);
  }
  if (!senderName) {
    senderName = 'New Message';
  }

  const isGroup = chatData.type === 'group';
  const chatTitle =
    typeof chatData.title === 'string' && chatData.title.trim()
      ? chatData.title.trim().slice(0, 80)
      : senderName;

  const candidateRecipientUids = memberUids.filter((uid) => uid !== senderUid);
  const recipients = [];

  for (const recipientUid of candidateRecipientUids) {
    // Enforce bidirectional block checks before notifying
    const [blockedByRecipient, blockedBySender] = await Promise.all([
      firestoreDb
        .collection('users')
        .doc(recipientUid)
        .collection('blocked_users')
        .doc(senderUid)
        .get(),
      firestoreDb
        .collection('users')
        .doc(senderUid)
        .collection('blocked_users')
        .doc(recipientUid)
        .get()
    ]);
    if (blockedByRecipient.exists || blockedBySender.exists) {
      continue;
    }

    const [userSnap, chatLockSnap, tokensSnap] = await Promise.all([
      firestoreDb.collection('users').doc(recipientUid).get(),
      firestoreDb
        .collection('users')
        .doc(recipientUid)
        .collection('security')
        .doc('chat_lock')
        .get(),
      firestoreDb.collection('users').doc(recipientUid).collection('fcm_tokens').get()
    ]);

    const userData = userSnap.exists ? userSnap.data() || {} : {};
    if (userData.notificationsEnabled === false) {
      continue;
    }

    const lockedIds =
      chatLockSnap.exists && Array.isArray(chatLockSnap.data()?.lockedChatIds)
        ? chatLockSnap.data().lockedChatIds
        : [];
    const isLockedChat = lockedIds.includes(chatId);

    const firestoreTokens = [];
    if (tokensSnap && Array.isArray(tokensSnap.docs)) {
      for (const doc of tokensSnap.docs) {
        const d = doc.data() || {};
        const check = validateFcmToken(d.token);
        if (check.valid) {
          firestoreTokens.push({
            uid: recipientUid,
            deviceId: doc.id,
            token: check.token,
            source: 'firestore'
          });
        }
      }
    }

    recipients.push({
      uid: recipientUid,
      isLockedChat,
      firestoreTokens
    });
  }

  return {
    allowed: true,
    isGroup,
    chatTitle,
    senderName,
    senderPhotoUrl,
    recipients
  };
}

async function defaultDeleteFirestoreToken(firestoreDb, uid, deviceId) {
  if (!firestoreDb || !uid || !deviceId) return;
  try {
    await firestoreDb
      .collection('users')
      .doc(uid)
      .collection('fcm_tokens')
      .doc(deviceId)
      .delete();
  } catch {
    // Best-effort cleanup
  }
}

export function createNotificationsRouter({
  fcmTokensCol,
  dispatchesCol,
  firebaseAuth,
  firebaseMessaging,
  firestoreDb = null,
  resolveChatPushContext = defaultResolveChatPushContext,
  deleteFirestoreToken = defaultDeleteFirestoreToken
}) {
  const router = express.Router();

  async function requireFirebaseBearer(req, res) {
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
      return await firebaseAuth.verifyIdToken(idToken);
    } catch {
      res.status(401).json({ error: 'Authentication session expired. Please sign in again.' });
      return null;
    }
  }

  // POST /notifications/register-token
  router.post('/register-token', async (req, res) => {
    try {
      const decoded = await requireFirebaseBearer(req, res);
      if (!decoded) return;

      const tokenCheck = validateFcmToken(req.body?.token);
      if (!tokenCheck.valid) {
        return res.status(400).json({ error: tokenCheck.error });
      }
      const deviceCheck = validateDeviceId(req.body?.deviceId);
      if (!deviceCheck.valid) {
        return res.status(400).json({ error: deviceCheck.error });
      }
      const rawPlatform = typeof req.body?.platform === 'string' ? req.body.platform.trim().toLowerCase() : 'android';
      const platform = VALID_PLATFORMS.has(rawPlatform) ? rawPlatform : 'android';
      const appVersion =
        typeof req.body?.appVersion === 'string' ? req.body.appVersion.trim().slice(0, 32) : '';

      const uid = decoded.uid;
      const now = new Date();

      // Reassign token if another user previously owned this physical device token
      await fcmTokensCol.deleteMany({
        token: tokenCheck.token,
        $or: [{ uid: { $ne: uid } }, { deviceId: { $ne: deviceCheck.deviceId } }]
      });

      await fcmTokensCol.updateOne(
        { uid, deviceId: deviceCheck.deviceId },
        {
          $set: {
            uid,
            deviceId: deviceCheck.deviceId,
            token: tokenCheck.token,
            platform,
            appVersion,
            updatedAt: now
          },
          $setOnInsert: {
            createdAt: now
          }
        },
        { upsert: true }
      );

      return res.json({
        ok: true,
        uid,
        deviceId: deviceCheck.deviceId
      });
    } catch {
      return res.status(500).json({ error: 'Failed to register push notification token.' });
    }
  });

  // DELETE /notifications/register-token
  router.delete('/register-token', async (req, res) => {
    try {
      const decoded = await requireFirebaseBearer(req, res);
      if (!decoded) return;

      const uid = decoded.uid;
      const rawDeviceId = req.body?.deviceId ?? req.query?.deviceId;
      const rawToken = req.body?.token ?? req.query?.token;

      let removed = 0;
      if (typeof rawDeviceId === 'string' && rawDeviceId.trim()) {
        const deviceCheck = validateDeviceId(rawDeviceId);
        if (!deviceCheck.valid) {
          return res.status(400).json({ error: deviceCheck.error });
        }
        const del = await fcmTokensCol.deleteOne({ uid, deviceId: deviceCheck.deviceId });
        removed += del?.deletedCount || 0;
        await deleteFirestoreToken(firestoreDb, uid, deviceCheck.deviceId);
      }

      if (typeof rawToken === 'string' && rawToken.trim()) {
        const tokenCheck = validateFcmToken(rawToken);
        if (tokenCheck.valid) {
          const del = await fcmTokensCol.deleteMany({ uid, token: tokenCheck.token });
          removed += del?.deletedCount || 0;
        }
      }

      return res.json({ ok: true, removed });
    } catch {
      return res.status(500).json({ error: 'Failed to remove push notification token.' });
    }
  });

  // POST /notifications/send-message
  router.post('/send-message', async (req, res) => {
    try {
      const decoded = await requireFirebaseBearer(req, res);
      if (!decoded) return;

      const senderUid = decoded.uid;
      const chatId = typeof req.body?.chatId === 'string' ? req.body.chatId.trim() : '';
      const messageId = typeof req.body?.messageId === 'string' ? req.body.messageId.trim() : '';
      if (!SAFE_ID_REGEX.test(chatId) || !SAFE_ID_REGEX.test(messageId)) {
        return res.status(400).json({ error: 'Valid chatId and messageId are required.' });
      }

      const rawType = typeof req.body?.messageType === 'string' ? req.body.messageType.trim().toLowerCase() : 'text';
      const messageType = VALID_MESSAGE_TYPES.has(rawType) ? rawType : 'text';
      const isEncrypted = Boolean(req.body?.isEncrypted);
      const sentAtEpochMs =
        typeof req.body?.sentAtEpochMs === 'number' && Number.isFinite(req.body.sentAtEpochMs) && req.body.sentAtEpochMs > 0
          ? Math.floor(req.body.sentAtEpochMs)
          : Date.now();

      const context = await resolveChatPushContext({
        firestoreDb,
        chatId,
        senderUid
      });
      if (!context.allowed) {
        return res.status(context.status || 403).json({ error: context.error || 'Forbidden.' });
      }

      const safePreview = buildNotificationPreview({
        messageType,
        preview: req.body?.preview,
        isEncrypted
      });

      let totalSent = 0;
      let totalFailed = 0;
      let tokensRemoved = 0;
      let skippedDuplicates = 0;

      for (const recipient of context.recipients) {
        if (!recipient.uid || recipient.uid === senderUid) continue;

        // Idempotent per (messageId, recipientUid) deduplication
        const dedupKey = `${chatId}:${messageId}:${recipient.uid}`;
        if (dispatchesCol) {
          try {
            await dispatchesCol.insertOne({
              dedupKey,
              chatId,
              messageId,
              recipientUid: recipient.uid,
              createdAt: new Date()
            });
          } catch (err) {
            if (err && err.code === 11000) {
              skippedDuplicates += 1;
              continue;
            }
            throw err;
          }
        }

        const mongoDocs = await fcmTokensCol.find({ uid: recipient.uid }).toArray();
        const tokenMap = new Map();

        for (const doc of mongoDocs) {
          const check = validateFcmToken(doc.token);
          if (check.valid) {
            tokenMap.set(check.token, {
              uid: recipient.uid,
              deviceId: doc.deviceId || '',
              token: check.token,
              inMongo: true,
              inFirestore: false
            });
          }
        }
        for (const fsEntry of recipient.firestoreTokens || []) {
          const existing = tokenMap.get(fsEntry.token);
          if (existing) {
            existing.inFirestore = true;
            if (!existing.deviceId) existing.deviceId = fsEntry.deviceId;
          } else {
            tokenMap.set(fsEntry.token, {
              uid: recipient.uid,
              deviceId: fsEntry.deviceId || '',
              token: fsEntry.token,
              inMongo: false,
              inFirestore: true
            });
          }
        }

        const targets = Array.from(tokenMap.values());
        if (targets.length === 0) continue;

        const displayTitle = recipient.isLockedChat
          ? 'Locked Chat'
          : context.isGroup
            ? `${context.senderName} • ${context.chatTitle}`
            : context.senderName;

        const displayBody = recipient.isLockedChat ? 'New private message' : safePreview;

        const dataPayload = {
          type: 'chat_message',
          chatId,
          messageId,
          senderId: senderUid,
          senderName: recipient.isLockedChat ? 'Locked Chat' : context.senderName,
          chatTitle: recipient.isLockedChat ? 'Locked Chat' : context.chatTitle,
          isGroup: context.isGroup ? 'true' : 'false',
          senderPhotoUrl: recipient.isLockedChat ? '' : context.senderPhotoUrl || '',
          preview: displayBody,
          messageType,
          isEncrypted: isEncrypted ? 'true' : 'false',
          isLockedChat: recipient.isLockedChat ? 'true' : 'false',
          sentAtEpochMs: String(sentAtEpochMs),
          channelId: 'pulsechat_messages',
          title: displayTitle
        };

        // High-priority data message wakes Android FirebaseMessagingService in foreground,
        // background, terminated, and locked-screen states for full MessagingStyle + dedup + privacy control.
        const multicastMessage = {
          tokens: targets.map((t) => t.token),
          data: dataPayload,
          android: {
            priority: 'high',
            ttl: 28 * 24 * 60 * 60 * 1000,
            collapseKey: `chat_${chatId}`
          }
        };

        const batchResponse = await firebaseMessaging.sendEachForMulticast(multicastMessage);
        totalSent += batchResponse.successCount || 0;
        totalFailed += batchResponse.failureCount || 0;

        if (Array.isArray(batchResponse.responses)) {
          for (let i = 0; i < batchResponse.responses.length; i += 1) {
            const resp = batchResponse.responses[i];
            if (resp && !resp.success) {
              const code = resp.error?.code || '';
              if (PERMANENT_INVALID_TOKEN_CODES.has(code)) {
                const bad = targets[i];
                if (bad) {
                  await fcmTokensCol.deleteMany({ token: bad.token });
                  if (bad.inFirestore && bad.deviceId) {
                    await deleteFirestoreToken(firestoreDb, bad.uid, bad.deviceId);
                  }
                  tokensRemoved += 1;
                }
              }
            }
          }
        }
      }

      return res.json({
        ok: true,
        sentCount: totalSent,
        failedCount: totalFailed,
        tokensRemoved,
        skippedDuplicates
      });
    } catch {
      return res.status(500).json({ error: 'Failed to dispatch push notifications.' });
    }
  });

  const VALID_CALL_EVENTS = new Set([
    'incoming_call',
    'missed_call',
    'call_cancelled',
    'call_ended'
  ]);

  router.post('/send-call', async (req, res) => {
    const decoded = await requireFirebaseBearer(req, res);
    if (!decoded) return;
    if (!firebaseMessaging) {
      return res.status(503).json({ error: 'Firebase Messaging is not configured on backend.' });
    }

    const callerUid = String(decoded.uid || '').trim();
    const callId = String(req.body?.callId || '').trim();
    const chatId = String(req.body?.chatId || '').trim();
    const calleeId = String(req.body?.calleeId || '').trim();
    const eventType = String(req.body?.eventType || '').trim();
    const isVideo = req.body?.isVideo === true;

    if (!SAFE_ID_REGEX.test(callId)) {
      return res.status(400).json({ error: 'Invalid callId.' });
    }
    if (!SAFE_ID_REGEX.test(calleeId) || calleeId === callerUid) {
      return res.status(400).json({ error: 'Invalid calleeId.' });
    }
    if (chatId && !SAFE_ID_REGEX.test(chatId)) {
      return res.status(400).json({ error: 'Invalid chatId.' });
    }
    if (!VALID_CALL_EVENTS.has(eventType)) {
      return res.status(400).json({ error: 'Invalid call eventType.' });
    }

    try {
      let callerName = 'PulseChat User';
      let callerPhotoUrl = '';
      if (firestoreDb) {
        const callSnap = await firestoreDb.collection('calls').doc(callId).get();
        if (!callSnap.exists) {
          return res.status(404).json({ error: 'Call session not found.' });
        }
        const callData = callSnap.data() || {};
        if (callData.callerId !== callerUid || callData.calleeId !== calleeId) {
          return res.status(403).json({ error: 'Not authorized to notify for this call session.' });
        }
        if (chatId && callData.chatId && callData.chatId !== chatId) {
          return res.status(403).json({ error: 'Call session does not match conversation.' });
        }

        const [blockedByCallee, blockedByCaller, calleeUserSnap, callerPubSnap] =
          await Promise.all([
            firestoreDb.collection('users').doc(calleeId).collection('blocked_users').doc(callerUid).get(),
            firestoreDb.collection('users').doc(callerUid).collection('blocked_users').doc(calleeId).get(),
            firestoreDb.collection('users').doc(calleeId).get(),
            firestoreDb.collection('public_profiles').doc(callerUid).get()
          ]);
        if (blockedByCallee.exists || blockedByCaller.exists) {
          return res.json({ ok: true, sentCount: 0, skippedBlocked: true });
        }
        const calleeData = calleeUserSnap.exists ? calleeUserSnap.data() || {} : {};
        if (calleeData.notificationsEnabled === false && eventType !== 'call_cancelled' && eventType !== 'call_ended') {
          return res.json({ ok: true, sentCount: 0, skippedDisabled: true });
        }
        if (callerPubSnap.exists) {
          const pub = callerPubSnap.data() || {};
          if (typeof pub.displayName === 'string' && pub.displayName.trim()) {
            callerName = pub.displayName.trim().slice(0, 60);
          }
          callerPhotoUrl = sanitizeHttpsUrl(pub.photoUrl);
        }
      }

      if (dispatchesCol) {
        const callDedupKey = `call:${callId}:${eventType}:${calleeId}`;
        try {
          await dispatchesCol.insertOne({
            dedupKey: callDedupKey,
            callId,
            eventType,
            recipientUid: calleeId,
            senderUid: callerUid,
            createdAt: new Date()
          });
        } catch (err) {
          if (err && err.code === 11000) {
            return res.json({ ok: true, sentCount: 0, failedCount: 0, tokensRemoved: 0, skippedDuplicates: 1 });
          }
          throw err;
        }
      }

      const tokenMap = new Map();
      const mongoDocs = await fcmTokensCol.find({ uid: calleeId }).toArray();
      for (const doc of mongoDocs) {
        const check = validateFcmToken(doc.token);
        if (check.valid) {
          tokenMap.set(check.token, {
            uid: calleeId,
            deviceId: doc.deviceId || '',
            token: check.token,
            inFirestore: false
          });
        }
      }
      if (firestoreDb) {
        const fsSnap = await firestoreDb.collection('users').doc(calleeId).collection('fcm_tokens').get();
        if (fsSnap && Array.isArray(fsSnap.docs)) {
          for (const doc of fsSnap.docs) {
            const d = doc.data() || {};
            const check = validateFcmToken(d.token);
            if (check.valid) {
              const existing = tokenMap.get(check.token);
              if (existing) {
                existing.inFirestore = true;
                if (!existing.deviceId) existing.deviceId = doc.id;
              } else {
                tokenMap.set(check.token, {
                  uid: calleeId,
                  deviceId: doc.id,
                  token: check.token,
                  inFirestore: true
                });
              }
            }
          }
        }
      }

      const targets = Array.from(tokenMap.values());
      if (targets.length === 0) {
        return res.json({ ok: true, sentCount: 0, failedCount: 0, tokensRemoved: 0 });
      }

      const dataPayload = {
        type: eventType,
        callId,
        chatId,
        callerId: callerUid,
        callerName,
        callerPhotoUrl,
        isVideo: isVideo ? 'true' : 'false',
        sentAtEpochMs: String(Date.now()),
        channelId: eventType === 'missed_call' ? 'pulsechat_missed_calls' : 'pulsechat_incoming_calls'
      };

      const ttlMs = eventType === 'incoming_call' ? 35 * 1000 : 24 * 60 * 60 * 1000;
      const batchResponse = await firebaseMessaging.sendEachForMulticast({
        tokens: targets.map((t) => t.token),
        data: dataPayload,
        android: {
          priority: 'high',
          ttl: ttlMs,
          collapseKey: `call_${callId}`
        }
      });

      let tokensRemoved = 0;
      if (Array.isArray(batchResponse.responses)) {
        for (let i = 0; i < batchResponse.responses.length; i += 1) {
          const resp = batchResponse.responses[i];
          if (resp && !resp.success) {
            const code = resp.error?.code || '';
            if (PERMANENT_INVALID_TOKEN_CODES.has(code)) {
              const bad = targets[i];
              if (bad) {
                await fcmTokensCol.deleteMany({ token: bad.token });
                if (bad.inFirestore && bad.deviceId) {
                  await deleteFirestoreToken(firestoreDb, bad.uid, bad.deviceId);
                }
                tokensRemoved += 1;
              }
            }
          }
        }
      }

      return res.json({
        ok: true,
        sentCount: batchResponse.successCount || 0,
        failedCount: batchResponse.failureCount || 0,
        tokensRemoved
      });
    } catch {
      return res.status(500).json({ error: 'Failed to dispatch call notification.' });
    }
  });

  return router;
}
