const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const MANAGER_UID = "manager_123";
const OTHER_MANAGER_UID = "other_manager_999";
const STAFF_UID = "staff_amit_456";
const STAFF_EMAIL = "amit@example.com";
const OTHER_STAFF_UID = "staff_ravi_789";
const OTHER_STAFF_EMAIL = "ravi@example.com";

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

test("Unauthenticated users cannot read or write staff or attendance", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("staff").get());
  await assertFails(unauthDb.collection("attendance").get());
  await assertFails(
    unauthDb.collection("staff").doc("s1").set({
      userId: MANAGER_UID,
      name: "Ravi",
      role: "Mason",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Manager create, update (preserving createdAt), and delete succeed", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: "mgr@example.com", email_verified: true }).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    managerDb.collection("staff").doc("staff_1").set({
      userId: MANAGER_UID,
      name: "Amit Kumar",
      role: "Site Engineer",
      phone: "9876543210",
      email: STAFF_EMAIL,
      department: "Civil",
      hourlyRate: 250,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    managerDb.collection("staff").doc("staff_1").update({
      name: "Amit K.",
      role: "Senior Engineer",
      phone: "9876543210",
      email: STAFF_EMAIL,
      department: "Civil",
      hourlyRate: 300,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    managerDb.collection("staff").doc("staff_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(managerDb.collection("staff").doc("staff_1").delete());
});

test("Manager attendance create and repeated updates with staffEmail succeed", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: "mgr@example.com", email_verified: true }).firestore();
  const firstTime = new Date(Date.now() - 10000);
  const secondTime = new Date(Date.now() - 2000);

  await assertSucceeds(
    managerDb.collection("attendance").doc("staff_1_2026-12-22").set({
      staffId: "staff_1",
      staffName: "Amit Kumar",
      staffEmail: STAFF_EMAIL,
      date: "2026-12-22",
      status: "Present",
      checkInTime: "09:00 AM",
      checkOutTime: "05:00 PM",
      notes: "",
      userId: MANAGER_UID,
      timestamp: firstTime,
      updatedAt: firstTime,
    })
  );

  await assertSucceeds(
    managerDb.collection("attendance").doc("staff_1_2026-12-22").set({
      staffId: "staff_1",
      staffName: "Amit Kumar",
      staffEmail: STAFF_EMAIL,
      date: "2026-12-22",
      status: "Late",
      checkInTime: "09:45 AM",
      checkOutTime: "05:00 PM",
      notes: "Traffic delay",
      userId: MANAGER_UID,
      timestamp: secondTime,
      updatedAt: secondTime,
    })
  );

  // Manager list queries work for both single-date and full-month userId queries
  await assertSucceeds(
    managerDb.collection("attendance").where("userId", "==", MANAGER_UID).where("date", "==", "2026-12-22").get()
  );
  await assertSucceeds(
    managerDb.collection("attendance").where("userId", "==", MANAGER_UID).get()
  );
});

test("Verified staff can READ ONLY their own profile and attendance (no writes, no others)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 10000);
    await db.collection("staff").doc("staff_amit").set({
      userId: MANAGER_UID,
      name: "Amit Kumar",
      role: "Site Engineer",
      email: STAFF_EMAIL,
      department: "Civil",
      createdAt: ts,
    });
    await db.collection("staff").doc("staff_ravi").set({
      userId: MANAGER_UID,
      name: "Ravi Verma",
      role: "Mason",
      email: OTHER_STAFF_EMAIL,
      department: "Civil",
      createdAt: ts,
    });
    await db.collection("attendance").doc("staff_amit_2026-12-22").set({
      staffId: "staff_amit",
      staffName: "Amit Kumar",
      staffEmail: STAFF_EMAIL,
      date: "2026-12-22",
      status: "Present",
      checkInTime: "09:00 AM",
      checkOutTime: "05:00 PM",
      notes: "On time",
      userId: MANAGER_UID,
      timestamp: ts,
    });
    await db.collection("attendance").doc("staff_ravi_2026-12-22").set({
      staffId: "staff_ravi",
      staffName: "Ravi Verma",
      staffEmail: OTHER_STAFF_EMAIL,
      date: "2026-12-22",
      status: "Absent",
      userId: MANAGER_UID,
      timestamp: ts,
    });
  });

  // Verified Amit can read his own profile & attendance via exact email query (case-insensitive token)
  const amitDb = testEnv.authenticatedContext(STAFF_UID, { email: "Amit@Example.com", email_verified: true }).firestore();
  await assertSucceeds(amitDb.collection("staff").where("email", "==", STAFF_EMAIL).get());
  await assertSucceeds(amitDb.collection("attendance").where("staffEmail", "==", STAFF_EMAIL).get());
  await assertSucceeds(amitDb.collection("attendance").doc("staff_amit_2026-12-22").get());

  // Amit CANNOT read Ravi's profile or attendance, nor run unfiltered list queries
  await assertFails(amitDb.collection("staff").doc("staff_ravi").get());
  await assertFails(amitDb.collection("attendance").doc("staff_ravi_2026-12-22").get());
  await assertFails(amitDb.collection("attendance").where("staffEmail", "==", OTHER_STAFF_EMAIL).get());
  await assertFails(amitDb.collection("attendance").get());
  await assertFails(amitDb.collection("staff").get());

  // Amit CANNOT modify or delete his own attendance or profile
  await assertFails(amitDb.collection("attendance").doc("staff_amit_2026-12-22").update({ status: "Present" }));
  await assertFails(amitDb.collection("attendance").doc("staff_amit_2026-12-22").delete());
  await assertFails(amitDb.collection("staff").doc("staff_amit").update({ role: "Boss" }));
  await assertFails(amitDb.collection("staff").doc("staff_amit").delete());

  // Spoofed UNVERIFIED email MUST be denied!
  const spoofDb = testEnv.authenticatedContext(OTHER_STAFF_UID, { email: STAFF_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("staff").where("email", "==", STAFF_EMAIL).get());
  await assertFails(spoofDb.collection("attendance").where("staffEmail", "==", STAFF_EMAIL).get());
  await assertFails(spoofDb.collection("attendance").doc("staff_amit_2026-12-22").get());

  // Another manager cannot read Amit's records
  const otherMgrDb = testEnv.authenticatedContext(OTHER_MANAGER_UID, { email: "other@example.com", email_verified: true }).firestore();
  await assertFails(otherMgrDb.collection("staff").doc("staff_amit").get());
  await assertFails(otherMgrDb.collection("attendance").doc("staff_amit_2026-12-22").get());
});

