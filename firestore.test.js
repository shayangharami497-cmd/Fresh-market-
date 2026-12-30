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
const EVE_UID = "eve_789";
const FAMILY_ID = "family_harbor_01";
const INVITE_CODE = "K7M3P9Q2";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("familyInvites").doc(INVITE_CODE).get());
  await assertFails(
    unauthDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_1").set({
      familyId: FAMILY_ID,
      listName: "Weekly Market",
      name: "Salmon",
      quantity: "2 fillets",
      category: "SEAFOOD",
      checked: false,
      addedByUid: ALICE_UID,
      addedByName: "Alice",
      memberUids: [ALICE_UID],
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile: owner can create/update; cross-user denied; future timestamp denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Fisher",
      email: "alice@example.com",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeFamilyId: FAMILY_ID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Spoof" }));

  // Ghost field & future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      createdAt: future,
      updatedAt: future,
    })
  );
});

test("Family creation, exact-code invite lookup, non-listable invites, and member join", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  // Alice creates household
  await assertSucceeds(
    aliceDb.collection("families").doc(FAMILY_ID).set({
      name: "Harbor Kitchen",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice" },
      createdAt: past,
      updatedAt: past,
    })
  );

  // Alice creates exact-code invite doc
  await assertSucceeds(
    aliceDb.collection("familyInvites").doc(INVITE_CODE).set({
      familyId: FAMILY_ID,
      familyName: "Harbor Kitchen",
      ownerId: ALICE_UID,
      createdAt: past,
    })
  );

  // Listing invites must always be denied
  await assertFails(bobDb.collection("familyInvites").get());

  // Unfiltered family list must be denied
  await assertFails(bobDb.collection("families").get());

  // Bob can look up exact invite code
  await assertSucceeds(bobDb.collection("familyInvites").doc(INVITE_CODE).get());

  // Bob joins family using active invite code
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob can now query families where memberUids contains BOB_UID
  await assertSucceeds(
    bobDb.collection("families").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Eve cannot rename family or hijack ownerId
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  await assertFails(
    eveDb.collection("families").doc(FAMILY_ID).update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("families").doc(FAMILY_ID).update({
      name: "Bob Rename",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Grocery items: member CRUD, roster sync, query alignment, and outsider denial", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("families").doc(FAMILY_ID).set({
      name: "Harbor Kitchen",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  const itemRef = aliceDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_salmon");

  // Alice adds grocery item (no @DocumentId id field!)
  await assertSucceeds(
    itemRef.set({
      familyId: FAMILY_ID,
      listName: "Fish Counter",
      name: "Atlantic Salmon",
      quantity: "2 fillets",
      category: "SEAFOOD",
      checked: false,
      note: "skin-on",
      addedByUid: ALICE_UID,
      addedByName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject extra @DocumentId `id` field
  await assertFails(
    aliceDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_bad").set({
      id: "item_bad",
      familyId: FAMILY_ID,
      listName: "Weekly Market",
      name: "Lemons",
      quantity: "3",
      category: "PRODUCE",
      checked: false,
      addedByUid: ALICE_UID,
      addedByName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob checks off Alice's item in real time
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_salmon").update({
      checked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob's aligned list query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).collection("items")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("families").doc(FAMILY_ID).collection("items").get()
  );

  // Immutable createdAt cannot be overwritten
  await assertFails(
    bobDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_salmon").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Outsider Eve cannot read, unfiltered-list, update, or delete
  await assertFails(
    eveDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_salmon").get()
  );
  await assertFails(
    eveDb.collection("families").doc(FAMILY_ID).collection("items").get()
  );
  // Filtered outsider query satisfies list rule and returns 0 documents (zero leakage)
  const eveFiltered = await assertSucceeds(
    eveDb.collection("families").doc(FAMILY_ID).collection("items")
      .where("memberUids", "array-contains", EVE_UID)
      .get()
  );
  if (!eveFiltered.empty) {
    throw new Error("Expected empty result for outsider filtered query");
  }
  await assertFails(
    eveDb.collection("families").doc(FAMILY_ID).collection("items").doc("item_salmon").delete()
  );
});

test("Saved family recipes: member create/read/delete and outsider denial", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("families").doc(FAMILY_ID).set({
      name: "Harbor Kitchen",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("families").doc(FAMILY_ID).collection("recipes").doc("rec_1").set({
      familyId: FAMILY_ID,
      title: "Lemon Dill Skillet Salmon",
      summary: "Quick seared salmon with bright lemon butter and fresh dill.",
      prepTimeMinutes: 10,
      cookTimeMinutes: 15,
      servings: 4,
      difficulty: "Easy",
      matchedIngredients: ["Atlantic Salmon", "Lemons"],
      missingIngredients: ["Capers"],
      ingredients: ["2 salmon fillets", "1 lemon", "2 tbsp butter"],
      steps: ["Season fillets.", "Sear 4 min per side.", "Top with lemon butter."],
      savedByUid: ALICE_UID,
      savedByName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob can query family cookbook
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).collection("recipes")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Eve denied
  await assertFails(
    eveDb.collection("families").doc(FAMILY_ID).collection("recipes").doc("rec_1").get()
  );

  // Bob can delete saved recipe
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).collection("recipes").doc("rec_1").delete()
  );
});
