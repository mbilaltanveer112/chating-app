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
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc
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
