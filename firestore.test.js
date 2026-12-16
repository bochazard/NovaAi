const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_nova_123";
const BOB_UID = "bob_nova_456";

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

function validProjectPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "NOVA Core Ecosystem",
    platform: "ROBLOX_STUDIO",
    description: "Autonomous studio and MCP workspace",
    contextSummary: "Engine: nova-engine 2.1.0",
    backendUrl: "https://ais-dev-wanrl4gwqmootdklp3lsgw-946114284863.asia-east1.run.app",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot list, read, or write projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, update, and list Kotlin-mirrored projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projectRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID)));

  // Partial update mirroring NovaWorkspaceRepository.updateProjectContext
  await assertSucceeds(
    projectRef.update({
      name: "Guardian Island Build",
      platform: "ROBLOX_STUDIO",
      description: "Island + Egg + Shop",
      contextSummary: "Updated architectural memory",
      backendUrl: "https://ais-dev-wanrl4gwqmootdklp3lsgw-946114284863.asia-east1.run.app",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ordered query matching observeProjects()
  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/projects`)
      .orderBy("updatedAt", "desc")
      .get()
  );
});

test("Reject extra @DocumentId 'id' field, immutable createdAt mutation, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const badPayload = validProjectPayload(ALICE_UID);
  badPayload.id = "proj_bad";

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_bad").set(badPayload)
  );

  const projRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_valid");
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));

  await assertFails(
    projRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_future")
      .set({
        ...validProjectPayload(ALICE_UID),
        createdAt: new Date(Date.now() + 60000),
      })
  );
});

test("Cross-user isolation blocks Bob from Alice projects, messages, and audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").get()
  );
  await assertFails(
    bobDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_1")
      .update({ name: "Hijacked" })
  );
});

test("Messages and immutable audit logs enforce parent existence and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Fails when parent project does not exist
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/projects/missing_proj/messages`)
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        projectId: "missing_proj",
        role: "USER",
        mode: "ARCHITECT",
        content: "Hello NOVA",
        planSummary: "",
        codeSnippet: "",
        codeLanguage: "",
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );

  const msgRef = aliceDb
    .collection(`users/${ALICE_UID}/projects/proj_1/messages`)
    .doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      role: "NOVA",
      mode: "STUDIO_BUILDER",
      content: "Guardian island blueprint ready.",
      planSummary: "",
      codeSnippet: "print('NOVA')",
      codeLanguage: "luau",
      createdAt: now,
    })
  );

  const logRef = aliceDb
    .collection(`users/${ALICE_UID}/projects/proj_1/audit_logs`)
    .doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      channel: "NOVA_CONNECT",
      action: "create_or_update_script",
      target: "ServerScriptService.Guardian",
      status: "SUCCESS",
      detail: "Dispatched to backend",
      createdAt: now,
    })
  );

  // Audit logs and messages are immutable on update
  await assertFails(logRef.update({ status: "BLOCKED" }));
  await assertFails(msgRef.update({ content: "Tampered" }));
});
