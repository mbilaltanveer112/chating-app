import crypto from 'node:crypto';

export const ENCRYPTION_MODE_SERVER_V1 = 'server_managed_v1';
export const ENCRYPTION_MODE_LEGACY_E2EE_V1 = 'legacy_e2ee_v1';
export const ENCRYPTION_MODE_UNRECOVERABLE_LEGACY = 'unrecoverable_legacy_e2ee';

const KEK_SALT = Buffer.from('PulseChat-Server-KEK-v1', 'utf8');
const LEGACY_HKDF_INFO_PREFIX = 'PulseChat-X3DH-v1|';
const GCM_IV_BYTES = 12;
const GCM_TAG_BYTES = 16;
const DEK_BYTES = 32;

/**
 * Parses a 32-byte master key encoded as either 64 hex characters or Base64.
 */
export function parseMasterKey(raw, label = 'MESSAGE_ENCRYPTION_MASTER_KEY') {
  if (typeof raw !== 'string') {
    throw new Error(`${label} is required and must be a 32-byte hex or base64 secret.`);
  }
  const trimmed = raw.trim();
  if (!trimmed) {
    throw new Error(`${label} is empty. Configure it in server environment variables.`);
  }

  let bytes;
  if (/^[0-9a-fA-F]{64}$/.test(trimmed)) {
    bytes = Buffer.from(trimmed, 'hex');
  } else {
    bytes = Buffer.from(trimmed, 'base64');
  }

  if (bytes.length !== 32) {
    throw new Error(`${label} must decode to exactly 32 bytes (got ${bytes.length}).`);
  }
  return bytes;
}

/**
 * Loads the active master key and optional previous rotation keys strictly from process.env.
 * Never returns or logs key bytes outside server memory.
 */
export function getActiveKeyConfig(env = process.env) {
  const activeKeyId = String(env.MESSAGE_ENCRYPTION_KEY_ID || 'k1').trim() || 'k1';
  if (!/^[a-zA-Z0-9._-]{1,32}$/.test(activeKeyId)) {
    throw new Error('MESSAGE_ENCRYPTION_KEY_ID must match ^[a-zA-Z0-9._-]{1,32}$.');
  }

  const keys = new Map();
  if (env.MESSAGE_ENCRYPTION_MASTER_KEY) {
    keys.set(activeKeyId, parseMasterKey(env.MESSAGE_ENCRYPTION_MASTER_KEY, 'MESSAGE_ENCRYPTION_MASTER_KEY'));
  }

  const previousRaw = String(env.MESSAGE_ENCRYPTION_PREVIOUS_KEYS_JSON || '').trim();
  if (previousRaw) {
    let parsed;
    try {
      parsed = JSON.parse(previousRaw);
    } catch {
      throw new Error('MESSAGE_ENCRYPTION_PREVIOUS_KEYS_JSON must be valid JSON.');
    }
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      throw new Error('MESSAGE_ENCRYPTION_PREVIOUS_KEYS_JSON must be a JSON object mapping keyId -> secret.');
    }
    for (const [kId, rawSecret] of Object.entries(parsed)) {
      if (!/^[a-zA-Z0-9._-]{1,32}$/.test(kId)) {
        throw new Error(`Invalid previous key ID: ${kId}`);
      }
      if (!keys.has(kId)) {
        keys.set(kId, parseMasterKey(String(rawSecret || ''), `previous key '${kId}'`));
      }
    }
  }

  if (!keys.has(activeKeyId)) {
    throw new Error(
      'MESSAGE_ENCRYPTION_MASTER_KEY is not configured. Set a 32-byte secret in Render environment variables.'
    );
  }

  return { activeKeyId, keys };
}

export function isMessageCryptoConfigured(env = process.env) {
  try {
    getActiveKeyConfig(env);
    return true;
  } catch {
    return false;
  }
}

function deriveKek(masterKeyBytes, keyId) {
  const info = Buffer.from(`PulseChat-Server-KEK|${keyId}`, 'utf8');
  return Buffer.from(crypto.hkdfSync('sha256', masterKeyBytes, KEK_SALT, info, 32));
}

function encryptAes256GcmEnvelope(keyBytes, plaintextBytes, aadString) {
  const iv = crypto.randomBytes(GCM_IV_BYTES);
  const cipher = crypto.createCipheriv('aes-256-gcm', keyBytes, iv, {
    authTagLength: GCM_TAG_BYTES
  });
  cipher.setAAD(Buffer.from(aadString, 'utf8'));
  const ciphertext = Buffer.concat([cipher.update(plaintextBytes), cipher.final()]);
  const tag = cipher.getAuthTag();
  return `${iv.toString('base64')}.${tag.toString('base64')}.${ciphertext.toString('base64')}`;
}

function decryptAes256GcmEnvelope(keyBytes, encoded, aadString) {
  if (typeof encoded !== 'string') {
    throw new Error('Malformed server-managed ciphertext envelope.');
  }
  const parts = encoded.split('.');
  if (parts.length !== 3) {
    throw new Error('Malformed server-managed ciphertext envelope format.');
  }
  const [ivB64, tagB64, ctB64] = parts;
  const iv = Buffer.from(ivB64, 'base64');
  const tag = Buffer.from(tagB64, 'base64');
  const ciphertext = Buffer.from(ctB64, 'base64');
  if (iv.length !== GCM_IV_BYTES || tag.length !== GCM_TAG_BYTES) {
    throw new Error('Invalid AES-256-GCM IV or authentication tag length.');
  }

  const decipher = crypto.createDecipheriv('aes-256-gcm', keyBytes, iv, {
    authTagLength: GCM_TAG_BYTES
  });
  decipher.setAAD(Buffer.from(aadString, 'utf8'));
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
}

/**
 * Encrypts message content into a server-managed envelope using a fresh per-message
 * random 256-bit DEK wrapped by a server-held KEK derived from MESSAGE_ENCRYPTION_MASTER_KEY.
 *
 * NOTE: This is server-managed encryption at rest (TLS in transit), NOT true end-to-end encryption.
 */
export function encryptMessageEnvelope({
  chatId,
  messageId,
  senderId,
  text = '',
  replyToPreview = '',
  mediaData = '',
  keyConfig = getActiveKeyConfig()
}) {
  if (!chatId || !messageId || !senderId) {
    throw new Error('chatId, messageId, and senderId are required to encrypt a message.');
  }

  const keyId = keyConfig.activeKeyId;
  const masterKey = keyConfig.keys.get(keyId);
  if (!masterKey) {
    throw new Error(`Active encryption key '${keyId}' is unavailable.`);
  }

  const dek = crypto.randomBytes(DEK_BYTES);
  const kek = deriveKek(masterKey, keyId);
  try {
    const payloadObj = {
      v: 1,
      text: String(text || '')
    };
    const cleanReply = String(replyToPreview || '').trim();
    if (cleanReply) {
      payloadObj.replyPreview = cleanReply.slice(0, 200);
    }

    const payloadAad = `${chatId}|${messageId}|${senderId}`;
    const serverEncryptedPayload = encryptAes256GcmEnvelope(
      dek,
      Buffer.from(JSON.stringify(payloadObj), 'utf8'),
      payloadAad
    );

    let serverEncryptedMedia = '';
    if (typeof mediaData === 'string' && mediaData.length > 0) {
      const mediaAad = `${chatId}|${messageId}|${senderId}|media`;
      serverEncryptedMedia = encryptAes256GcmEnvelope(
        dek,
        Buffer.from(mediaData, 'utf8'),
        mediaAad
      );
    }

    const wrapAad = `${chatId}|${messageId}`;
    const serverWrappedDek = encryptAes256GcmEnvelope(kek, dek, wrapAad);

    return {
      encryptionMode: ENCRYPTION_MODE_SERVER_V1,
      serverKeyId: keyId,
      serverEncryptedPayload,
      serverEncryptedMedia,
      serverWrappedDek
    };
  } finally {
    dek.fill(0);
    kek.fill(0);
  }
}

/**
 * Decrypts a server_managed_v1 envelope on the trusted backend.
 * Throws on tampering, wrong AAD, or missing keyId.
 */
export function decryptMessageEnvelope({
  chatId,
  messageId,
  senderId,
  serverKeyId,
  serverEncryptedPayload,
  serverEncryptedMedia = '',
  serverWrappedDek,
  includeMedia = false,
  keyConfig = getActiveKeyConfig()
}) {
  if (!chatId || !messageId || !senderId) {
    throw new Error('chatId, messageId, and senderId are required to decrypt a message.');
  }
  const keyId = String(serverKeyId || '').trim();
  const masterKey = keyConfig.keys.get(keyId);
  if (!masterKey) {
    throw new Error(`Encryption key '${keyId || 'unknown'}' is not configured on the server.`);
  }

  const kek = deriveKek(masterKey, keyId);
  let dek;
  try {
    const wrapAad = `${chatId}|${messageId}`;
    dek = decryptAes256GcmEnvelope(kek, serverWrappedDek, wrapAad);
    if (dek.length !== DEK_BYTES) {
      throw new Error('Unwrapped DEK has invalid length.');
    }

    let text = '';
    let replyToPreview = '';
    let version = 1;
    if (serverEncryptedPayload) {
      const payloadAad = `${chatId}|${messageId}|${senderId}`;
      const jsonStr = decryptAes256GcmEnvelope(dek, serverEncryptedPayload, payloadAad).toString('utf8');
      const parsed = JSON.parse(jsonStr);
      text = typeof parsed.text === 'string' ? parsed.text : '';
      replyToPreview = typeof parsed.replyPreview === 'string' ? parsed.replyPreview : '';
      version = typeof parsed.v === 'number' ? parsed.v : 1;
    }

    let mediaData = '';
    if (includeMedia && serverEncryptedMedia) {
      const mediaAad = `${chatId}|${messageId}|${senderId}|media`;
      mediaData = decryptAes256GcmEnvelope(dek, serverEncryptedMedia, mediaAad).toString('utf8');
    }

    return {
      text,
      replyToPreview,
      mediaData,
      hasEncryptedMedia: Boolean(serverEncryptedMedia),
      version
    };
  } finally {
    if (dek) dek.fill(0);
    kek.fill(0);
  }
}

/**
 * Computes the exact same fingerprint as E2eeCryptoManager.computePublicFingerprint.
 */
export function computeLegacyPublicFingerprint(identityPublicKeyB64) {
  const hash = crypto
    .createHash('sha256')
    .update(Buffer.from(String(identityPublicKeyB64 || ''), 'utf8'))
    .digest();
  const hex = hash.subarray(0, 8).toString('hex').toUpperCase();
  return hex.match(/.{1,4}/g)?.join('-') || hex;
}

/**
 * Decodes an entry from `users/{uid}/security/e2ee_key_backup.materials` (`v1:<base64 JSON>`).
 */
export function decodeLegacyKeyBackupMaterial(encoded) {
  if (typeof encoded !== 'string' || !encoded.startsWith('v1:')) return null;
  try {
    const jsonStr = Buffer.from(encoded.slice(3), 'base64').toString('utf8');
    const obj = JSON.parse(jsonStr);
    if (!obj || typeof obj !== 'object') return null;
    if (!obj.userId || !obj.ikPub || !obj.ikPriv || !obj.spkPub || !obj.spkPriv) {
      return null;
    }
    return {
      userId: String(obj.userId),
      keyVersion: Number(obj.keyVersion || 1),
      identityPublicKey: String(obj.ikPub),
      identityPrivateKey: String(obj.ikPriv),
      signedPreKeyPublic: String(obj.spkPub),
      signedPreKeyPrivate: String(obj.spkPriv),
      signedPreKeySignature: String(obj.spkSig || ''),
      oneTimePreKeyPublic: String(obj.opkPub || ''),
      oneTimePreKeyPrivate: String(obj.opkPriv || ''),
      keyFingerprint: String(obj.fp || '')
    };
  } catch {
    return null;
  }
}

function importLegacyEcPublicKey(spkiB64) {
  return crypto.createPublicKey({
    key: Buffer.from(spkiB64, 'base64'),
    format: 'der',
    type: 'spki'
  });
}

function importLegacyEcPrivateKey(pkcs8B64) {
  return crypto.createPrivateKey({
    key: Buffer.from(pkcs8B64, 'base64'),
    format: 'der',
    type: 'pkcs8'
  });
}

function ecdhComputeSecret(privateKeyObj, publicKeyObj) {
  return crypto.diffieHellman({
    privateKey: privateKeyObj,
    publicKey: publicKeyObj
  });
}

function decryptLegacyAndroidGcmEnvelope(keyBytes, encoded, aadString) {
  const dot = String(encoded || '').indexOf('.');
  if (dot <= 0) throw new Error('Malformed legacy E2EE envelope.');
  const iv = Buffer.from(encoded.slice(0, dot), 'base64');
  const ctAndTag = Buffer.from(encoded.slice(dot + 1), 'base64');
  if (ctAndTag.length < GCM_TAG_BYTES) throw new Error('Legacy ciphertext too short.');
  const ciphertext = ctAndTag.subarray(0, ctAndTag.length - GCM_TAG_BYTES);
  const tag = ctAndTag.subarray(ctAndTag.length - GCM_TAG_BYTES);

  const decipher = crypto.createDecipheriv('aes-256-gcm', keyBytes, iv, {
    authTagLength: GCM_TAG_BYTES
  });
  decipher.setAAD(Buffer.from(aadString, 'utf8'));
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
}

function parseUsedOpk(val) {
  if (typeof val === 'boolean') return val;
  if (typeof val === 'string') {
    const lower = val.toLowerCase();
    if (lower === 'true') return true;
    if (lower === 'false') return false;
  }
  return true;
}

/**
 * Attempts legitimate decryption of a legacy X3DH (ECDH P-256 + HKDF-SHA256 + AES-256-GCM)
 * message using legitimately stored `e2ee_key_backup` materials.
 *
 * Returns `{ recovered: true, text, replyToPreview, mediaData, recoveredViaUid }` on success,
 * or `{ recovered: false, reason }` when keys are unavailable or corrupted (never fabricates text).
 */
export function decryptLegacyE2eeMessage({
  chatId,
  messageId,
  senderId,
  encryptedPayload = '',
  encryptedMediaData = '',
  wrappedKeys = {},
  keyMaterialsByUid = new Map()
}) {
  if (!wrappedKeys || typeof wrappedKeys !== 'object') {
    return { recovered: false, reason: 'missing_wrapped_keys' };
  }

  for (const [recipientUid, entry] of Object.entries(wrappedKeys)) {
    if (!entry || typeof entry !== 'object') continue;
    const materials = keyMaterialsByUid.get(recipientUid) || [];
    if (!materials.length) continue;

    const epkB64 = String(entry.epk || '');
    const ivB64 = String(entry.iv || '');
    const cekWrappedB64 = String(entry.cek || '');
    if (!epkB64 || !ivB64 || !cekWrappedB64) continue;

    const expectedSkf = String(entry.skf || '');
    const expectedRkf = String(entry.rkf || '');
    const embeddedSik = String(entry.sik || '');
    const usedOpk = parseUsedOpk(entry.usedOpk);

    // Find matching recipient key material (exact fingerprint first, then fallback)
    const candidateMaterials = expectedRkf
      ? [
          ...materials.filter((m) => m.keyFingerprint === expectedRkf),
          ...materials.filter((m) => m.keyFingerprint !== expectedRkf)
        ]
      : materials;

    // Resolve sender identity public key (matching E2eeCryptoManager.decryptForCurrentUser)
    const senderMaterials = keyMaterialsByUid.get(senderId) || [];
    const senderMat =
      senderMaterials.find((m) => !expectedSkf || m.keyFingerprint === expectedSkf) ||
      senderMaterials[0] ||
      null;

    const senderIkCandidates = [];
    if (senderMat?.identityPublicKey) senderIkCandidates.push(senderMat.identityPublicKey);
    if (
      embeddedSik &&
      (!expectedSkf || computeLegacyPublicFingerprint(embeddedSik) === expectedSkf) &&
      !senderIkCandidates.includes(embeddedSik)
    ) {
      senderIkCandidates.push(embeddedSik);
    }

    for (const recipMat of candidateMaterials) {
      for (const senderIkPubB64 of senderIkCandidates) {
        let sharedSecret;
        let kek;
        let cek;
        try {
          const senderIkPub = importLegacyEcPublicKey(senderIkPubB64);
          const senderEpkPub = importLegacyEcPublicKey(epkB64);
          const recipIkPriv = importLegacyEcPrivateKey(recipMat.identityPrivateKey);
          const recipSpkPriv = importLegacyEcPrivateKey(recipMat.signedPreKeyPrivate);

          const dh1 = ecdhComputeSecret(recipSpkPriv, senderIkPub);
          const dh2 = ecdhComputeSecret(recipIkPriv, senderEpkPub);
          const dh3 = ecdhComputeSecret(recipSpkPriv, senderEpkPub);
          const dhParts = [dh1, dh2, dh3];

          if (usedOpk && recipMat.oneTimePreKeyPrivate) {
            const recipOpkPriv = importLegacyEcPrivateKey(recipMat.oneTimePreKeyPrivate);
            dhParts.push(ecdhComputeSecret(recipOpkPriv, senderEpkPub));
          }

          sharedSecret = Buffer.concat(dhParts);
          const salt = Buffer.from(chatId, 'utf8');
          const info = Buffer.from(`${LEGACY_HKDF_INFO_PREFIX}${chatId}|${recipientUid}`, 'utf8');
          kek = Buffer.from(crypto.hkdfSync('sha256', sharedSecret, salt, info, 32));

          const wrappedBuf = Buffer.from(cekWrappedB64, 'base64');
          if (wrappedBuf.length < GCM_TAG_BYTES) continue;
          const wrapCt = wrappedBuf.subarray(0, wrappedBuf.length - GCM_TAG_BYTES);
          const wrapTag = wrappedBuf.subarray(wrappedBuf.length - GCM_TAG_BYTES);
          const wrapIv = Buffer.from(ivB64, 'base64');

          const unwrapDecipher = crypto.createDecipheriv('aes-256-gcm', kek, wrapIv, {
            authTagLength: GCM_TAG_BYTES
          });
          unwrapDecipher.setAAD(Buffer.from(`${chatId}|${messageId}|${recipientUid}`, 'utf8'));
          unwrapDecipher.setAuthTag(wrapTag);
          cek = Buffer.concat([unwrapDecipher.update(wrapCt), unwrapDecipher.final()]);

          let text = '';
          let replyToPreview = '';
          if (encryptedPayload) {
            const payloadJson = decryptLegacyAndroidGcmEnvelope(
              cek,
              encryptedPayload,
              `${chatId}|${messageId}|${senderId}`
            ).toString('utf8');
            const parsed = JSON.parse(payloadJson);
            text = typeof parsed.text === 'string' ? parsed.text : '';
            replyToPreview = typeof parsed.replyPreview === 'string' ? parsed.replyPreview : '';
          }

          let mediaData = '';
          if (encryptedMediaData) {
            mediaData = decryptLegacyAndroidGcmEnvelope(
              cek,
              encryptedMediaData,
              `${chatId}|${messageId}|${senderId}|media`
            ).toString('utf8');
          }

          return {
            recovered: true,
            text,
            replyToPreview,
            mediaData,
            recoveredViaUid: recipientUid
          };
        } catch {
          // Try next material/key candidate
        } finally {
          if (sharedSecret) sharedSecret.fill(0);
          if (kek) kek.fill(0);
          if (cek) cek.fill(0);
        }
      }
    }
  }

  return { recovered: false, reason: 'original_key_unavailable_or_corrupted' };
}

/**
 * Classifies a Firestore message document into its encryption mode for UI/API clarity.
 */
export function classifyMessageEncryptionMode(msgData = {}) {
  if (msgData.encryptionMode === ENCRYPTION_MODE_SERVER_V1 && msgData.serverWrappedDek) {
    return ENCRYPTION_MODE_SERVER_V1;
  }
  if (msgData.encryptionMode === ENCRYPTION_MODE_UNRECOVERABLE_LEGACY) {
    return ENCRYPTION_MODE_UNRECOVERABLE_LEGACY;
  }
  if (msgData.isEncrypted && (msgData.encryptedPayload || msgData.encryptedMediaData || msgData.wrappedKeys)) {
    return ENCRYPTION_MODE_LEGACY_E2EE_V1;
  }
  if (msgData.serverWrappedDek && msgData.serverEncryptedPayload) {
    return ENCRYPTION_MODE_SERVER_V1;
  }
  return 'plaintext';
}
