import fs from 'node:fs';
import path from 'node:path';
import test, { before, after, beforeEach } from 'node:test';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  arrayUnion,
  collection,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  deleteDoc,
  where
} from 'firebase/firestore';

const PROJECT_ID = 'demo-pulsechat-test';
const RULES_PATH = path.resolve(process.cwd(), '../firestore.rules');

let testEnv;

before(async () => {
  const rules = fs.readFileSync(RULES_PATH, 'utf8');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: '127.0.0.1',
      port: 8085
    }
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

async function seedAdminDoc(uid, data) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'admins', uid), data);
  });
}

async function seedFixture(pathParts, data) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, ...pathParts), data);
  });
}

test('1. No claims and no admin document: denied admin operations', async () => {
  await seedFixture(['admin_activity_logs', 'log1'], {
    adminUid: 'adm_real',
    adminName: 'Real',
    adminRole: 'super_admin',
    action: 'TEST',
    targetType: 'system',
    targetId: 'sys',
    createdAt: Timestamp.now()
  });
  await seedFixture(['reports', 'rep1'], {
    reporterId: 'u2',
    reporterName: 'Bob',
    reportedUserId: 'u3',
    category: 'spam',
    status: 'pending',
    createdAt: Timestamp.now()
  });

  const userDb = testEnv.authenticatedContext('normal_user', {}).firestore();
  await assertFails(getDoc(doc(userDb, 'admins', 'adm_real')));
  await assertFails(getDoc(doc(userDb, 'admin_activity_logs', 'log1')));
  await assertFails(getDoc(doc(userDb, 'reports', 'rep1')));
  await assertFails(
    setDoc(doc(userDb, 'admin_settings', 'app_config'), {
      appName: 'Hacked',
      maintenanceMode: true,
      registrationEnabled: false,
      updatedAt: Timestamp.now()
    })
  );
});

test('2. Claims without admin document: denied (blocks partial-activation escalation)', async () => {
  await seedAdminDoc('other_adm', {
    uid: 'other_adm',
    role: 'admin',
    active: true,
    status: 'active'
  });
  await seedFixture(['admin_activity_logs', 'log1'], {
    adminUid: 'other_adm',
    adminName: 'Other',
    adminRole: 'admin',
    action: 'TEST',
    targetType: 'system',
    targetId: 'sys',
    createdAt: Timestamp.now()
  });
  await seedFixture(['chats', 'grp_1'], {
    type: 'group',
    title: 'Group One',
    memberUids: ['u1', 'u2'],
    createdBy: 'u1',
    createdAt: Timestamp.now()
  });

  const claimOnlyDb = testEnv
    .authenticatedContext('partial_uid', { admin: true, adminRole: 'super_admin' })
    .firestore();

  await assertFails(getDoc(doc(claimOnlyDb, 'admins', 'other_adm')));
  await assertFails(getDoc(doc(claimOnlyDb, 'admin_activity_logs', 'log1')));
  await assertFails(getDoc(doc(claimOnlyDb, 'chats', 'grp_1')));
  await assertFails(deleteDoc(doc(claimOnlyDb, 'chats', 'grp_1')));
});

test('3. Admin document without claims: denied', async () => {
  await seedAdminDoc('doc_only_uid', {
    uid: 'doc_only_uid',
    role: 'super_admin',
    active: true,
    status: 'active'
  });
  await seedAdminDoc('other_adm', {
    uid: 'other_adm',
    role: 'moderator',
    active: true,
    status: 'active'
  });
  await seedFixture(['admin_activity_logs', 'log1'], {
    adminUid: 'other_adm',
    adminName: 'Other',
    adminRole: 'moderator',
    action: 'TEST',
    targetType: 'system',
    targetId: 'sys',
    createdAt: Timestamp.now()
  });

  const noClaimsDb = testEnv.authenticatedContext('doc_only_uid', {}).firestore();
  // Owner can get own admins/{uid} doc, but must be denied privileged operations & other admin docs
  await assertFails(getDoc(doc(noClaimsDb, 'admins', 'other_adm')));
  await assertFails(getDoc(doc(noClaimsDb, 'admin_activity_logs', 'log1')));
  await assertFails(
    setDoc(doc(noClaimsDb, 'admins', 'new_adm'), {
      uid: 'new_adm',
      role: 'moderator',
      active: true
    })
  );
});

test('4. Role mismatch between claims and admins/{uid}: denied', async () => {
  await seedAdminDoc('mismatch_uid', {
    uid: 'mismatch_uid',
    role: 'moderator',
    active: true,
    status: 'active'
  });
  await seedAdminDoc('other_adm', {
    uid: 'other_adm',
    role: 'admin',
    active: true,
    status: 'active'
  });

  const mismatchDb = testEnv
    .authenticatedContext('mismatch_uid', { admin: true, adminRole: 'super_admin' })
    .firestore();

  await assertFails(getDoc(doc(mismatchDb, 'admins', 'other_adm')));
  await assertFails(
    setDoc(doc(mismatchDb, 'admins', 'new_adm'), {
      uid: 'new_adm',
      role: 'moderator',
      active: true
    })
  );
});

test('5. Suspended admin (active: false or status: suspended): denied', async () => {
  await seedAdminDoc('susp_1', {
    uid: 'susp_1',
    role: 'super_admin',
    active: false,
    status: 'active'
  });
  await seedAdminDoc('susp_2', {
    uid: 'susp_2',
    role: 'super_admin',
    active: true,
    status: 'suspended'
  });
  await seedFixture(['admin_activity_logs', 'log1'], {
    adminUid: 'real_adm',
    adminName: 'Real',
    adminRole: 'super_admin',
    action: 'TEST',
    targetType: 'system',
    targetId: 'sys',
    createdAt: Timestamp.now()
  });

  const susp1Db = testEnv
    .authenticatedContext('susp_1', { admin: true, adminRole: 'super_admin' })
    .firestore();
  const susp2Db = testEnv
    .authenticatedContext('susp_2', { admin: true, adminRole: 'super_admin' })
    .firestore();

  await assertFails(getDoc(doc(susp1Db, 'admin_activity_logs', 'log1')));
  await assertFails(getDoc(doc(susp2Db, 'admin_activity_logs', 'log1')));
  await assertFails(
    setDoc(doc(susp1Db, 'admins', 'new_adm'), {
      uid: 'new_adm',
      role: 'moderator',
      active: true
    })
  );
});

test('6. Active verified admin: allowed only for permitted admin operations', async () => {
  await seedAdminDoc('mod_active', {
    uid: 'mod_active',
    role: 'moderator',
    active: true,
    status: 'active'
  });
  await seedAdminDoc('super_active', {
    uid: 'super_active',
    role: 'super_admin',
    active: true,
    status: 'active'
  });
  await seedFixture(['reports', 'rep1'], {
    reporterId: 'u1',
    reporterName: 'Alice',
    reportedUserId: 'u2',
    category: 'spam',
    status: 'pending',
    createdAt: Timestamp.now()
  });
  await seedFixture(['chats', 'grp_spam'], {
    type: 'group',
    title: 'Spam Group',
    memberUids: ['u1', 'u2'],
    createdBy: 'u1',
    createdAt: Timestamp.now()
  });
  await seedFixture(['chats', 'dm_private', 'messages', 'm1'], {
    chatId: 'dm_private',
    senderId: 'u1',
    senderName: 'Alice',
    memberUids: ['u1', 'u2'],
    type: 'text',
    text: '',
    isEncrypted: true,
    encryptedPayload: 'CIPHERTEXT',
    createdAt: Timestamp.now()
  });
  await seedFixture(['security_events', 'sec1'], {
    eventType: 'TEST',
    severity: 'warning',
    description: 'Security event',
    createdAt: Timestamp.now()
  });

  const modDb = testEnv
    .authenticatedContext('mod_active', { admin: true, adminRole: 'moderator' })
    .firestore();
  const superDb = testEnv
    .authenticatedContext('super_active', { admin: true, adminRole: 'super_admin' })
    .firestore();

  // Permitted for moderator: read reports, suspend user_moderation, delete abusive group
  await assertSucceeds(getDoc(doc(modDb, 'reports', 'rep1')));
  await assertSucceeds(
    setDoc(doc(modDb, 'user_moderation', 'u2'), {
      userId: 'u2',
      status: 'suspended',
      updatedByUid: 'mod_active',
      createdAt: Timestamp.now()
    })
  );
  await assertSucceeds(deleteDoc(doc(modDb, 'chats', 'grp_spam')));

  // Forbidden for moderator: create admins, edit app_config, read security_events, read member E2EE messages
  await assertFails(
    setDoc(doc(modDb, 'admins', 'adm_target'), { uid: 'adm_target', role: 'support_agent', active: true })
  );
  await assertFails(
    setDoc(doc(modDb, 'admin_settings', 'app_config'), {
      appName: 'PulseChat',
      maintenanceMode: false,
      registrationEnabled: true,
      updatedAt: Timestamp.now()
    })
  );
  await assertFails(getDoc(doc(modDb, 'security_events', 'sec1')));
  await assertFails(getDoc(doc(modDb, 'chats', 'dm_private', 'messages', 'm1')));

  // Permitted for super_admin: manage admins doc & security_events; still denied raw message subcollection directly
  await assertSucceeds(
    setDoc(doc(superDb, 'admins', 'new_mod'), {
      uid: 'new_mod',
      role: 'moderator',
      active: true,
      createdAt: Timestamp.now()
    })
  );
  await assertSucceeds(getDoc(doc(superDb, 'security_events', 'sec1')));
  await assertFails(getDoc(doc(superDb, 'chats', 'dm_private', 'messages', 'm1')));
});

test('7. Normal user chat, message, E2EE key backup, calls, and presence remain functional', async () => {
  const u1Db = testEnv.authenticatedContext('u1', {}).firestore();
  const u2Db = testEnv.authenticatedContext('u2', {}).firestore();
  const u3Db = testEnv.authenticatedContext('u3', {}).firestore();
  const now = Timestamp.now();

  // Presence & discovery profile
  await assertSucceeds(
    setDoc(doc(u1Db, 'public_profiles', 'u1'), {
      userId: 'u1',
      displayName: 'Alice',
      handle: 'alice',
      isOnline: true,
      discoverable: true,
      createdAt: now
    })
  );
  await assertSucceeds(
    updateDoc(doc(u1Db, 'public_profiles', 'u1'), {
      isOnline: false,
      lastSeen: now
    })
  );
  await assertSucceeds(getDoc(doc(u2Db, 'public_profiles', 'u1')));
  await assertFails(updateDoc(doc(u3Db, 'public_profiles', 'u1'), { isOnline: false }));

  // E2EE key_bundles & private e2ee_key_backup
  const fakeKey = 'A'.repeat(44);
  await assertSucceeds(
    setDoc(doc(u1Db, 'key_bundles', 'u1'), {
      userId: 'u1',
      identityPublicKey: fakeKey,
      signedPreKeyPublic: fakeKey,
      signedPreKeySignature: fakeKey,
      oneTimePreKeyPublic: fakeKey,
      keyFingerprint: 'fp_12345678',
      protocolVersion: 1,
      keyVersion: 1,
      createdAt: now
    })
  );
  await assertSucceeds(getDoc(doc(u2Db, 'key_bundles', 'u1')));
  await assertFails(deleteDoc(doc(u3Db, 'key_bundles', 'u1')));

  await assertSucceeds(
    setDoc(doc(u1Db, 'users', 'u1', 'security', 'e2ee_key_backup'), {
      docType: 'e2ee_key_backup',
      activeFingerprint: 'fp_12345678',
      materials: ['wrapped_key_material_v1'],
      createdAt: now
    })
  );
  await assertFails(getDoc(doc(u2Db, 'users', 'u1', 'security', 'e2ee_key_backup')));

  // Chat & E2EE messages
  await assertSucceeds(
    setDoc(doc(u1Db, 'chats', 'dm_12'), {
      type: 'direct',
      title: 'Direct Chat',
      memberUids: ['u1', 'u2'],
      createdBy: 'u1',
      createdAt: now
    })
  );
  await assertSucceeds(
    setDoc(doc(u1Db, 'chats', 'dm_12', 'messages', 'msg_1'), {
      chatId: 'dm_12',
      senderId: 'u1',
      senderName: 'Alice',
      memberUids: ['u1', 'u2'],
      type: 'text',
      text: '',
      isEncrypted: true,
      encryptedPayload: 'CIPHERTEXT_BASE64',
      createdAt: now
    })
  );
  await assertSucceeds(getDoc(doc(u2Db, 'chats', 'dm_12', 'messages', 'msg_1')));
  await assertFails(getDoc(doc(u3Db, 'chats', 'dm_12', 'messages', 'msg_1')));

  // WebRTC call signaling & ICE candidates
  await assertSucceeds(
    setDoc(doc(u1Db, 'calls', 'call_12'), {
      chatId: 'dm_12',
      callerId: 'u1',
      callerName: 'Alice',
      calleeId: 'u2',
      calleeName: 'Bob',
      participantUids: ['u1', 'u2'],
      callType: 'voice',
      status: 'calling',
      createdAt: now
    })
  );
  await assertSucceeds(
    setDoc(doc(u1Db, 'calls', 'call_12', 'candidates', 'cand_1'), {
      senderId: 'u1',
      participantUids: ['u1', 'u2'],
      sdpMid: '0',
      sdpMLineIndex: 0,
      sdp: 'candidate:1 1 UDP 2122252543 192.0.2.1 3478 typ host',
      createdAt: now
    })
  );
  await assertSucceeds(getDoc(doc(u2Db, 'calls', 'call_12', 'candidates', 'cand_1')));
  await assertFails(getDoc(doc(u3Db, 'calls', 'call_12', 'candidates', 'cand_1')));
});

test('8. Delete for Me (DM): arrayUnion + serverTimestamp, real-time isolation, restart/relogin persistence, and rule enforcement', async () => {
  const now = Timestamp.now();
  const chatId = 'dm_del_me_real';
  const msgId = 'msg_shared_dm';

  await seedFixture(['chats', chatId], {
    type: 'direct',
    title: 'Alice & Bob',
    memberUids: ['u1', 'u2'],
    createdBy: 'u1',
    createdAt: now
  });
  // Existing message WITHOUT deletedForUids field (matches legacy docs in production)
  await seedFixture(['chats', chatId, 'messages', msgId], {
    chatId,
    senderId: 'u1',
    senderName: 'Alice',
    memberUids: ['u1', 'u2'],
    type: 'text',
    text: 'Keep original for Bob',
    deleted: false,
    createdAt: now
  });

  const u1Db = testEnv.authenticatedContext('u1', {}).firestore();
  const u2Db = testEnv.authenticatedContext('u2', {}).firestore();
  const u3Db = testEnv.authenticatedContext('u3', {}).firestore();

  const u1MsgRef = doc(u1Db, 'chats', chatId, 'messages', msgId);
  const u2MsgRef = doc(u2Db, 'chats', chatId, 'messages', msgId);

  // Set up real-time snapshot listener for Account B
  const bUpdates = [];
  const unsubB = onSnapshot(u2MsgRef, (snap) => {
    if (snap.exists()) bUpdates.push(snap.data());
  });

  // Account A selects Delete for Me using exact Android repository update shape
  await assertSucceeds(
    updateDoc(u1MsgRef, {
      deletedForUids: arrayUnion('u1'),
      updatedAt: serverTimestamp()
    })
  );

  // Verify Firestore stored deletedForUids: ['u1'] while preserving original text and deleted: false
  const u1Snap = await assertSucceeds(getDoc(u1MsgRef));
  const u1Data = u1Snap.data();
  if (u1Data.text !== 'Keep original for Bob' || u1Data.deleted !== false) {
    throw new Error(`Expected original message preserved, got ${JSON.stringify(u1Data)}`);
  }
  if (!Array.isArray(u1Data.deletedForUids) || !u1Data.deletedForUids.includes('u1') || u1Data.deletedForUids.length !== 1) {
    throw new Error(`Expected deletedForUids ['u1'], got ${JSON.stringify(u1Data.deletedForUids)}`);
  }

  // Account B still sees original message and is NOT in deletedForUids
  const u2Snap = await assertSucceeds(getDoc(u2MsgRef));
  const u2Data = u2Snap.data();
  if (u2Data.text !== 'Keep original for Bob' || u2Data.deletedForUids.includes('u2')) {
    throw new Error('Account B must keep seeing the original message');
  }
  unsubB();

  // Simulate app restart & re-login for Account A with a fresh authenticated context and fresh query
  const u1ReloginDb = testEnv.authenticatedContext('u1', {}).firestore();
  const u1QuerySnap = await assertSucceeds(
    getDocs(query(collection(u1ReloginDb, 'chats', chatId, 'messages'), where('memberUids', 'array-contains', 'u1')))
  );
  const visibleForA = u1QuerySnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .filter((m) => !(m.deletedForUids || []).includes('u1'));
  if (visibleForA.length !== 0) {
    throw new Error(`Message must remain hidden after Account A restart/re-login, found ${visibleForA.length}`);
  }

  // Account B fresh query still returns the message
  const u2QuerySnap = await assertSucceeds(
    getDocs(query(collection(u2Db, 'chats', chatId, 'messages'), where('memberUids', 'array-contains', 'u2')))
  );
  const visibleForB = u2QuerySnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .filter((m) => !(m.deletedForUids || []).includes('u2'));
  if (visibleForB.length !== 1 || visibleForB[0].text !== 'Keep original for Bob') {
    throw new Error('Account B must still see the original message after Account A relogin');
  }

  // Security: Account A cannot remove itself, cannot add u2, and Account B cannot tamper with text alongside deletedForUids
  await assertFails(updateDoc(u1MsgRef, { deletedForUids: [], updatedAt: serverTimestamp() }));
  await assertFails(updateDoc(u1MsgRef, { deletedForUids: ['u1', 'u2'], updatedAt: serverTimestamp() }));
  await assertFails(updateDoc(u2MsgRef, { deletedForUids: arrayUnion('u2'), text: 'Tampered', updatedAt: serverTimestamp() }));

  // Security: Non-member u3 cannot update deletedForUids
  await assertFails(
    updateDoc(doc(u3Db, 'chats', chatId, 'messages', msgId), {
      deletedForUids: arrayUnion('u3'),
      updatedAt: serverTimestamp()
    })
  );

  // Account B can delete for itself without removing Account A
  await assertSucceeds(
    updateDoc(u2MsgRef, {
      deletedForUids: arrayUnion('u2'),
      updatedAt: serverTimestamp()
    })
  );
  const afterBoth = (await assertSucceeds(getDoc(u2MsgRef))).data();
  if (!afterBoth.deletedForUids.includes('u1') || !afterBoth.deletedForUids.includes('u2')) {
    throw new Error('Both u1 and u2 must remain recorded in deletedForUids');
  }
  await assertFails(updateDoc(u2MsgRef, { deletedForUids: ['u2'], updatedAt: serverTimestamp() }));
});

test('9. Delete for Everyone (DM + server_managed_v1): sender updates shared state & clears encrypted payloads; non-sender and re-delete denied', async () => {
  const now = Timestamp.now();
  const chatId = 'dm_del_all_real';
  const msgId = 'msg_srv_1';

  await seedFixture(['chats', chatId], {
    type: 'direct',
    title: 'Alice & Bob',
    memberUids: ['u1', 'u2'],
    createdBy: 'u1',
    createdAt: now
  });
  await seedFixture(['chats', chatId, 'messages', msgId], {
    chatId,
    senderId: 'u1',
    senderName: 'Alice',
    memberUids: ['u1', 'u2'],
    type: 'image',
    text: '',
    mediaUrl: 'https://example.com/photo.jpg',
    mediaStoragePath: 'chat_media/photo.jpg',
    mediaFileName: 'photo.jpg',
    mediaMimeType: 'image/jpeg',
    mediaSizeBytes: 2048,
    isEncrypted: true,
    encryptionMode: 'server_managed_v1',
    serverKeyId: 'k1',
    serverEncryptedPayload: 'v1.enc_payload',
    serverEncryptedMedia: 'v1.enc_media',
    serverWrappedDek: 'v1.dek',
    deleted: false,
    createdAt: now
  });

  const u1Db = testEnv.authenticatedContext('u1', {}).firestore();
  const u2Db = testEnv.authenticatedContext('u2', {}).firestore();
  const u1Ref = doc(u1Db, 'chats', chatId, 'messages', msgId);
  const u2Ref = doc(u2Db, 'chats', chatId, 'messages', msgId);

  const wipePayload = {
    text: 'This message was deleted',
    deleted: true,
    mediaData: '',
    mediaUrl: '',
    mediaStoragePath: '',
    mediaFileName: '',
    mediaMimeType: '',
    mediaSizeBytes: 0,
    encryptedPayload: '',
    encryptedMediaData: '',
    wrappedKeys: {},
    serverEncryptedPayload: '',
    serverEncryptedMedia: '',
    serverWrappedDek: '',
    updatedAt: serverTimestamp()
  };

  // Unauthorized user u2 cannot Delete for Everyone on u1's message
  await assertFails(updateDoc(u2Ref, wipePayload));

  // Sender u1 cannot spoof custom text while setting deleted: true
  await assertFails(updateDoc(u1Ref, { ...wipePayload, text: 'Fake placeholder' }));

  // Sender u1 deletes for everyone
  await assertSucceeds(updateDoc(u1Ref, wipePayload));

  // Both accounts see "This message was deleted" with all encrypted/media fields cleared
  const u2Data = (await assertSucceeds(getDoc(u2Ref))).data();
  if (
    u2Data.deleted !== true ||
    u2Data.text !== 'This message was deleted' ||
    u2Data.serverEncryptedPayload !== '' ||
    u2Data.serverEncryptedMedia !== '' ||
    u2Data.serverWrappedDek !== '' ||
    u2Data.mediaUrl !== '' ||
    u2Data.mediaFileName !== '' ||
    u2Data.mediaSizeBytes !== 0
  ) {
    throw new Error(`Expected wiped deleted message, got ${JSON.stringify(u2Data)}`);
  }

  // Re-deleting or editing an already-deleted message is denied
  await assertFails(updateDoc(u1Ref, wipePayload));
  await assertFails(updateDoc(u1Ref, { text: 'Restored', updatedAt: serverTimestamp() }));

  // User u2 can still Delete for Me on the deleted placeholder
  await assertSucceeds(
    updateDoc(u2Ref, {
      deletedForUids: arrayUnion('u2'),
      updatedAt: serverTimestamp()
    })
  );
});

test('10. Group chat message deletion: independent Delete for Me per member and sender-only Delete for Everyone', async () => {
  const now = Timestamp.now();
  const chatId = 'grp_del_real';
  const msgId = 'msg_grp_1';

  await seedFixture(['chats', chatId], {
    type: 'group',
    title: 'Team',
    memberUids: ['u1', 'u2', 'u3'],
    createdBy: 'u1',
    createdAt: now
  });
  await seedFixture(['chats', chatId, 'messages', msgId], {
    chatId,
    senderId: 'u1',
    senderName: 'Alice',
    memberUids: ['u1', 'u2', 'u3'],
    type: 'text',
    text: 'Standup at 10am',
    deleted: false,
    createdAt: now
  });

  const u1Ref = doc(testEnv.authenticatedContext('u1', {}).firestore(), 'chats', chatId, 'messages', msgId);
  const u2Ref = doc(testEnv.authenticatedContext('u2', {}).firestore(), 'chats', chatId, 'messages', msgId);
  const u3Ref = doc(testEnv.authenticatedContext('u3', {}).firestore(), 'chats', chatId, 'messages', msgId);

  // Member u2 deletes for Me -> u1 and u3 still see original
  await assertSucceeds(updateDoc(u2Ref, { deletedForUids: arrayUnion('u2'), updatedAt: serverTimestamp() }));
  const u1Check = (await assertSucceeds(getDoc(u1Ref))).data();
  const u3Check = (await assertSucceeds(getDoc(u3Ref))).data();
  if (u1Check.text !== 'Standup at 10am' || u1Check.deletedForUids.includes('u1')) {
    throw new Error('u1 must still see group message after u2 deletes for me');
  }
  if (u3Check.text !== 'Standup at 10am' || u3Check.deletedForUids.includes('u3')) {
    throw new Error('u3 must still see group message after u2 deletes for me');
  }

  // Non-sender member u2 cannot Delete for Everyone
  await assertFails(
    updateDoc(u2Ref, {
      text: 'This message was deleted',
      deleted: true,
      updatedAt: serverTimestamp()
    })
  );

  // Sender u1 deletes plain-text group message for everyone -> u3 sees placeholder
  await assertSucceeds(
    updateDoc(u1Ref, {
      text: 'This message was deleted',
      deleted: true,
      updatedAt: serverTimestamp()
    })
  );
  const u3After = (await assertSucceeds(getDoc(u3Ref))).data();
  if (u3After.deleted !== true || u3After.text !== 'This message was deleted') {
    throw new Error('Group members must see deleted placeholder after sender deletes for everyone');
  }
});

test('11. Hardened RBAC: admins doc validation, self-suspension blocked, moderation hierarchy, and whitelist isolation', async () => {
  const now = Timestamp.now();
  await seedAdminDoc('super_1', {
    uid: 'super_1',
    role: 'super_admin',
    active: true,
    status: 'active',
    createdAt: now
  });
  await seedAdminDoc('admin_1', {
    uid: 'admin_1',
    role: 'admin',
    active: true,
    status: 'active',
    createdAt: now
  });
  await seedAdminDoc('mod_1', {
    uid: 'mod_1',
    role: 'moderator',
    active: true,
    status: 'active',
    createdAt: now
  });

  const superDb = testEnv.authenticatedContext('super_1', { admin: true, adminRole: 'super_admin' }).firestore();
  const adminDb = testEnv.authenticatedContext('admin_1', { admin: true, adminRole: 'admin' }).firestore();
  const modDb = testEnv.authenticatedContext('mod_1', { admin: true, adminRole: 'moderator' }).firestore();

  // Super Admin cannot self-suspend via status: 'suspended' or inject arbitrary fields into /admins/{uid}
  await assertFails(updateDoc(doc(superDb, 'admins', 'super_1'), { status: 'suspended' }));
  await assertFails(
    setDoc(doc(superDb, 'admins', 'bad_extra'), {
      uid: 'bad_extra',
      role: 'moderator',
      active: true,
      extraSpoofField: 'nope',
      createdAt: now
    })
  );
  // Super Admin can update allowed fields cleanly
  await assertSucceeds(
    setDoc(doc(superDb, 'admins', 'good_admin'), {
      uid: 'good_admin',
      role: 'admin',
      active: true,
      status: 'active',
      email: 'ops@example.com',
      whitelistManaged: false,
      createdAt: now
    })
  );

  // Moderator/Admin cannot suspend a Super Admin via user_moderation
  await assertFails(
    setDoc(doc(modDb, 'user_moderation', 'super_1'), {
      userId: 'super_1',
      status: 'suspended',
      updatedByUid: 'mod_1',
      createdAt: now
    })
  );
  await assertFails(
    setDoc(doc(adminDb, 'user_moderation', 'super_1'), {
      userId: 'super_1',
      status: 'suspended',
      updatedByUid: 'admin_1',
      createdAt: now
    })
  );

  // admin_whitelist strictly Super Admin only
  await assertSucceeds(
    setDoc(doc(superDb, 'admin_whitelist', 'wl_1'), {
      email: 'newops@example.com',
      role: 'moderator',
      active: true,
      createdAt: now
    })
  );
  await assertFails(getDoc(doc(adminDb, 'admin_whitelist', 'wl_1')));
  await assertFails(getDoc(doc(modDb, 'admin_whitelist', 'wl_1')));
});

test('12. Hardened RBAC: support_agent triage boundaries and immutable audit log role integrity', async () => {
  const now = Timestamp.now();
  await seedAdminDoc('sup_1', {
    uid: 'sup_1',
    role: 'support_agent',
    active: true,
    status: 'active',
    createdAt: now
  });
  await seedFixture(['reports', 'rep_open'], {
    reporterId: 'u1',
    reporterName: 'Alice',
    reportedUserId: 'u2',
    category: 'spam',
    status: 'pending',
    createdAt: now
  });
  await seedFixture(['reports', 'rep_closed'], {
    reporterId: 'u1',
    reporterName: 'Alice',
    reportedUserId: 'u2',
    category: 'spam',
    status: 'resolved',
    createdAt: now
  });

  const supDb = testEnv.authenticatedContext('sup_1', { admin: true, adminRole: 'support_agent' }).firestore();

  // Support agent can triage pending -> under_review, cannot resolve or reopen already-resolved reports
  await assertSucceeds(updateDoc(doc(supDb, 'reports', 'rep_open'), { status: 'under_review', internalNotes: 'Investigating' }));
  await assertFails(updateDoc(doc(supDb, 'reports', 'rep_open'), { status: 'resolved' }));
  await assertFails(updateDoc(doc(supDb, 'reports', 'rep_closed'), { status: 'under_review' }));

  // Audit logs forbid role spoofing (adminRole must match resolvedAdminRole)
  await assertFails(
    setDoc(doc(supDb, 'admin_activity_logs', 'log_spoof'), {
      adminUid: 'sup_1',
      adminName: 'Support',
      adminRole: 'super_admin',
      action: 'SPOOF',
      targetType: 'reports',
      targetId: 'rep_open',
      createdAt: now
    })
  );
  await assertSucceeds(
    setDoc(doc(supDb, 'admin_activity_logs', 'log_valid'), {
      adminUid: 'sup_1',
      adminName: 'Support',
      adminRole: 'support_agent',
      action: 'REPORT_UNDER_REVIEW',
      targetType: 'reports',
      targetId: 'rep_open',
      createdAt: now
    })
  );
  await assertFails(
    setDoc(doc(supDb, 'admin_logs', 'alog_spoof'), {
      adminUid: 'sup_1',
      adminRole: 'super_admin',
      actionType: 'SPOOF',
      targetDocumentId: 'rep_open',
      timestamp: now
    })
  );
  await assertSucceeds(
    setDoc(doc(supDb, 'admin_logs', 'alog_valid'), {
      adminUid: 'sup_1',
      adminRole: 'support_agent',
      actionType: 'REPORT_UNDER_REVIEW',
      targetDocumentId: 'rep_open',
      timestamp: now
    })
  );
});

test('13. Super Admin client isolation: denied call ICE candidates and user E2EE key backups', async () => {
  const now = Timestamp.now();
  await seedAdminDoc('super_1', {
    uid: 'super_1',
    role: 'super_admin',
    active: true,
    status: 'active',
    createdAt: now
  });
  await seedFixture(['calls', 'call_priv'], {
    chatId: 'dm_priv',
    callerId: 'u1',
    callerName: 'Alice',
    calleeId: 'u2',
    calleeName: 'Bob',
    participantUids: ['u1', 'u2'],
    callType: 'voice',
    status: 'connected',
    createdAt: now
  });
  await seedFixture(['calls', 'call_priv', 'candidates', 'c1'], {
    senderId: 'u1',
    participantUids: ['u1', 'u2'],
    sdpMid: '0',
    sdpMLineIndex: 0,
    sdp: 'candidate:1 1 UDP 2122252543 192.0.2.1 3478 typ host',
    createdAt: now
  });
  await seedFixture(['users', 'u1', 'security', 'e2ee_key_backup'], {
    docType: 'e2ee_key_backup',
    activeFingerprint: 'fp_12345678',
    materials: ['wrapped_key_material_v1'],
    createdAt: now
  });

  const superDb = testEnv.authenticatedContext('super_1', { admin: true, adminRole: 'super_admin' }).firestore();
  await assertSucceeds(getDoc(doc(superDb, 'calls', 'call_priv')));
  await assertFails(getDoc(doc(superDb, 'calls', 'call_priv', 'candidates', 'c1')));
  await assertFails(getDoc(doc(superDb, 'users', 'u1', 'security', 'e2ee_key_backup')));
});

