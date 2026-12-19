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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSalePayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 10000);
  return {
    userId: uid,
    monthKey: "2026-12",
    date: "2026-12-05",
    billNo: "RS/26-27/188",
    buyerName: "Darjeeling Tea House",
    qtyKg: 38,
    rate: 360,
    taxableAmount: 13680.0,
    cgstAmount: 342.0,
    sgstAmount: 342.0,
    totalAmount: 14364.0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validProfilePayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 10000);
  return {
    userId: uid,
    businessName: "Kanchenjunga Tea Traders",
    gstin: "19ABCDE1234F1Z5",
    address: "Kurseong, Darjeeling",
    defaultRate: 200.0,
    billPrefix: "RS/26-27/",
    hsnCode: "0902",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write profiles or sales", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sales").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").set(validSalePayload(ALICE_UID))
  );
});

test("Authenticated owner can create, read, update, query, and delete own sale entries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const salesRef = aliceDb.collection("users").doc(ALICE_UID).collection("sales");

  // Query on empty subcollection must succeed
  await assertSucceeds(salesRef.where("monthKey", "==", "2026-12").get());

  // Create sale matching Kotlin payload (no @DocumentId id field)
  await assertSucceeds(salesRef.doc("sale_1").set(validSalePayload(ALICE_UID)));

  // Create sale without optional buyerName
  const withoutBuyer = validSalePayload(ALICE_UID, { billNo: "TL-002" });
  delete withoutBuyer.buyerName;
  await assertSucceeds(salesRef.doc("sale_2").set(withoutBuyer));

  // Query by monthKey
  await assertSucceeds(salesRef.where("monthKey", "==", "2026-12").get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    salesRef.doc("sale_1").update({
      qtyKg: 130.0,
      rate: 250.0,
      taxableAmount: 32500.0,
      cgstAmount: 812.5,
      sgstAmount: 812.5,
      totalAmount: 34125.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete own sale
  await assertSucceeds(salesRef.doc("sale_2").delete());
});

test("Rejects invalid sale payloads, ghost fields, future timestamps, and mismatched monthKey", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const salesRef = aliceDb.collection("users").doc(ALICE_UID).collection("sales");

  // Ghost @DocumentId id field
  await assertFails(salesRef.doc("bad_1").set(validSalePayload(ALICE_UID, { id: "bad_1" })));

  // Ghost unauthorized field
  await assertFails(salesRef.doc("bad_2").set(validSalePayload(ALICE_UID, { isVerified: true })));

  // Date does not match monthKey
  await assertFails(salesRef.doc("bad_3").set(validSalePayload(ALICE_UID, { monthKey: "2026-11", date: "2026-12-05" })));

  // Negative/zero qty or rate
  await assertFails(salesRef.doc("bad_4").set(validSalePayload(ALICE_UID, { qtyKg: 0 })));
  await assertFails(salesRef.doc("bad_5").set(validSalePayload(ALICE_UID, { rate: -10 })));

  // Future timestamp
  await assertFails(
    salesRef.doc("bad_6").set(validSalePayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Spoofed userId
  await assertFails(salesRef.doc("bad_7").set(validSalePayload(BOB_UID)));

  // Immutable createdAt mutation on update
  await assertSucceeds(salesRef.doc("good_1").set(validSalePayload(ALICE_UID)));
  await assertFails(
    salesRef.doc("good_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks reading, listing, updating, or deleting another seller's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("sales").doc("bob_sale").set(validSalePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("sales").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("sales").doc("bob_sale").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("sales").doc("bob_sale").update({ billNo: "HIJACK" })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("sales").doc("bob_sale").delete()
  );
});

test("Seller profile create and partial update succeed for owner only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(
    profileRef.update({
      businessName: "Updated Tea Estate",
      defaultRate: 265.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    profileRef.update({
      gstin: "1234567890123456", // > 15 chars
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
