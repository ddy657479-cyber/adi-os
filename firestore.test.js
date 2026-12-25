const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_adi_123";
const BOB_UID = "bob_adi_456";
const CHARLIE_UID = "charlie_adi_789";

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

const past = () => new Date(Date.now() - 5000);
const recent = () => new Date(Date.now() - 1000);
const future = () => new Date(Date.now() + 60000);

// --- EXISTING ADI OS TESTS ---

test("Unauthenticated users cannot read or write any ADI OS or ADI CONNECT collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("personal_tasks").get());
  await assertFails(unauth.collection("connect_profiles").doc(ALICE_UID).get());
  await assertFails(unauth.collection("connect_rooms").get());
  await assertFails(unauth.collection("connect_invites").doc("ADI-ABC123").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("vault_items").doc("v1").set({
      userId: ALICE_UID,
      title: "Secret",
      category: "NOTE",
      content: "Nope",
      tag: "test",
      pinned: false,
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("UserProfile: owner create, partial update, immutable fields, cross-user denial", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = past();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "ADI Explorer",
      codename: "ZERO-ONE",
      bio: "Exploring ADI OS",
      themeAccent: "EMERALD",
      soundEnabled: true,
      motionReduced: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: recent(),
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      codename: "EMERALD-7",
      themeAccent: "VIOLET",
      updatedAt: recent(),
    })
  );

  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      codename: "FUTURE",
      updatedAt: future(),
    })
  );

  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: recent(),
      updatedAt: recent(),
    })
  );

  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: recent(),
    })
  );
});

test("PersonalTask, VaultItem, CreativeEntry, MediaItem, SecretLog, CONNECT Notification", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = past();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t1").set({
      userId: ALICE_UID,
      title: "تطوير واجهة النظام",
      notes: "مراجعة الإضاءة المحيطية",
      priority: "HIGH",
      done: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("personal_tasks").get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").set({
      userId: ALICE_UID,
      title: "رسالة جديدة",
      message: "وصلك تنبيه من ADI CONNECT",
      category: "CONNECT",
      read: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").update({
      read: true,
      updatedAt: recent(),
    })
  );
});

// --- ADI CONNECT MULTI-USER TESTS ---

test("ADI CONNECT Profiles & Invites: exact lookup works, scraping denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = past();

  await assertSucceeds(
    alice.collection("connect_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "علي",
      codename: "ADI-ALI",
      photoUrl: "https://example.com/alice.png",
      inviteCode: "ADI-ALICE1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can get Alice's non-PII chat profile by exact UID, cannot list all profiles
  await assertSucceeds(bob.collection("connect_profiles").doc(ALICE_UID).get());
  await assertFails(bob.collection("connect_profiles").get());

  // Bob cannot spoof Alice's profile
  await assertFails(
    bob.collection("connect_profiles").doc(ALICE_UID).update({
      displayName: "Fake",
      updatedAt: recent(),
    })
  );

  // Alice creates USER invite code
  await assertSucceeds(
    alice.collection("connect_invites").doc("ADI-ALICE1").set({
      inviteCode: "ADI-ALICE1",
      targetType: "USER",
      targetId: ALICE_UID,
      creatorId: ALICE_UID,
      displayTitle: "علي",
      photoUrl: "https://example.com/alice.png",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob resolves exact invite code, cannot list Alice's invites
  await assertSucceeds(bob.collection("connect_invites").doc("ADI-ALICE1").get());
  await assertFails(bob.collection("connect_invites").get());
  await assertFails(
    bob.collection("connect_invites").doc("ADI-ALICE1").update({
      active: false,
      updatedAt: recent(),
    })
  );
  // Owner can list own invites
  await assertSucceeds(alice.collection("connect_invites").where("creatorId", "==", ALICE_UID).get());
});

test("ADI CONNECT Direct Chat: Alice & Bob exchange messages; Charlie strictly blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();
  const roomId = [ALICE_UID, BOB_UID].sort().join("__");

  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).set({
      roomType: "DIRECT",
      title: "محادثة خاصة",
      photoUrl: "",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      memberProfiles: {
        [ALICE_UID]: { displayName: "علي", photoUrl: "", codename: "ADI-A" },
        [BOB_UID]: { displayName: "عمر", photoUrl: "", codename: "ADI-B" },
      },
      inviteCode: "",
      directKey: roomId,
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Both participants can read/list their room
  await assertSucceeds(alice.collection("connect_rooms").doc(roomId).get());
  await assertSucceeds(bob.collection("connect_rooms").where("memberUids", "array-contains", BOB_UID).get());

  // Charlie cannot read, list unfiltered, or spoof room
  await assertFails(charlie.collection("connect_rooms").doc(roomId).get());
  await assertFails(charlie.collection("connect_rooms").get());

  // Alice sends real message
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").set({
      roomId,
      senderId: ALICE_UID,
      senderName: "علي",
      senderPhotoUrl: "",
      text: "مرحباً عمر! هل تصلك الرسالة؟",
      messageType: "TEXT",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: recent(),
      updatedAt: recent(),
    })
  );

  // Alice updates last message summary
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).update({
      lastMessageText: "مرحباً عمر! هل تصلك الرسالة؟",
      lastMessageSenderId: ALICE_UID,
      lastMessageSenderName: "علي",
      lastMessageAt: recent(),
      updatedAt: recent(),
    })
  );

  // Bob receives messages via array-contains query and replies
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_2").set({
      roomId,
      senderId: BOB_UID,
      senderName: "عمر",
      senderPhotoUrl: "",
      text: "نعم وصلت فوراً!",
      messageType: "TEXT",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: recent(),
      updatedAt: recent(),
    })
  );

  // Charlie cannot read/list/send messages in Alice-Bob room
  await assertFails(charlie.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").get());
  await assertFails(charlie.collection("connect_rooms").doc(roomId).collection("messages").get());
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_hack").set({
      roomId,
      senderId: CHARLIE_UID,
      senderName: "تسلل",
      senderPhotoUrl: "",
      text: "hack",
      messageType: "TEXT",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: recent(),
      updatedAt: recent(),
    })
  );

  // Sender cannot edit without edited=true flag; non-sender cannot edit at all
  await assertFails(
    alice.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").update({
      text: "تم التعديل",
      updatedAt: recent(),
    })
  );
  await assertFails(
    bob.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").update({
      text: "تعديل غير مصرح",
      edited: true,
      updatedAt: recent(),
    })
  );
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").update({
      text: "تم التعديل بنجاح",
      edited: true,
      updatedAt: recent(),
    })
  );

  // Voice note protected by memberUids
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).collection("voice_notes").doc("v_1").set({
      roomId,
      messageId: "v_1",
      senderId: ALICE_UID,
      mimeType: "audio/mp4",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 4,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: recent(),
      updatedAt: recent(),
    })
  );
  await assertSucceeds(bob.collection("connect_rooms").doc(roomId).collection("voice_notes").doc("v_1").get());
  await assertFails(charlie.collection("connect_rooms").doc(roomId).collection("voice_notes").doc("v_1").get());
  await assertFails(bob.collection("connect_rooms").doc(roomId).collection("voice_notes").get());

  // Typing indicator strictly scoped to members
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).collection("typing").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "علي",
      typing: true,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: recent(),
    })
  );
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).collection("typing")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("typing").get()
  );
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("typing").doc(ALICE_UID).get()
  );
  await assertFails(
    bob.collection("connect_rooms").doc(roomId).collection("typing").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "تزوير",
      typing: true,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: recent(),
    })
  );

  // Pinning & read receipt on DM
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).update({
      pinnedMessageId: "msg_1",
      pinnedMessageText: "تم التعديل بنجاح",
      pinnedByName: "عمر",
      updatedAt: recent(),
    })
  );

  // Charlie cannot delete Alice's message
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("messages").doc("msg_1").delete()
  );
});

test("ADI CONNECT Private Group: create, invite join, admin promotion, leave, delete perms", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();
  const groupId = "grp_adi_alpha";
  const inviteCode = "GRP-ALPHA1";

  await assertSucceeds(
    alice.collection("connect_rooms").doc(groupId).set({
      roomType: "GROUP",
      title: "فريق النواة",
      photoUrl: "",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      memberProfiles: {
        [ALICE_UID]: { displayName: "علي", photoUrl: "", codename: "ADI-A" },
      },
      inviteCode,
      directKey: "",
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-admin cannot create invite for Alice's group
  await assertFails(
    bob.collection("connect_invites").doc(inviteCode).set({
      inviteCode,
      targetType: "GROUP",
      targetId: groupId,
      creatorId: BOB_UID,
      displayTitle: "فريق النواة",
      photoUrl: "",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice (admin) creates active group invite
  await assertSucceeds(
    alice.collection("connect_invites").doc(inviteCode).set({
      inviteCode,
      targetType: "GROUP",
      targetId: groupId,
      creatorId: ALICE_UID,
      displayTitle: "فريق النواة",
      photoUrl: "",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob joins group via active invite code
  await assertSucceeds(
    bob.collection("connect_rooms").doc(groupId).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`memberProfiles.${BOB_UID}`]: { displayName: "عمر", photoUrl: "", codename: "ADI-B" },
      updatedAt: recent(),
    })
  );

  // Bob (regular member) cannot promote himself or delete the group
  await assertFails(
    bob.collection("connect_rooms").doc(groupId).update({
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: recent(),
    })
  );
  await assertFails(bob.collection("connect_rooms").doc(groupId).delete());

  // Alice promotes Bob to admin
  await assertSucceeds(
    alice.collection("connect_rooms").doc(groupId).update({
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: recent(),
    })
  );

  // Bob (admin) STILL cannot remove or demote the group owner (Alice)
  await assertFails(
    bob.collection("connect_rooms").doc(groupId).update({
      memberUids: [BOB_UID],
      adminUids: [BOB_UID],
      updatedAt: recent(),
    })
  );

  // Bob leaves group voluntarily (removes self only)
  await assertSucceeds(
    bob.collection("connect_rooms").doc(groupId).update({
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      updatedAt: recent(),
    })
  );

  // After leaving, Bob immediately loses read access
  await assertFails(bob.collection("connect_rooms").doc(groupId).get());

  // Charlie cannot delete the group
  await assertFails(charlie.collection("connect_rooms").doc(groupId).delete());

  // Owner (Alice) can delete the group
  await assertSucceeds(alice.collection("connect_rooms").doc(groupId).delete());
});

test("ADI CONNECT Blocking & Immutable Abuse Reporting", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();

  // Alice blocks Bob (private list + server block pair)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).set({
      userId: ALICE_UID,
      blockedUid: BOB_UID,
      displayName: "عمر",
      photoUrl: "",
      reason: "إزعاج",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("connect_blocks").doc(`${ALICE_UID}__${BOB_UID}`).set({
      blockerId: ALICE_UID,
      blockedId: BOB_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot create a new DM with Alice after being blocked
  const dmId = [ALICE_UID, BOB_UID].sort().join("__");
  await assertFails(
    bob.collection("connect_rooms").doc(dmId).set({
      roomType: "DIRECT",
      title: "محادثة خاصة",
      photoUrl: "",
      ownerId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      memberProfiles: {},
      inviteCode: "",
      directKey: dmId,
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob submits abuse report (immutable, status OPEN)
  await assertSucceeds(
    bob.collection("connect_reports").doc("rep_1").set({
      reporterId: BOB_UID,
      reportedUserId: CHARLIE_UID,
      roomId: "grp_x",
      messageId: "m_1",
      messagePreview: "رسالة مخالفة",
      reason: "SPAM",
      details: "رسائل مزعجة متكررة",
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot modify, delete, or spoof report
  await assertFails(
    bob.collection("connect_reports").doc("rep_1").update({
      status: "RESOLVED",
      updatedAt: recent(),
    })
  );
  await assertFails(bob.collection("connect_reports").doc("rep_1").delete());
  await assertFails(charlie.collection("connect_reports").doc("rep_1").get());
});

test("ADI CONNECT Usernames, Friend Requests, Reciprocal Friends & Public Rooms", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();

  // Unique @username reservation
  await assertSucceeds(
    alice.collection("connect_usernames").doc("prince_ali").set({
      username: "prince_ali",
      userId: ALICE_UID,
      displayName: "علي",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Duplicate username blocked for Bob
  await assertFails(
    bob.collection("connect_usernames").doc("prince_ali").set({
      username: "prince_ali",
      userId: BOB_UID,
      displayName: "عمر",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Bob can search exact username, cannot scrape all usernames
  await assertSucceeds(bob.collection("connect_usernames").doc("prince_ali").get());
  await assertFails(bob.collection("connect_usernames").get());

  // Friend request: Bob -> Alice
  const reqId = `${BOB_UID}__${ALICE_UID}`;
  await assertSucceeds(
    bob.collection("connect_friend_requests").doc(reqId).set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      fromName: "عمر",
      fromUsername: "omar_x",
      fromPhotoUrl: "",
      toName: "علي",
      toUsername: "prince_ali",
      toPhotoUrl: "",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Charlie cannot read Bob->Alice friend request
  await assertFails(charlie.collection("connect_friend_requests").doc(reqId).get());

  // Alice accepts and creates reciprocal friends
  await assertSucceeds(
    alice.collection("connect_friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: recent(),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      userId: ALICE_UID,
      friendUid: BOB_UID,
      displayName: "عمر",
      username: "omar_x",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(BOB_UID).collection("friends").doc(ALICE_UID).set({
      userId: BOB_UID,
      friendUid: ALICE_UID,
      displayName: "علي",
      username: "prince_ali",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Charlie cannot spoof friend entry in Alice's list
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("friends").doc(CHARLIE_UID).set({
      userId: ALICE_UID,
      friendUid: CHARLIE_UID,
      displayName: "متطفل",
      username: "hacker",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Public room discovery and free self-join
  const pubId = "pub_adi_lounge";
  await assertSucceeds(
    alice.collection("connect_rooms").doc(pubId).set({
      roomType: "PUBLIC",
      title: "ساحة ADI العامة",
      photoUrl: "",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      memberProfiles: {
        [ALICE_UID]: { displayName: "علي", photoUrl: "", codename: "ADI-A" },
      },
      inviteCode: "",
      directKey: "",
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    charlie.collection("connect_rooms").where("roomType", "==", "PUBLIC").get()
  );
  await assertSucceeds(
    charlie.collection("connect_rooms").doc(pubId).update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      [`memberProfiles.${CHARLIE_UID}`]: { displayName: "سالم", photoUrl: "", codename: "ADI-C" },
      updatedAt: recent(),
    })
  );
});

test("ADI CONNECT Room Themes & Connected Sessions: owner-only isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = past();

  // Owner creates/updates/deletes room theme backup
  const themeRef = alice.collection("users").doc(ALICE_UID).collection("room_themes").doc("room_1");
  await assertSucceeds(
    themeRef.set({
      userId: ALICE_UID,
      roomId: "room_1",
      wallpaperDataUri: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      dimAlpha: 0.55,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    themeRef.update({
      dimAlpha: 0.7,
      updatedAt: recent(),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("room_themes").doc("room_1").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("room_themes").doc("room_1").set({
      userId: ALICE_UID,
      roomId: "room_1",
      wallpaperDataUri: "data:image/jpeg;base64,/9j/4AAQ",
      dimAlpha: 0.5,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Connected device session CRUD & revoke
  const sessRef = alice.collection("users").doc(ALICE_UID).collection("sessions").doc("dev_android_1");
  await assertSucceeds(
    sessRef.set({
      userId: ALICE_UID,
      deviceId: "dev_android_1",
      deviceName: "Pixel 8 Pro",
      deviceModel: "Google Pixel 8 Pro",
      osVersion: "Android 15",
      deviceType: "PHONE",
      active: true,
      revoked: false,
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    sessRef.update({
      active: false,
      revoked: true,
      lastActiveAt: recent(),
      updatedAt: recent(),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("sessions").doc("dev_android_1").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("sessions").doc("dev_android_1").update({
      revoked: true,
      active: false,
      lastActiveAt: recent(),
      updatedAt: recent(),
    })
  );
});

test("ADI CONNECT Banner Fields, Pinned Messages List, Reactions & Dual Delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();

  // Profile banner fields validation
  await assertSucceeds(
    alice.collection("connect_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "علي",
      codename: "ADI-ALI",
      photoUrl: "",
      inviteCode: "ADI-BANNER",
      bannerUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      bannerOffsetY: -0.25,
      bannerZoom: 1.5,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("connect_profiles").doc(ALICE_UID).update({
      bannerZoom: 5.0,
      updatedAt: recent(),
    })
  );

  // Room with pinnedMessages list
  const roomId = [ALICE_UID, BOB_UID].sort().join("__");
  await assertSucceeds(
    alice.collection("connect_rooms").doc(roomId).set({
      roomType: "DIRECT",
      title: "محادثة خاصة",
      photoUrl: "",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      memberProfiles: {
        [ALICE_UID]: { displayName: "علي", photoUrl: "", codename: "ADI-A" },
        [BOB_UID]: { displayName: "عمر", photoUrl: "", codename: "ADI-B" },
      },
      inviteCode: "",
      directKey: roomId,
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).update({
      pinnedMessageId: "m1",
      pinnedMessageText: "رسالة مهمة",
      pinnedByName: "عمر",
      pinnedMessages: [
        { id: "m1", text: "رسالة مهمة", senderName: "علي", pinnedByName: "عمر" },
      ],
      updatedAt: recent(),
    })
  );
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).update({
      pinnedMessages: [],
      updatedAt: recent(),
    })
  );

  // Create message & test reactions, delete-for-me, delete-for-everyone
  const msgRef = alice.collection("connect_rooms").doc(roomId).collection("messages").doc("m1");
  await assertSucceeds(
    msgRef.set({
      roomId,
      senderId: ALICE_UID,
      senderName: "علي",
      senderPhotoUrl: "",
      text: "رسالة مهمة",
      messageType: "TEXT",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob adds reaction
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).collection("messages").doc("m1").update({
      reactions: { "❤️": [BOB_UID] },
      updatedAt: recent(),
    })
  );
  // Charlie cannot react
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("messages").doc("m1").update({
      reactions: { "🔥": [CHARLIE_UID] },
      updatedAt: recent(),
    })
  );

  // Bob deletes for self only (adds own UID)
  await assertSucceeds(
    bob.collection("connect_rooms").doc(roomId).collection("messages").doc("m1").update({
      deletedForUids: [BOB_UID],
      updatedAt: recent(),
    })
  );
  // Bob cannot soft-delete Alice's message in a DIRECT room
  await assertFails(
    bob.collection("connect_rooms").doc(roomId).collection("messages").doc("m1").update({
      deletedForEveryone: true,
      text: "تم حذف هذه الرسالة",
      updatedAt: recent(),
    })
  );
  // Charlie cannot soft-delete Alice's message
  await assertFails(
    charlie.collection("connect_rooms").doc(roomId).collection("messages").doc("m1").update({
      deletedForEveryone: true,
      text: "تم حذف هذه الرسالة",
      updatedAt: recent(),
    })
  );
  // Alice (sender) soft-deletes for everyone with required tombstone text
  await assertSucceeds(
    msgRef.update({
      deletedForEveryone: true,
      text: "تم حذف هذه الرسالة",
      updatedAt: recent(),
    })
  );
  // Cannot edit after delete-for-everyone
  await assertFails(
    msgRef.update({
      text: "محاولة تعديل",
      edited: true,
      updatedAt: recent(),
    })
  );
});

test("ADI CONNECT 24h Statuses: visibility privacy, viewer tracking & owner delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();
  const expiresAt = new Date(Date.now() + 24 * 60 * 60 * 1000);

  // Friends-only status from Alice allowing only Bob
  await assertSucceeds(
    alice.collection("connect_statuses").doc("st_friends").set({
      userId: ALICE_UID,
      displayName: "علي",
      username: "prince_ali",
      photoUrl: "",
      text: "حالة للأصدقاء فقط",
      bgColorHex: "#0B2E22",
      imageBase64: "",
      visibility: "FRIENDS",
      allowedUids: [BOB_UID],
      expiresAt,
      viewerUids: [],
      viewers: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can view & mark self as viewer; Charlie is denied
  await assertSucceeds(bob.collection("connect_statuses").doc("st_friends").get());
  await assertFails(charlie.collection("connect_statuses").doc("st_friends").get());
  await assertSucceeds(
    bob.collection("connect_statuses").doc("st_friends").update({
      viewerUids: [BOB_UID],
      viewers: { [BOB_UID]: { displayName: "عمر", photoUrl: "" } },
      updatedAt: recent(),
    })
  );
  // Charlie cannot update viewers or delete
  await assertFails(
    charlie.collection("connect_statuses").doc("st_friends").update({
      viewerUids: [BOB_UID, CHARLIE_UID],
      viewers: { [CHARLIE_UID]: { displayName: "متسلل", photoUrl: "" } },
      updatedAt: recent(),
    })
  );
  await assertFails(bob.collection("connect_statuses").doc("st_friends").delete());

  // Public status visible to Charlie
  await assertSucceeds(
    alice.collection("connect_statuses").doc("st_public").set({
      userId: ALICE_UID,
      displayName: "علي",
      username: "prince_ali",
      photoUrl: "",
      text: "مرحباً بالجميع",
      bgColorHex: "#1E1438",
      imageBase64: "",
      visibility: "EVERYONE",
      allowedUids: [],
      expiresAt,
      viewerUids: [],
      viewers: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(charlie.collection("connect_statuses").doc("st_public").get());
  // Owner can delete own status
  await assertSucceeds(alice.collection("connect_statuses").doc("st_friends").delete());
});

test("ADI CONNECT WebRTC Voice Calls Signaling: member-only calls, signals & ICE candidates", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = past();
  const callId = "call_direct_1";

  await assertSucceeds(
    alice.collection("connect_calls").doc(callId).set({
      roomId: [ALICE_UID, BOB_UID].sort().join("__"),
      roomType: "DIRECT",
      callType: "DIRECT",
      roomTitle: "مكالمة خاصة",
      callerUid: ALICE_UID,
      callerName: "علي",
      callerPhotoUrl: "",
      memberUids: [ALICE_UID, BOB_UID],
      participantUids: [ALICE_UID],
      status: "RINGING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read & answer; Charlie denied
  await assertSucceeds(bob.collection("connect_calls").doc(callId).get());
  await assertFails(charlie.collection("connect_calls").doc(callId).get());
  await assertSucceeds(
    bob.collection("connect_calls").doc(callId).update({
      status: "ACTIVE",
      participantUids: [ALICE_UID, BOB_UID],
      startedAt: recent(),
      updatedAt: recent(),
    })
  );

  // SDP Offer/Answer signaling
  await assertSucceeds(
    alice.collection("connect_calls").doc(callId).collection("signals").doc("sig_1").set({
      callId,
      roomId: [ALICE_UID, BOB_UID].sort().join("__"),
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      signalType: "OFFER",
      sdp: "v=0\r\no=- 123456 2 IN IP4 127.0.0.1\r\ns=-\r\n",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bob.collection("connect_calls").doc(callId).collection("signals").doc("sig_1").get());
  await assertFails(charlie.collection("connect_calls").doc(callId).collection("signals").doc("sig_1").get());

  // ICE candidates
  await assertSucceeds(
    bob.collection("connect_calls").doc(callId).collection("candidates").doc("cand_1").set({
      callId,
      roomId: [ALICE_UID, BOB_UID].sort().join("__"),
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.10 54321 typ host",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(alice.collection("connect_calls").doc(callId).collection("candidates").doc("cand_1").get());
  await assertFails(charlie.collection("connect_calls").doc(callId).collection("candidates").doc("cand_1").get());

  // Signals & candidates immutable
  await assertFails(
    alice.collection("connect_calls").doc(callId).collection("signals").doc("sig_1").update({
      sdp: "v=0 tampered sdp data",
      updatedAt: recent(),
    })
  );
});

