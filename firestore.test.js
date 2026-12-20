const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_manager_123";
const BOB_UID = "bob_manager_456";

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
      userId: ALICE_UID,
      name: "Ravi",
      role: "Mason",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Staff create, update (preserving createdAt), and delete succeed for owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("staff").doc("staff_1").set({
      userId: ALICE_UID,
      name: "Amit Kumar",
      role: "Site Engineer",
      phone: "9876543210",
      email: "amit@example.com",
      department: "Civil",
      hourlyRate: 250,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update mirrors StaffRepository.updateStaff()
  await assertSucceeds(
    aliceDb.collection("staff").doc("staff_1").update({
      name: "Amit K.",
      role: "Senior Engineer",
      phone: "9876543210",
      email: "amit@example.com",
      department: "Civil",
      hourlyRate: 300,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("staff").doc("staff_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject unexpected extra key
  await assertFails(
    aliceDb.collection("staff").doc("staff_2").set({
      id: "staff_2",
      userId: ALICE_UID,
      name: "Extra Field",
      role: "Helper",
      createdAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("staff").doc("staff_1").delete());
});

test("Attendance create and repeated updates with new server timestamp succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const firstWriteTime = new Date(Date.now() - 10000);
  const secondWriteTime = new Date(Date.now() - 2000);

  // First write (create) mirrors StaffRepository.saveAttendance()
  await assertSucceeds(
    aliceDb.collection("attendance").doc("staff_1_2026-12-19").set({
      staffId: "staff_1",
      staffName: "Amit Kumar",
      date: "2026-12-19",
      status: "Present",
      checkInTime: "09:00 AM",
      checkOutTime: "05:00 PM",
      notes: "",
      userId: ALICE_UID,
      timestamp: firstWriteTime,
      updatedAt: firstWriteTime,
    })
  );

  // Second write (update via set with NEW timestamp!) — previously failed with PERMISSION_DENIED
  await assertSucceeds(
    aliceDb.collection("attendance").doc("staff_1_2026-12-19").set({
      staffId: "staff_1",
      staffName: "Amit Kumar",
      date: "2026-12-19",
      status: "Late",
      checkInTime: "09:45 AM",
      checkOutTime: "05:00 PM",
      notes: "Traffic delay",
      userId: ALICE_UID,
      timestamp: secondWriteTime,
      updatedAt: secondWriteTime,
    })
  );

  // Reject changing immutable staffId or date
  await assertFails(
    aliceDb.collection("attendance").doc("staff_1_2026-12-19").set({
      staffId: "staff_OTHER",
      staffName: "Amit Kumar",
      date: "2026-12-19",
      status: "Absent",
      checkInTime: "09:00 AM",
      checkOutTime: "05:00 PM",
      notes: "",
      userId: ALICE_UID,
      timestamp: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid date format
  await assertFails(
    aliceDb.collection("attendance").doc("staff_1_bad_date").set({
      staffId: "staff_1",
      staffName: "Amit Kumar",
      date: "19-12-2026",
      status: "Present",
      checkInTime: "09:00 AM",
      checkOutTime: "05:00 PM",
      notes: "",
      userId: ALICE_UID,
      timestamp: firstWriteTime,
    })
  );
});

test("Cross-user isolation and filtered query alignment", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("staff").doc("bob_staff").set({
      userId: BOB_UID,
      name: "Bob Worker",
      role: "Helper",
      createdAt: new Date(Date.now() - 10000),
    });
    await db.collection("attendance").doc("bob_staff_2026-12-19").set({
      staffId: "bob_staff",
      staffName: "Bob Worker",
      date: "2026-12-19",
      status: "Present",
      userId: BOB_UID,
      timestamp: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Filtered queries match StaffRepository.observeStaff / observeAttendanceForDate
  await assertSucceeds(aliceDb.collection("staff").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(
    aliceDb
      .collection("attendance")
      .where("userId", "==", ALICE_UID)
      .where("date", "==", "2026-12-19")
      .get()
  );

  // Unfiltered queries & cross-user doc access denied
  await assertFails(aliceDb.collection("staff").get());
  await assertFails(aliceDb.collection("attendance").get());
  await assertFails(aliceDb.collection("staff").doc("bob_staff").get());
  await assertFails(aliceDb.collection("attendance").doc("bob_staff_2026-12-19").get());
});
