const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const pastTimestamp = () => new Date(Date.now() - 2000);

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// --- 1. Unauthenticated Rejections ---

test("Unauthenticated user: cannot read private users, public_profiles, or chats", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
});

// --- 2. Private User Profile (PII Isolation) ---

test("Private user profile: owner can create/read/update, other user cannot read or write", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      bio: "Hello",
      darkModeEnabled: true,
      notificationsEnabled: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" })
  );
  // Shadow update with ghost field must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice 2",
      isAdmin: true,
      updatedAt: pastTimestamp(),
    })
  );
});

// --- 3. Public Profiles Directory ---

test("Public profiles: owner writes, signed-in users query with discoverable == true", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "alice",
      bio: "Designer",
      isOnline: true,
      discoverable: true,
      lastSeen: pastTimestamp(),
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Unfiltered list must fail (Query Enforcer)
  await assertFails(bobDb.collection("public_profiles").get());
  // Filtered query succeeds
  await assertSucceeds(
    bobDb.collection("public_profiles").where("discoverable", "==", true).get()
  );
  // Cross-user write fails
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      displayName: "Spoofed",
      updatedAt: pastTimestamp(),
    })
  );
});

// --- 4. Chats & Messages Isolation ---

test("Chats & Messages: members can create/read/update/send, non-members denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = "chat_alice_bob";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Unfiltered chats query fails
  await assertFails(aliceDb.collection("chats").get());
  // Member-filtered chats query succeeds
  await assertSucceeds(
    bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get()
  );
  // Non-member cannot read chat
  await assertFails(charlieDb.collection("chats").doc(chatId).get());

  // Bob sends a message in the chat
  const msgId = "msg_1";
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId: chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Hey Alice!",
      readByUids: [BOB_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice queries messages with memberUids filter
  await assertSucceeds(
    aliceDb
      .collection("chats")
      .doc(chatId)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Charlie (non-member) cannot read Bob's message, run unfiltered query, or query Alice's messages
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    charlieDb
      .collection("chats")
      .doc(chatId)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_bad").set({
      chatId: chatId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      type: "text",
      text: "Intrusion",
      createdAt: pastTimestamp(),
    })
  );

  // Alice cannot delete Bob's message
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).delete()
  );
  // Bob cannot mark his own message deleted with non-canonical placeholder text
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Message deleted",
      deleted: true,
      updatedAt: pastTimestamp(),
    })
  );
  // Bob can mark his own message deleted using canonical wipe text
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "This message was deleted",
      deleted: true,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Typing indicator: members can toggle typingUids and typingTimestamps in direct and group chats, non-members denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const groupId = "group_typing_room";
  await assertSucceeds(
    aliceDb.collection("chats").doc(groupId).set({
      type: "group",
      title: "Design Squad",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Welcome",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob starts typing
  await assertSucceeds(
    bobDb.collection("chats").doc(groupId).update({
      typingUids: [BOB_UID],
      typingTimestamps: { [BOB_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Alice also starts typing concurrently in group chat
  await assertSucceeds(
    aliceDb.collection("chats").doc(groupId).update({
      typingUids: [BOB_UID, ALICE_UID],
      typingTimestamps: { [BOB_UID]: pastTimestamp(), [ALICE_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Bob stops typing
  await assertSucceeds(
    bobDb.collection("chats").doc(groupId).update({
      typingUids: [ALICE_UID],
      typingTimestamps: { [ALICE_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Non-member Charlie cannot toggle typing
  await assertFails(
    charlieDb.collection("chats").doc(groupId).update({
      typingUids: [CHARLIE_UID],
      typingTimestamps: { [CHARLIE_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );
});

test("Read receipts: recipient updates delivered and read statuses/timestamps in direct and group chats, non-member denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = "chat_read_receipts";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Are you free?",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const msgId = "msg_receipt_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId: chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Are you free?",
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob's device syncs the message -> marks deliveredByUids + deliveredTimestamps before opening chat
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      deliveredByUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredByUids: [ALICE_UID, BOB_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp(), [BOB_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Bob opens chat and marks chat + message read with server/past timestamp
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      deliveredByUids: [ALICE_UID, BOB_UID],
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredByUids: [ALICE_UID, BOB_UID],
      readByUids: [ALICE_UID, BOB_UID],
      readTimestamps: { [BOB_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Group chat delivery and read receipts across multiple members
  const groupId = "group_read_receipts";
  await assertSucceeds(
    aliceDb.collection("chats").doc(groupId).set({
      type: "group",
      title: "Project Sync",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      createdBy: ALICE_UID,
      lastMessageText: "Standup in 5m",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const grpMsgId = "grp_msg_receipt_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(groupId).collection("messages").doc(grpMsgId).set({
      chatId: groupId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      type: "text",
      text: "Standup in 5m",
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob receives (delivered) and Charlie reads in group chat
  await assertSucceeds(
    bobDb.collection("chats").doc(groupId).collection("messages").doc(grpMsgId).update({
      deliveredByUids: [ALICE_UID, BOB_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp(), [BOB_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    charlieDb.collection("chats").doc(groupId).collection("messages").doc(grpMsgId).update({
      deliveredByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      deliveredTimestamps: {
        [ALICE_UID]: pastTimestamp(),
        [BOB_UID]: pastTimestamp(),
        [CHARLIE_UID]: pastTimestamp(),
      },
      readByUids: [ALICE_UID, CHARLIE_UID],
      readTimestamps: { [CHARLIE_UID]: pastTimestamp() },
      updatedAt: pastTimestamp(),
    })
  );

  // Recipient cannot tamper with message text while marking delivered or read
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Tampered",
      deliveredByUids: [ALICE_UID, BOB_UID],
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Non-member Charlie cannot mark direct message delivered or read
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      readByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: pastTimestamp(),
    })
  );
});

test("Phone auth profile: E.164 phoneNumber validated and isolated to owner private doc", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Valid E.164 phoneNumber (+92 Pakistan) succeeds on owner private doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phoneNumber: "+923001234567",
      displayName: "Amina",
      bio: "Available on PulseChat",
      darkModeEnabled: true,
      notificationsEnabled: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Other user cannot read Alice's phoneNumber
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Malformed phoneNumber fails validation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "0300-abc",
      updatedAt: pastTimestamp(),
    })
  );

  // Exposing phoneNumber in public_profiles fails strict field allowlist
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Amina",
      handle: "amina",
      phoneNumber: "+923001234567",
      isOnline: true,
      discoverable: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("Chat themes: owner can customize per-chat accent/background in private doc, other user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      darkModeEnabled: true,
      notificationsEnabled: true,
      chatThemes: {},
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice sets work/personal themes for specific conversations
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      "chatThemes.dm_work_1": "accent=cobalt;bg=work_grid;tag=work",
      "chatThemes.dm_personal_2": "accent=rose;bg=personal_waves;tag=personal",
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot modify or read Alice's per-chat themes
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      "chatThemes.dm_work_1": "accent=amber;bg=aurora_glow;tag=vip",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Voice & Video calls: participants exchange SDP/ICE signals and log history, outsiders denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = "chat_call_dm";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const callId = "call_session_1";
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      chatId: chatId,
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "calling",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Outsider Charlie cannot read, query, or hijack the call
  await assertFails(charlieDb.collection("calls").doc(callId).get());
  await assertFails(
    charlieDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).update({ status: "ended", updatedAt: pastTimestamp() })
  );

  // Callee Bob queries his calls, transitions to ringing -> connecting with answer SDP
  await assertSucceeds(
    bobDb.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "connecting",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastTimestamp(),
    })
  );

  // ICE candidates exchange works for participants and denies Charlie
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).collection("candidates").doc("cand_1").set({
      senderId: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      sdp: "candidate:1 1 UDP 2122252543 192.168.1.2 54321 typ host",
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bobDb
      .collection("calls")
      .doc(callId)
      .collection("candidates")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("candidates").doc("cand_bad").set({
      senderId: CHARLIE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      sdp: "candidate:evil",
      createdAt: pastTimestamp(),
    })
  );

  // Participants cannot tamper with immutable callerId/callType
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      callType: "voice",
      updatedAt: pastTimestamp(),
    })
  );

  // Ending call updates duration and status
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ended",
      endedBy: ALICE_UID,
      endReason: "hangup",
      durationSeconds: 42,
      endedAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

// --- 5. Privacy & Security Rules Tests ---

test("Key bundles: owner publishes and rotates public keys, signed-in peers can read, others cannot overwrite", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const bundlePayload = {
    userId: ALICE_UID,
    identityPublicKey: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceIdentityKey1234567890",
    signedPreKeyPublic: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceSignedPreKey1234567890",
    signedPreKeySignature: "MEUCIQAliceSignedPreKeySignatureBase64String1234567890",
    oneTimePreKeyPublic: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceOneTimePreKey123456789",
    keyFingerprint: "12345-67890-ABCDE",
    protocolVersion: 1,
    keyVersion: 1,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  };

  await assertSucceeds(aliceDb.collection("key_bundles").doc(ALICE_UID).set(bundlePayload));
  await assertSucceeds(bobDb.collection("key_bundles").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("key_bundles").doc(ALICE_UID).update({
      keyVersion: 2,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Blocking & Block History: blocked users cannot send 1:1 messages or initiate calls; unblock restores access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const chatId = "chat_block_guard";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice blocks Bob and writes immutable audit event
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      blockedDisplayName: "Bob",
      blockedHandle: "bob",
      reason: "User blocked",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("block_history").doc("evt_1").set({
      blockerUid: ALICE_UID,
      targetUid: BOB_UID,
      targetDisplayName: "Bob",
      action: "blocked",
      reason: "User blocked",
      createdAt: pastTimestamp(),
    })
  );

  // Block history cannot be tampered with (update denied), and Bob cannot read Alice's block list
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("block_history").doc("evt_1").update({
      action: "unblocked",
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).get());

  // Bob is denied sending a direct message or starting a call while blocked
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_blocked").set({
      chatId: chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Blocked message",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("calls").doc("call_blocked").set({
      chatId: chatId,
      callerId: BOB_UID,
      callerName: "Bob",
      calleeId: ALICE_UID,
      calleeName: "Alice",
      participantUids: [BOB_UID, ALICE_UID],
      callType: "voice",
      status: "calling",
      createdAt: pastTimestamp(),
    })
  );

  // Alice unblocks Bob -> messaging works again
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_unblocked").set({
      chatId: chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Back again",
      createdAt: pastTimestamp(),
    })
  );
});

test("Disappearing messages: chat member can purge expired message but cannot purge unexpired message", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const chatId = "chat_disappear";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      disappearingDurationSeconds: 86400,
      disappearingUpdatedBy: ALICE_UID,
      disappearingUpdatedAt: pastTimestamp(),
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Expired message (epoch 1000ms)
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_expired").set({
      chatId: chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Secret",
      expiresAtEpochMs: 1000,
      createdAt: pastTimestamp(),
    })
  );

  // Future-expiring message
  const futureEpoch = Date.now() + 86400000;
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_live").set({
      chatId: chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Still valid",
      expiresAtEpochMs: futureEpoch,
      createdAt: pastTimestamp(),
    })
  );

  // Bob (recipient member) CANNOT delete unexpired message, CAN purge expired message
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_live").delete()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_expired").delete()
  );
});

test("Security docs & Reports: owner-only 2FA/chat_lock/privacy_settings; admin-only report review", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Security doc strictly isolated to owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("security").doc("privacy_settings").set({
      docType: "privacy_settings",
      lastSeenVisibility: "contacts",
      onlineVisibility: "everyone",
      screenshotMode: "block",
      defaultDisappearingSeconds: 604800,
      spamProtectionLevel: "strict",
      e2eeEnabled: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("security").doc("privacy_settings").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("security").doc("e2ee_key_backup").set({
      docType: "e2ee_key_backup",
      activeFingerprint: "AAAA-BBBB-CCCC-DDDD",
      materials: ["v1:dGVzdC1rZXktbWF0ZXJpYWw="],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("security").doc("e2ee_key_backup").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("security").doc("unknown_doc").set({
      docType: "unknown_doc",
      createdAt: pastTimestamp(),
    })
  );

  // Provision Charlie as active moderator with BOTH matching custom claim AND active /admins/{uid} doc
  const charlieAdminDb = testEnv.authenticatedContext(CHARLIE_UID, {
    admin: true,
    adminRole: "moderator",
  }).firestore();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(CHARLIE_UID).set({
      uid: CHARLIE_UID,
      role: "moderator",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
  });

  // Users cannot self-promote to admin
  await assertFails(
    bobDb.collection("admins").doc(BOB_UID).set({ role: "moderator", active: true, createdAt: pastTimestamp() })
  );

  // Alice submits a spam report
  const reportId = "rep_1";
  await assertSucceeds(
    aliceDb.collection("reports").doc(reportId).set({
      reporterId: ALICE_UID,
      reporterName: "Alice",
      reportedUserId: BOB_UID,
      reportedUserName: "Bob",
      category: "spam",
      description: "Repeated unsolicited links",
      status: "pending",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice can read her own report, Bob (reported user) cannot read or modify it
  await assertSucceeds(aliceDb.collection("reports").doc(reportId).get());
  await assertFails(bobDb.collection("reports").doc(reportId).get());
  await assertFails(
    aliceDb.collection("reports").doc(reportId).update({
      status: "resolved",
      updatedAt: pastTimestamp(),
    })
  );

  // Doc-only Charlie (missing admin custom claims) is DENIED listing or updating reports
  await assertFails(charlieDb.collection("reports").get());
  await assertFails(
    charlieDb.collection("reports").doc(reportId).update({
      status: "resolved",
      updatedAt: pastTimestamp(),
    })
  );

  // Dual-verified Admin Charlie (matching custom claims + active /admins doc) can list & update report review status
  await assertSucceeds(charlieAdminDb.collection("reports").get());
  await assertSucceeds(
    charlieAdminDb.collection("reports").doc(reportId).update({
      status: "resolved",
      reviewNotes: "Confirmed spam links; warning issued.",
      reviewedBy: CHARLIE_UID,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Presence sessions: owner updates multi-device activeSessions, lastHeartbeatAt, and same_as_last_seen privacy; peers cannot spoof", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "alice",
      isOnline: true,
      discoverable: true,
      lastSeenVisibility: "contacts",
      onlineVisibility: "same_as_last_seen",
      lastSeen: pastTimestamp(),
      lastHeartbeatAt: pastTimestamp(),
      activeSessions: {
        device_1: pastTimestamp(),
      },
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Add second device session and save matching privacy_settings doc
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      "activeSessions.device_2": pastTimestamp(),
      lastHeartbeatAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("security").doc("privacy_settings").set({
      docType: "privacy_settings",
      lastSeenVisibility: "contacts",
      onlineVisibility: "same_as_last_seen",
      screenshotMode: "allow",
      defaultDisappearingSeconds: 0,
      spamProtectionLevel: "standard",
      e2eeEnabled: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Device 1 goes offline while device 2 stays active
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      activeSessions: { device_2: pastTimestamp() },
      isOnline: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Invalid onlineVisibility fails
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      onlineVisibility: "invalid_mode",
      updatedAt: pastTimestamp(),
    })
  );

  // Oversized activeSessions (> 20) fails
  const tooManySessions = {};
  for (let i = 0; i < 21; i++) {
    tooManySessions[`dev_${i}`] = pastTimestamp();
  }
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      activeSessions: tooManySessions,
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot spoof Alice's presence or activeSessions
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      isOnline: false,
      activeSessions: {},
      updatedAt: pastTimestamp(),
    })
  );
});

test("Spark username index & locked auth collections: single-doc get without list, owner-only reservation, zero passwords", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminFs = context.firestore();
    await adminFs.collection("admins").doc(CHARLIE_UID).set({
      role: "moderator",
      createdAt: pastTimestamp(),
    });
    await adminFs.collection("private_auth").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "alice_sec",
      passwordHash: "reserved",
      createdAt: pastTimestamp(),
    });
    await adminFs.collection("auth_rate_limits").doc("bucket_1").set({
      count: 3,
      windowStartEpochMs: Date.now(),
      lockedUntilEpochMs: 0,
    });
  });

  // Legacy private_auth and auth_rate_limits stay completely denied
  for (const db of [unauthDb, aliceDb, charlieDb]) {
    await assertFails(db.collection("private_auth").doc(ALICE_UID).get());
    await assertFails(db.collection("private_auth").get());
    await assertFails(
      db.collection("private_auth").doc(ALICE_UID).set({ uid: ALICE_UID, username: "hack" })
    );
    await assertFails(db.collection("auth_rate_limits").doc("bucket_1").get());
    await assertFails(db.collection("auth_rate_limits").doc("bucket_1").delete());
  }

  // Unauthenticated user cannot claim or list usernames
  await assertFails(unauthDb.collection("usernames").get());
  await assertFails(
    unauthDb.collection("usernames").doc("alice_sec").set({
      username: "alice_sec",
      uid: ALICE_UID,
      authEmail: "alice@example.com",
      createdAt: pastTimestamp(),
    })
  );

  // Signed-in Alice can reserve her own lowercase username once
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_sec").set({
      username: "alice_sec",
      uid: ALICE_UID,
      authEmail: "alice@example.com",
      emailVerified: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Passwords/hashes must never be accepted in usernames docs
  await assertFails(
    bobDb.collection("usernames").doc("bob_sec").set({
      username: "bob_sec",
      uid: BOB_UID,
      authEmail: "bob@example.com",
      password: "plaintext-should-fail",
      createdAt: pastTimestamp(),
    })
  );

  // Listing usernames (directory scraping) is always denied; exact single-doc get works
  await assertFails(aliceDb.collection("usernames").get());
  await assertSucceeds(unauthDb.collection("usernames").doc("alice_sec").get());

  // Bob cannot overwrite or delete Alice's username
  await assertFails(
    bobDb.collection("usernames").doc("alice_sec").set({
      username: "alice_sec",
      uid: BOB_UID,
      authEmail: "bob@example.com",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("usernames").doc("alice_sec").delete());

  // Owner can set users/{uid} with empty/initial username once, then cannot spoof/change it later
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sec",
      darkModeEnabled: true,
      notificationsEnabled: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_sec",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "spoofed_username",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Bidirectional block markers (blocked_by): blocker sets own marker under target, target reads, third parties denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Alice writes users/{bob}/blocked_by/{alice} when blocking Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("blocked_by").doc(ALICE_UID).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      createdAt: pastTimestamp(),
    })
  );

  // Bob can read his own blocked_by collection so he hides Alice's online/last seen
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("blocked_by").get());
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("blocked_by").doc(ALICE_UID).get()
  );

  // Alice and Charlie cannot read Bob's blocked_by list, and Charlie cannot forge Alice's marker
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("blocked_by").get());
  await assertFails(charlieDb.collection("users").doc(BOB_UID).collection("blocked_by").get());
  await assertFails(
    charlieDb.collection("users").doc(BOB_UID).collection("blocked_by").doc(ALICE_UID).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    charlieDb.collection("users").doc(BOB_UID).collection("blocked_by").doc(ALICE_UID).delete()
  );

  // Alice removes her marker when unblocking Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("blocked_by").doc(ALICE_UID).delete()
  );
});

test("Zero-trust admin dual-check: requires matching custom claims AND active /admins doc; blocks claim-only, doc-only, mismatched, or deactivated admins", async () => {
  const superAdminDb = testEnv.authenticatedContext("super_claim_uid", {
    admin: true,
    adminRole: "super_admin",
  }).firestore();
  const claimOnlySuperDb = testEnv.authenticatedContext("claim_only_uid", {
    admin: true,
    adminRole: "super_admin",
  }).firestore();
  const mismatchedAdminDb = testEnv.authenticatedContext("mismatch_uid", {
    admin: true,
    adminRole: "moderator",
  }).firestore();
  const supportDb = testEnv.authenticatedContext("support_claim_uid", {
    admin: true,
    adminRole: "support_agent",
  }).firestore();
  const docOnlyAdminDb = testEnv.authenticatedContext("doc_only_uid").firestore();
  const normalDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("admins").doc("super_claim_uid").set({
      uid: "super_claim_uid",
      role: "super_admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    });
    await db.collection("admins").doc("mismatch_uid").set({
      uid: "mismatch_uid",
      role: "super_admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
    await db.collection("admins").doc("doc_only_uid").set({
      uid: "doc_only_uid",
      role: "admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
  });

  // Claim-only, doc-only, and mismatched-role admins are all DENIED
  for (const deniedDb of [claimOnlySuperDb, docOnlyAdminDb, mismatchedAdminDb, normalDb]) {
    await assertFails(deniedDb.collection("admins").get());
    await assertFails(
      deniedDb.collection("admin_settings").doc("app_config").set({
        appName: "PulseChat",
        maintenanceMode: true,
        registrationEnabled: true,
        updatedByUid: "bad_actor",
        updatedAt: pastTimestamp(),
      })
    );
  }

  // Dual-verified Super Admin can manage /admins and app settings
  await assertSucceeds(
    superAdminDb.collection("admin_settings").doc("app_config").set({
      appName: "PulseChat",
      maintenanceMode: false,
      registrationEnabled: true,
      updatedByUid: "super_claim_uid",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdminDb.collection("admins").doc("support_claim_uid").set({
      uid: "support_claim_uid",
      role: "support_agent",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Support Agent can list reports and read app settings, but cannot overwrite app settings or promote roles
  await assertSucceeds(supportDb.collection("reports").get());
  await assertFails(
    supportDb.collection("admin_settings").doc("app_config").update({
      maintenanceMode: true,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    supportDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      role: "super_admin",
      active: true,
      createdAt: pastTimestamp(),
    })
  );

  // Super Admin cannot demote, deactivate, or delete self
  await assertFails(
    superAdminDb.collection("admins").doc("super_claim_uid").update({
      role: "admin",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdminDb.collection("admins").doc("super_claim_uid").update({
      active: false,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdminDb.collection("admins").doc("super_claim_uid").delete()
  );

  // Deactivating /admins/{uid} overrides claim access cleanly
  await assertSucceeds(
    superAdminDb.collection("admins").doc("support_claim_uid").update({
      active: false,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(supportDb.collection("reports").get());
});

test("Admin whitelist: super_admin-only CRUD with strict schema validation; normal users, admins, and moderators denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const normalDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const regularAdminDb = testEnv.authenticatedContext("regular_admin_uid", {
    admin: true,
    adminRole: "admin",
  }).firestore();
  const superAdminDb = testEnv.authenticatedContext("super_whitelist_uid", {
    admin: true,
    adminRole: "super_admin",
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("admins").doc("super_whitelist_uid").set({
      uid: "super_whitelist_uid",
      role: "super_admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
    await db.collection("admins").doc("regular_admin_uid").set({
      uid: "regular_admin_uid",
      role: "admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
  });

  // Super Admin creates valid UID and email whitelist entries
  await assertSucceeds(
    superAdminDb.collection("admin_whitelist").doc("wl_alice").set({
      uid: ALICE_UID,
      role: "moderator",
      active: true,
      displayName: "Alice Mod",
      addedByUid: "super_whitelist_uid",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdminDb.collection("admin_whitelist").doc("wl_email").set({
      email: "ops@pulsechat.app",
      role: "admin",
      active: true,
      createdAt: pastTimestamp(),
    })
  );

  // Super Admin can read/list, update active flag, and delete whitelist entries
  await assertSucceeds(superAdminDb.collection("admin_whitelist").get());
  await assertSucceeds(
    superAdminDb.collection("admin_whitelist").doc("wl_alice").update({
      active: false,
      updatedAt: pastTimestamp(),
    })
  );

  // Invalid role, uppercase email, or missing identifier fail validation
  await assertFails(
    superAdminDb.collection("admin_whitelist").doc("wl_bad_role").set({
      uid: CHARLIE_UID,
      role: "root_owner",
      active: true,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdminDb.collection("admin_whitelist").doc("wl_bad_email").set({
      email: "UpperCase@PulseChat.app",
      role: "admin",
      active: true,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdminDb.collection("admin_whitelist").doc("wl_no_target").set({
      role: "admin",
      active: true,
      createdAt: pastTimestamp(),
    })
  );

  // Unauthenticated, normal users, and non-super admins cannot read, list, create, or delete whitelist entries
  for (const db of [unauthDb, normalDb, regularAdminDb]) {
    await assertFails(db.collection("admin_whitelist").doc("wl_alice").get());
    await assertFails(db.collection("admin_whitelist").get());
    await assertFails(
      db.collection("admin_whitelist").doc("wl_escalate").set({
        uid: BOB_UID,
        role: "super_admin",
        active: true,
        createdAt: pastTimestamp(),
      })
    );
    await assertFails(db.collection("admin_whitelist").doc("wl_alice").delete());
  }

  await assertSucceeds(superAdminDb.collection("admin_whitelist").doc("wl_email").delete());
});

test("Admin logs: authorized admins record immutable admin_logs entries; non-admins, spoofing, update, and delete denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const normalDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const modDb = testEnv.authenticatedContext("mod_logger_uid", {
    admin: true,
    adminRole: "moderator",
  }).firestore();
  const otherAdminDb = testEnv.authenticatedContext("other_admin_uid", {
    admin: true,
    adminRole: "admin",
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("admins").doc("mod_logger_uid").set({
      uid: "mod_logger_uid",
      role: "moderator",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
    await db.collection("admins").doc("other_admin_uid").set({
      uid: "other_admin_uid",
      role: "admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
  });

  // Moderator records user suspension and report resolution in admin_logs
  await assertSucceeds(
    modDb.collection("admin_logs").doc("log_suspend_bob").set({
      adminUid: "mod_logger_uid",
      actionType: "USER_SUSPENDED",
      timestamp: pastTimestamp(),
      targetDocumentId: BOB_UID,
      targetCollection: "user_moderation",
      adminName: "Mod One",
      adminRole: "moderator",
      details: "Repeated spam violations",
    })
  );
  await assertSucceeds(
    modDb.collection("admin_logs").doc("log_resolve_rep").set({
      adminUid: "mod_logger_uid",
      actionType: "REPORT_RESOLVED",
      timestamp: pastTimestamp(),
      targetDocumentId: "rep_123",
    })
  );

  // Admins can read/list admin_logs
  await assertSucceeds(otherAdminDb.collection("admin_logs").get());
  await assertSucceeds(modDb.collection("admin_logs").doc("log_suspend_bob").get());

  // Admins cannot update or delete existing admin_logs (immutable audit trail)
  await assertFails(
    otherAdminDb.collection("admin_logs").doc("log_suspend_bob").update({
      actionType: "USER_REACTIVATED",
    })
  );
  await assertFails(
    otherAdminDb.collection("admin_logs").doc("log_suspend_bob").delete()
  );

  // Admin cannot spoof another admin's UID
  await assertFails(
    modDb.collection("admin_logs").doc("log_spoof").set({
      adminUid: "other_admin_uid",
      actionType: "USER_SUSPENDED",
      timestamp: pastTimestamp(),
      targetDocumentId: BOB_UID,
    })
  );

  // Missing required fields or extra unapproved fields fail
  await assertFails(
    modDb.collection("admin_logs").doc("log_missing_target").set({
      adminUid: "mod_logger_uid",
      actionType: "USER_SUSPENDED",
      timestamp: pastTimestamp(),
    })
  );

  // Unauthenticated and normal users cannot read or write admin_logs
  for (const db of [unauthDb, normalDb]) {
    await assertFails(db.collection("admin_logs").get());
    await assertFails(db.collection("admin_logs").doc("log_suspend_bob").get());
    await assertFails(
      db.collection("admin_logs").doc("log_unauth").set({
        adminUid: BOB_UID,
        actionType: "USER_SUSPENDED",
        timestamp: pastTimestamp(),
        targetDocumentId: ALICE_UID,
      })
    );
  }
});

test("View Once photo & voice: Kotlin create payload succeeds, public URLs rejected, atomic per-recipient consume and wipe enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const dmId = "dm_view_once_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).set({
      type: "direct",
      title: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Valid E2EE View Once photo create (mirrors ChatRepository.sendMessage)
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("vo_photo_1").set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "image",
      text: "",
      mediaFileName: "vo_photo_1.jpg",
      mediaMimeType: "image/jpeg",
      mediaSizeBytes: 1234,
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      deleted: false,
      isEncrypted: true,
      encryptionVersion: 1,
      encryptedPayload: "enc_payload_base64",
      encryptedMediaData: "enc_media_base64",
      wrappedKeys: {
        [ALICE_UID]: { ek: "a", wk: "b" },
        [BOB_UID]: { ek: "c", wk: "d" },
      },
      viewOnce: true,
      viewOnceOpenedByUids: [],
      viewOnceOpenedTimestamps: {},
      viewOnceExpired: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Valid inline View Once voice create (mirrors non-E2EE ChatRepository.sendMessage)
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("vo_voice_1").set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "voice",
      text: "",
      mediaData: "base64_audio_data",
      mediaMimeType: "audio/mp4",
      durationMs: 4200,
      waveform: [12, 34, 56, 20],
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      deleted: false,
      viewOnce: true,
      viewOnceOpenedByUids: [],
      viewOnceOpenedTimestamps: {},
      viewOnceExpired: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Reject View Once message with public mediaUrl
  await assertFails(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("vo_bad_url").set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "image",
      text: "",
      mediaUrl: "https://storage.googleapis.com/bucket/public.jpg",
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      deleted: false,
      viewOnce: true,
      viewOnceOpenedByUids: [],
      viewOnceOpenedTimestamps: {},
      viewOnceExpired: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Sender cannot mark own View Once message consumed
  await assertFails(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("vo_photo_1").update({
      viewOnceOpenedByUids: [ALICE_UID],
      [`viewOnceOpenedTimestamps.${ALICE_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Non-member Charlie cannot consume
  await assertFails(
    charlieDb.collection("chats").doc(dmId).collection("messages").doc("vo_photo_1").update({
      viewOnceOpenedByUids: [CHARLIE_UID],
      [`viewOnceOpenedTimestamps.${CHARLIE_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Recipient Bob consumes 1:1 View Once photo and wipes media/ciphertext
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("vo_photo_1").update({
      viewOnceOpenedByUids: [BOB_UID],
      [`viewOnceOpenedTimestamps.${BOB_UID}`]: pastTimestamp(),
      viewOnceExpired: true,
      mediaData: "",
      mediaUrl: "",
      mediaStoragePath: "",
      encryptedPayload: "",
      encryptedMediaData: "",
      wrappedKeys: {},
      serverEncryptedPayload: "",
      serverEncryptedMedia: "",
      serverWrappedDek: "",
      updatedAt: pastTimestamp(),
    })
  );

  // Replay attempt by Bob fails
  await assertFails(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("vo_photo_1").update({
      viewOnceOpenedByUids: [BOB_UID],
      [`viewOnceOpenedTimestamps.${BOB_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Group chat: Bob consumes first without wiping; early wipe rejected; Charlie consumes second & wipes
  const grpId = "grp_view_once_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).set({
      type: "group",
      title: "VO Group",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).collection("messages").doc("vo_grp_1").set({
      chatId: grpId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      type: "voice",
      text: "",
      mediaData: "group_audio_base64",
      deliveredByUids: [ALICE_UID],
      deliveredTimestamps: { [ALICE_UID]: pastTimestamp() },
      readByUids: [ALICE_UID],
      deleted: false,
      viewOnce: true,
      viewOnceOpenedByUids: [],
      viewOnceOpenedTimestamps: {},
      viewOnceExpired: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot wipe before Charlie has opened
  await assertFails(
    bobDb.collection("chats").doc(grpId).collection("messages").doc("vo_grp_1").update({
      viewOnceOpenedByUids: [BOB_UID],
      [`viewOnceOpenedTimestamps.${BOB_UID}`]: pastTimestamp(),
      viewOnceExpired: true,
      mediaData: "",
      mediaUrl: "",
      mediaStoragePath: "",
      encryptedPayload: "",
      encryptedMediaData: "",
      wrappedKeys: {},
      serverEncryptedPayload: "",
      serverEncryptedMedia: "",
      serverWrappedDek: "",
      updatedAt: pastTimestamp(),
    })
  );

  // Bob records only his own consumption
  await assertSucceeds(
    bobDb.collection("chats").doc(grpId).collection("messages").doc("vo_grp_1").update({
      viewOnceOpenedByUids: [BOB_UID],
      [`viewOnceOpenedTimestamps.${BOB_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie consumes last and wipes payload
  await assertSucceeds(
    charlieDb.collection("chats").doc(grpId).collection("messages").doc("vo_grp_1").update({
      viewOnceOpenedByUids: [BOB_UID, CHARLIE_UID],
      [`viewOnceOpenedTimestamps.${CHARLIE_UID}`]: pastTimestamp(),
      viewOnceExpired: true,
      mediaData: "",
      mediaUrl: "",
      mediaStoragePath: "",
      encryptedPayload: "",
      encryptedMediaData: "",
      wrappedKeys: {},
      serverEncryptedPayload: "",
      serverEncryptedMedia: "",
      serverWrappedDek: "",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Group Info & Admin Controls: description, promote/demote, promoted admin actions, non-admin denial, and creator protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const grpId = "grp_admin_controls_1";

  // Owner Alice creates group with description and adminUids
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).set({
      type: "group",
      title: "Product Team",
      description: "Weekly planning and releases",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Non-admin Bob cannot edit description or promote himself
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      description: "Unauthorized edit",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Owner Alice updates description and promotes Bob to admin
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      description: "Sprint updates and design reviews",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Promoted admin Bob can update title, description, and remove Charlie
  await assertSucceeds(
    bobDb.collection("chats").doc(grpId).update({
      title: "Core Product Team",
      description: "Updated by admin Bob",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(grpId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: pastTimestamp(),
    })
  );

  // Promoted admin Bob cannot remove or demote owner Alice
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      memberUids: [BOB_UID],
      memberNames: { [BOB_UID]: "Bob" },
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      adminUids: [BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Owner Alice demotes Bob; Bob loses admin edit permission
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      adminUids: [ALICE_UID],
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      description: "Should fail after demotion",
      updatedAt: pastTimestamp(),
    })
  );
  // Removed member Charlie cannot edit
  await assertFails(
    charlieDb.collection("chats").doc(grpId).update({
      title: "Hijack",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Group Invites, avatar update, leave group, and ownership transfer follow zero-trust rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const grpId = "grp_invite_transfer_1";
  const inviteCode = "abc123def456";

  // Seed group with Alice (owner) and Bob (member)
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).set({
      type: "group",
      title: "Weekend Crew",
      description: "Trip planning",
      avatarData: "",
      inviteCode,
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Admin Alice updates custom group avatar
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      avatarData: "data:image/jpeg;base64,/9j/4AAQ",
      updatedAt: pastTimestamp(),
    })
  );

  // Non-admin Bob cannot update group avatar
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      avatarData: "data:image/jpeg;base64,BAD",
      updatedAt: pastTimestamp(),
    })
  );

  // Member creates invite lookup doc; listing all invites is forbidden
  await assertSucceeds(
    aliceDb.collection("group_invites").doc(inviteCode).set({
      code: inviteCode,
      chatId: grpId,
      title: "Weekend Crew",
      description: "Trip planning",
      memberCount: 2,
      createdBy: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(charlieDb.collection("group_invites").get());
  await assertSucceeds(charlieDb.collection("group_invites").doc(inviteCode).get());

  // Charlie joins group using active invite code
  await assertSucceeds(
    charlieDb.collection("chats").doc(grpId).update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      updatedAt: pastTimestamp(),
    })
  );

  // Non-owner Bob cannot transfer ownership
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      createdBy: BOB_UID,
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Non-owner Charlie leaves voluntarily
  await assertSucceeds(
    charlieDb.collection("chats").doc(grpId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: pastTimestamp(),
    })
  );

  // Owner Alice transfers ownership to Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      createdBy: BOB_UID,
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Former owner Alice (now non-owner) can leave voluntarily
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).update({
      memberUids: [BOB_UID],
      memberNames: { [BOB_UID]: "Bob" },
      adminUids: [BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );
});

test("Polls: members create polls and update only their own pollVotes entry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const grpId = "grp_polls_1";
  const pollId = "poll_msg_1";

  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).set({
      type: "group",
      title: "Lunch Squad",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).collection("messages").doc(pollId).set({
      chatId: grpId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "poll",
      text: "Where for lunch?",
      pollQuestion: "Where for lunch?",
      pollOptions: ["Tacos", "Ramen", "Pizza"],
      pollVotes: {},
      pollAllowMultiple: false,
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      deleted: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice votes option 0
  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).collection("messages").doc(pollId).update({
      [`pollVotes.${ALICE_UID}`]: "0",
      updatedAt: pastTimestamp(),
    })
  );

  // Bob votes option 2
  await assertSucceeds(
    bobDb.collection("chats").doc(grpId).collection("messages").doc(pollId).update({
      [`pollVotes.${BOB_UID}`]: "2",
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot overwrite Alice's vote
  await assertFails(
    bobDb.collection("chats").doc(grpId).collection("messages").doc(pollId).update({
      [`pollVotes.${ALICE_UID}`]: "1",
      updatedAt: pastTimestamp(),
    })
  );

  // Non-member Charlie cannot vote
  await assertFails(
    charlieDb.collection("chats").doc(grpId).collection("messages").doc(pollId).update({
      [`pollVotes.${CHARLIE_UID}`]: "0",
      updatedAt: pastTimestamp(),
    })
  );
});

// --- Per-User Chat Deletion (WhatsApp-style) ---

test("Per-user chat deletion: Alice deletes direct chat only for herself; Bob and shared doc stay intact", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = "dm_delete_isolation_1";
  const msgId = "msg_keep_1";
  const msgTs = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Secret hello",
      lastMessageType: "text",
      lastMessageSenderId: BOB_UID,
      lastMessageAt: msgTs,
      pinnedBy: [ALICE_UID, BOB_UID],
      archivedBy: [ALICE_UID],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID, BOB_UID],
      readByUids: [BOB_UID],
      createdAt: msgTs,
      updatedAt: msgTs,
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Secret hello",
      deliveredByUids: [BOB_UID],
      readByUids: [BOB_UID],
      deleted: false,
      createdAt: msgTs,
      updatedAt: msgTs,
    })
  );

  // Regular member cannot hard-delete shared chat document
  await assertFails(aliceDb.collection("chats").doc(chatId).delete());
  await assertFails(bobDb.collection("chats").doc(chatId).delete());

  // Non-member Charlie cannot hide/delete the chat
  await assertFails(
    charlieDb.collection("chats").doc(chatId).update({
      [`deletedAtBy.${CHARLIE_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice cannot set Bob's deletedAtBy entry
  await assertFails(
    aliceDb.collection("chats").doc(chatId).update({
      [`deletedAtBy.${BOB_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice cannot unpin Bob while deleting for herself
  await assertFails(
    aliceDb.collection("chats").doc(chatId).update({
      [`deletedAtBy.${ALICE_UID}`]: pastTimestamp(),
      pinnedBy: [],
      archivedBy: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Alice deletes the chat only for herself (removes only her own pin/archive)
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).update({
      [`deletedAtBy.${ALICE_UID}`]: pastTimestamp(),
      pinnedBy: [BOB_UID],
      archivedBy: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Bob's chat metadata and existing message remain intact
  const chatRefForBob = bobDb.collection("chats").doc(chatId);
  const bobDoc = await assertSucceeds(chatRefForBob.get());
  const bobData = bobDoc.data();
  if (!bobData.memberUids.includes(BOB_UID) || !bobData.pinnedBy.includes(BOB_UID)) {
    throw new Error("Bob's chat state must remain intact after Alice deletes");
  }
  const bobMsgDoc = await assertSucceeds(chatRefForBob.collection("messages").doc(msgId).get());
  if (!bobMsgDoc.exists || bobMsgDoc.data().text !== "Secret hello") {
    throw new Error("Existing message must remain readable for Bob");
  }
});

test("Per-user chat deletion: group member deletion leaves group and other members intact", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const grpId = "grp_delete_isolation_1";
  const ts = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(grpId).set({
      type: "group",
      title: "Team Chat",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Group hello",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular member Bob cannot hard-delete shared group document
  await assertFails(bobDb.collection("chats").doc(grpId).delete());

  // Bob deletes the group only for himself
  await assertSucceeds(
    bobDb.collection("chats").doc(grpId).update({
      [`deletedAtBy.${BOB_UID}`]: pastTimestamp(),
      pinnedBy: [],
      archivedBy: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie and Alice still see the group with Bob's membership preserved
  const charlieDoc = await assertSucceeds(charlieDb.collection("chats").doc(grpId).get());
  const members = charlieDoc.data().memberUids;
  if (!members.includes(ALICE_UID) || !members.includes(BOB_UID) || !members.includes(CHARLIE_UID)) {
    throw new Error("Group membership must remain preserved");
  }

  // Bob cannot overwrite Alice's deletion timestamp
  await assertFails(
    bobDb.collection("chats").doc(grpId).update({
      [`deletedAtBy.${ALICE_UID}`]: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("Message deletion: Delete for Me is self-scoped and preserves message for others", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = "dm_msg_delete_me_1";
  const msgId = "msg_shared_1";
  const ts = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Important note",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      pinnedBy: [],
      archivedBy: [],
      typingUids: [],
      typingTimestamps: {},
      deliveredByUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId: chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Important note",
      createdAt: ts,
    })
  );

  const bobMsgRef = bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId);
  const aliceMsgRef = aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId);

  // Bob can Delete for Me (adds only his own UID)
  await assertSucceeds(
    bobMsgRef.update({
      deletedForUids: [BOB_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Original message stays intact for Alice
  const aliceRead = await assertSucceeds(aliceMsgRef.get());
  if (aliceRead.data().text !== "Important note" || aliceRead.data().deleted === true) {
    throw new Error("Delete for Me must not modify shared message text or deleted flag");
  }

  // Bob cannot add Alice's UID or remove Alice once added
  await assertFails(
    bobMsgRef.update({
      deletedForUids: [BOB_UID, ALICE_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot modify shared message text alongside deletedForUids
  await assertFails(
    bobMsgRef.update({
      deletedForUids: [BOB_UID],
      text: "Tampered",
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot Delete for Everyone on Alice's message
  await assertFails(
    bobMsgRef.update({
      text: "This message was deleted",
      deleted: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Non-member Charlie cannot update deletedForUids
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deletedForUids: [BOB_UID, CHARLIE_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Alice can also add herself without removing Bob
  await assertSucceeds(
    aliceMsgRef.update({
      deletedForUids: [BOB_UID, ALICE_UID],
      updatedAt: pastTimestamp(),
    })
  );

  // Alice cannot remove Bob from deletedForUids
  await assertFails(
    aliceMsgRef.update({
      deletedForUids: [ALICE_UID],
      updatedAt: pastTimestamp(),
    })
  );
});

test("Messages create security: rejects server_managed_v1 and spoofed/incomplete memberUids; allows reversed exact memberUids set", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatId = "dm_sec_checks_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      createdAt: pastTimestamp(),
    })
  );

  // Reject deprecated server_managed_v1 encryption mode on new messages
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("m_server_mode").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Blocked server mode",
      encryptionMode: "server_managed_v1",
      createdAt: pastTimestamp(),
    })
  );

  // Reject missing member from denormalized memberUids
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("m_missing_member").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID],
      type: "text",
      text: "Missing Bob",
      createdAt: pastTimestamp(),
    })
  );

  // Reject spoofed extra member in denormalized memberUids
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("m_spoof_member").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      type: "text",
      text: "Extra Charlie",
      createdAt: pastTimestamp(),
    })
  );

  // Allow exact same memberUids set in reversed order + legacy_e2ee_v1 mode
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("m_reversed_ok").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [BOB_UID, ALICE_UID],
      type: "text",
      text: "Ciphertext envelope",
      encryptionMode: "legacy_e2ee_v1",
      isEncrypted: true,
      createdAt: pastTimestamp(),
    })
  );
});

test("Audit & security logs: admin_activity_logs and security_events enforce RBAC, anti-spoofing, and immutability", async () => {
  const normalDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const modDb = testEnv.authenticatedContext("audit_mod_uid", {
    admin: true,
    adminRole: "moderator",
  }).firestore();
  const adminDb = testEnv.authenticatedContext("audit_admin_uid", {
    admin: true,
    adminRole: "admin",
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("admins").doc("audit_mod_uid").set({
      uid: "audit_mod_uid",
      role: "moderator",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
    await db.collection("admins").doc("audit_admin_uid").set({
      uid: "audit_admin_uid",
      role: "admin",
      active: true,
      status: "active",
      createdAt: pastTimestamp(),
    });
  });

  // Valid admin_activity_logs create succeeds; role/UID spoof, update, delete fail
  await assertSucceeds(
    modDb.collection("admin_activity_logs").doc("act_1").set({
      adminUid: "audit_mod_uid",
      adminName: "Audit Mod",
      adminRole: "moderator",
      action: "REPORT_REVIEW",
      targetType: "report",
      targetId: "rep_1",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    modDb.collection("admin_activity_logs").doc("act_spoof_role").set({
      adminUid: "audit_mod_uid",
      adminName: "Audit Mod",
      adminRole: "super_admin",
      action: "REPORT_REVIEW",
      targetType: "report",
      targetId: "rep_1",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    adminDb.collection("admin_activity_logs").doc("act_1").update({
      action: "TAMPERED",
    })
  );
  await assertFails(
    adminDb.collection("admin_activity_logs").doc("act_1").delete()
  );
  await assertFails(normalDb.collection("admin_activity_logs").get());

  // Valid security_events create succeeds; moderator cannot list; update/delete fail
  await assertSucceeds(
    modDb.collection("security_events").doc("sec_1").set({
      eventType: "ADMIN_ACTION",
      severity: "info",
      description: "Reviewed report rep_1",
      actorUid: "audit_mod_uid",
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(adminDb.collection("security_events").get());
  await assertFails(modDb.collection("security_events").get());
  await assertFails(normalDb.collection("security_events").get());
  await assertFails(
    modDb.collection("security_events").doc("sec_spoof").set({
      eventType: "ADMIN_ACTION",
      severity: "warning",
      description: "Spoofed actor",
      actorUid: "audit_admin_uid",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    adminDb.collection("security_events").doc("sec_1").update({ severity: "critical" })
  );
  await assertFails(
    adminDb.collection("security_events").doc("sec_1").delete()
  );
});









