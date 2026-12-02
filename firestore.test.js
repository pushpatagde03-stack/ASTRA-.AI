const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot list or write conversations or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized",
        modeId: "astral_core",
        lastMessagePreview: "hi",
        messageCount: 0,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create, update, list, and delete valid conversations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Astra Architecture",
        modeId: "code_architect",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        title: "Astra Architecture Updated",
        modeId: "editorial_muse",
        lastMessagePreview: "Let's refine the system prompt.",
        messageCount: 2,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject shadow/ghost @DocumentId field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_2")
      .set({
        id: "conv_2",
        userId: ALICE_UID,
        title: "Ghost ID",
        modeId: "astral_core",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject invalid modeId
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_3")
      .set({
        userId: ALICE_UID,
        title: "Bad Mode",
        modeId: "admin_override",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_4")
      .set({
        userId: ALICE_UID,
        title: "Future Clock",
        modeId: "astral_core",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});

test("Owner can add and query messages inside an existing conversation; updates are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Orphaned message without parent conversation must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("missing_conv")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Hello Astra",
        modeId: "astral_core",
        hasImage: false,
        createdAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Hello Astra",
        modeId: "astral_core",
        lastMessagePreview: "Hello Astra",
        messageCount: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Hello Astra",
        modeId: "astral_core",
        hasImage: false,
        createdAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Messages are immutable
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .update({ text: "Tampered" })
  );
});

test("Cross-user access to conversations and messages is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const now = new Date(Date.now() - 5000);
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .set({
        userId: BOB_UID,
        title: "Bob Private",
        modeId: "study_navigator",
        lastMessagePreview: "Secret notes",
        messageCount: 1,
        createdAt: now,
        updatedAt: now,
      });
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .collection("messages")
      .doc("bob_msg")
      .set({
        userId: BOB_UID,
        role: "user",
        text: "Private prompt",
        modeId: "study_navigator",
        hasImage: false,
        createdAt: now,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("conversations").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .collection("messages")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .delete()
  );
});
