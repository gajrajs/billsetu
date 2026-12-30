const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user blocked from all ERP collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/godowns`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/staff`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/auditLogs`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/transactions`).get());
});

test("Owner can CRUD GST transactions, godowns, staff, and create immutable audit logs", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/parties/party_1`).set({
      userId: ALICE_UID,
      name: "Sharma Traders",
      nameLower: "sharma traders",
      partyType: "SUPPLIER",
      gstin: "27AABCU9603R1ZM",
      msmeRegistered: true,
      balance: -10000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/items/item_1`).set({
      userId: ALICE_UID,
      name: "Keyboard",
      nameLower: "keyboard",
      unit: "pcs",
      hsnCode: "8471",
      gstRate: 18,
      mrp: 650,
      salePrice: 500,
      purchasePrice: 350,
      stockQty: 20,
      lowStockAlert: 5,
      batchNo: "B-2026-01",
      expiryDate: "2027-06-30",
      godownId: "gd_1",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/transactions/tx_gst`).set({
      userId: ALICE_UID,
      txType: "SALE",
      docType: "INVOICE",
      invoiceNo: "INV-1001",
      partyId: "party_1",
      partyName: "Sharma Traders",
      partyGstin: "27AABCU9603R1ZM",
      itemId: "item_1",
      itemName: "Keyboard",
      hsnCode: "8471",
      quantity: 10,
      rate: 500,
      unit: "pcs",
      gstRate: 18,
      cgst: 450,
      sgst: 450,
      igst: 0,
      interState: false,
      totalAmount: 5900,
      paymentMode: "UPI",
      txDate: "2026-12-27",
      source: "OCR_AI",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/godowns/gd_1`).set({
      userId: ALICE_UID,
      name: "Main Warehouse",
      location: "Andheri East",
      managerName: "Vikas",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/staff/st_1`).set({
      userId: ALICE_UID,
      name: "Raju Verma",
      roleTitle: "Billing Operator",
      monthlySalary: 18000,
      daysPresent: 25,
      workingDays: 26,
      phone: "9876543210",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/staff/st_1`).update({
      daysPresent: 26,
      updatedAt: updated,
    })
  );

  // Audit log create succeeds, update/delete MUST fail (immutable!)
  await assertSucceeds(
    db.doc(`users/${ALICE_UID}/auditLogs/log_1`).set({
      userId: ALICE_UID,
      action: "CREATE",
      entityType: "INVOICE",
      entityName: "INV-1001",
      details: "Saved OCR purchase invoice",
      actorRole: "OWNER",
      createdAt: created,
    })
  );
  await assertFails(
    db.doc(`users/${ALICE_UID}/auditLogs/log_1`).update({
      details: "Tampered",
    })
  );
  await assertFails(db.doc(`users/${ALICE_UID}/auditLogs/log_1`).delete());
});

test("Cross-user isolation blocks Bob from Alice's godowns, staff, and audit logs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 4000);
    await ctx.firestore().doc(`users/${ALICE_UID}/godowns/gd_1`).set({
      userId: ALICE_UID,
      name: "Secret Godown",
      createdAt: past,
      updatedAt: past,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/godowns`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/godowns/gd_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/auditLogs`).get());
});
