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

test("Unauthenticated users cannot read or write any ADI OS collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("personal_tasks").get());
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

  // Reject ghost field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: recent(),
    })
  );

  // Allow valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      codename: "EMERALD-7",
      themeAccent: "VIOLET",
      updatedAt: recent(),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      codename: "FUTURE",
      updatedAt: future(),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: recent(),
      updatedAt: recent(),
    })
  );

  // Cross-user isolation
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: recent(),
    })
  );
});

test("PersonalTask: create, list, toggle done, delete, cross-user denial", async () => {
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

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("personal_tasks").get());
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t1").update({
      done: true,
      updatedAt: recent(),
    })
  );

  // Reject invalid priority enum
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t2").set({
      userId: ALICE_UID,
      title: "Bad",
      notes: "",
      priority: "CRITICAL",
      done: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId id key in body
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t3").set({
      id: "t3",
      userId: ALICE_UID,
      title: "Bad id",
      notes: "",
      priority: "LOW",
      done: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bob.collection("users").doc(ALICE_UID).collection("personal_tasks").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t1").delete());
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("personal_tasks").doc("t1").delete());
});

test("VaultItem, CreativeEntry, MediaItem, SecretLog, Notification isolation and bounds", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = past();

  // Vault
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("vault_items").doc("v1").set({
      userId: ALICE_UID,
      title: "مفتاح الفكرة",
      category: "NOTE",
      content: "محتوى خاص ومشفر منطقياً للمستخدم فقط",
      tag: "فكرة",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("vault_items").get());

  // Creative
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("creative_entries").doc("c1").set({
      userId: ALICE_UID,
      prompt: "صمم مفهوماً سينمائياً",
      output: "فكرة مشروع مستقبلي مبتكر",
      mode: "IDEA",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Media
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("media_items").doc("m1").set({
      userId: ALICE_UID,
      title: "مشهد ليلي",
      mediaType: "IMAGE",
      uriString: "content://media/picker/0/item/1",
      caption: "لقطة تجريبية",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Secret logs are immutable (no update)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("secret_logs").doc("s1").set({
      userId: ALICE_UID,
      command: "SHA256 ADI",
      response: "abcdef123456",
      experimentType: "CIPHER",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("secret_logs").doc("s1").update({
      response: "tampered",
      updatedAt: recent(),
    })
  );

  // Notification read toggle only
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").set({
      userId: ALICE_UID,
      title: "مرحباً",
      message: "تم تفعيل جلستك بنجاح",
      category: "SYSTEM",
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
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").update({
      title: "Changed",
      updatedAt: recent(),
    })
  );
});
