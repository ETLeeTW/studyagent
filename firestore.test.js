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

function sampleTask(userId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId,
    title: "作業一：資料結構",
    courseName: "資料結構",
    categoryKey: "HOMEWORK",
    priority: "HIGH",
    notes: "[ ] 完成第一題",
    startTimeMillis: Date.now() - 3600000,
    dueTimeMillis: Date.now() + 86400000,
    completed: false,
    syncEnabled: true,
    reminderMinutesBefore: 30,
    recurrenceRule: "NONE",
    estimatedPomodoros: 2,
    deleted: false,
    updatedAtMillis: Date.now() - 5000,
    updatedByDeviceId: "device_android_1",
    updatedByDeviceName: "Android 手機",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any user sync collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/tasks/task_1`).set(sampleTask(ALICE_UID))
  );
  await assertFails(db.doc(`users/${ALICE_UID}/state/settings`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/state/activePomodoro`).get());
});

test("Cross-user access is strictly denied across tasks, courses, and state", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${BOB_UID}/tasks/task_b`).set(sampleTask(BOB_UID));
  });
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/tasks/task_b`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tasks`).get());
  await assertFails(
    aliceDb.doc(`users/${BOB_UID}/tasks/task_b`).update({ completed: true })
  );
  await assertFails(aliceDb.doc(`users/${BOB_UID}/tasks/task_b`).delete());
});

test("Owner can create, list, delta-query, partially update, and delete tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task-uuid-1`).set(sampleTask(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/tasks`)
      .where("updatedAtMillis", ">", 0)
      .get()
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task-uuid-1`).update({
      title: "作業一：已修訂",
      completed: true,
      updatedAtMillis: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task-uuid-1`).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject ghost field / @DocumentId 'id'
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/tasks/task-uuid-2`)
      .set(sampleTask(ALICE_UID, { id: "task-uuid-2" }))
  );
  // Reject invalid priority enum
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/tasks/task-uuid-3`)
      .set(sampleTask(ALICE_UID, { priority: "URGENT" }))
  );
  // Reject future timestamp
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/tasks/task-uuid-4`)
      .set(sampleTask(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) }))
  );
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/tasks/task-uuid-1`).delete());
});

test("Owner can manage courses, categories, templates, sessions, distractions, and state docs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/categories/cat_HOMEWORK`).set({
      userId: ALICE_UID,
      categoryKey: "HOMEWORK",
      name: "作業",
      colorHex: 0xff1b4965,
      sortOrder: 0,
      systemFallback: false,
      createdAtMillis: Date.now() - 5000,
      deleted: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/courses/course-1`).set({
      userId: ALICE_UID,
      courseName: "演算法",
      semester: "114-2",
      dayOfWeek: 2,
      startMinuteOfDay: 540,
      endMinuteOfDay: 660,
      classroom: "資電201",
      instructor: "王教授",
      colorIndex: 1,
      createdAtMillis: Date.now() - 5000,
      credits: 3.0,
      absenceCount: 1,
      maxAbsenceLimit: 3,
      targetScore: "A+",
      deleted: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/templates/tpl_BUILTIN_WEEKLY_HOMEWORK`).set({
      userId: ALICE_UID,
      templateKey: "BUILTIN_WEEKLY_HOMEWORK",
      name: "每週作業",
      description: "說明",
      defaultTitle: "作業繳交",
      categoryKey: "HOMEWORK",
      priority: "HIGH",
      recurrenceRule: "WEEKLY",
      estimatedPomodoros: 2,
      defaultDurationMinutes: 90,
      notes: "",
      builtIn: true,
      createdAtMillis: Date.now() - 5000,
      deleted: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/pomodoroSessions/sess-1`).set({
      userId: ALICE_UID,
      mode: "FOCUS",
      durationMinutes: 25,
      actualElapsedSeconds: 1500,
      deviationSeconds: 0,
      completedAtMillis: Date.now() - 3000,
      dateKey: "2026-12-28",
      deleted: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/distractionLogs/dist-1`).set({
      userId: ALICE_UID,
      timestampMillis: Date.now() - 3000,
      dateKey: "2026-12-28",
      hourOfDay: 14,
      reason: "PHONE",
      note: "看訊息",
      deleted: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/state/settings`).set({
      userId: ALICE_UID,
      conflictStrategy: "LATEST_WINS",
      pomodoroFocusMinutes: 25,
      pomodoroShortBreakMinutes: 5,
      pomodoroLongBreakMinutes: 15,
      dailyFocusGoalMinutes: 90,
      weeklyFocusGoalMinutes: 450,
      savedSemesters: ["114-2"],
      themeMode: "SYSTEM",
      themePalette: "OCEAN",
      dynamicColorEnabled: true,
      pomodoroAutoLongBreakCycle: true,
      pomodoroSessionsBeforeLongBreak: 4,
      pomodoroWhiteNoiseMode: "OFF",
      pomodoroWhiteNoiseVolume: 0.28,
      pomodoroDndReminderEnabled: false,
      hasCompletedOnboarding: true,
      pomodoroKeepScreenOn: true,
      pomodoroStrictFocusEnabled: false,
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/state/activePomodoro`).set({
      userId: ALICE_UID,
      status: "RUNNING",
      mode: "FOCUS",
      targetEpochMillis: Date.now() + 1500000,
      remainingSeconds: 1500,
      totalSeconds: 1500,
      elapsedSeconds: 0,
      overtime: false,
      ended: false,
      boundTaskTitle: "作業一",
      updatedAtMillis: Date.now() - 3000,
      updatedByDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );
});
