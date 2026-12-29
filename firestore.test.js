const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user cannot read or write any workspace data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("knowledgeItems").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      assistantActive: true,
      whatsappConnected: false,
      totalCustomers: 0,
      totalMessagesReceived: 0,
      totalAutoReplies: 0,
      activeConversations: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and update WorkspaceProfile, BusinessProfile, and KnowledgeItems", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      ownerName: "أحمد فايز",
      email: "ahmed@example.com",
      assistantActive: false,
      whatsappConnected: false,
      totalCustomers: 0,
      totalMessagesReceived: 0,
      totalAutoReplies: 0,
      activeConversations: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      assistantActive: true,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // BusinessProfile singleton 'main'
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("businessProfile").doc("main").set({
      ownerName: "أحمد فايز",
      businessName: "متجر فايز للإلكترونيات",
      businessDescription: "بيع وصيانة الأجهزة الذكية",
      servicesSummary: "صيانة فورية، توصيل سريع",
      pricingSummary: "تبدأ الأسعار من 50 ريال",
      workingHours: "9 صباحاً - 11 مساءً",
      createdAt: created,
      updatedAt: created,
    })
  );

  // KnowledgeItem CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("knowledgeItems").doc("item_1").set({
      title: "سعر التوصيل",
      content: "التوصيل داخل المدينة مجاني للطلبات فوق 200 ريال",
      answer: "نعم، التوصيل مجاني فوق 200 ريال",
      category: "PRICES",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("knowledgeItems").get()
  );

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("knowledgeItems").doc("item_2").set({
      id: "item_2",
      title: "معلومة",
      content: "محتوى",
      category: "GENERAL",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation prevents Bob from reading or modifying Alice's customers, WhatsApp config, or logs", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("whatsappConfig").doc("main").set({
      phoneNumberId: "123456789",
      wabaId: "987654321",
      accessToken: "secret_token",
      connectionStatus: "CONNECTED",
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").set({
      phoneNumber: "966501112233",
      displayName: "عميل 1",
      status: "ACTIVE",
      aiPaused: false,
      needsHuman: false,
      messageCount: 1,
      autoReplyCount: 1,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("whatsappConfig").doc("main").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").update({
      adminNotes: "hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Server-only Baileys Signal keys & session index must remain inaccessible to clients
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("linkedDeviceAuth").doc("creds").get());
  await assertFails(aliceDb.collection("linkedSessionsIndex").doc(ALICE_UID).get());

  // Owner can save Linked Devices metadata cleanly inside whatsappConfig/main
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("whatsappConfig").doc("main").update({
      connectionMode: "LINKED_DEVICE",
      linkedPhoneNumber: "967771234567",
      linkedStatus: "PAIRING_PENDING",
      linkedPairingCode: "ABCD-1234",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage customers, isolated messages, assistant settings, and activity logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("assistantSettings").doc("main").set({
      autoReplyEnabled: true,
      replyStyle: "GULF_WARM",
      personaName: "مساعد فايز",
      replyLength: "MEDIUM",
      humanHandoffEnabled: true,
      supportArabicDialects: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").set({
      phoneNumber: "966501112233",
      displayName: "خالد العتيبي",
      status: "ACTIVE",
      aiPaused: false,
      needsHuman: false,
      lastMessage: "السلام عليكم بكم الشاشة؟",
      lastSenderType: "CUSTOMER",
      messageCount: 1,
      autoReplyCount: 0,
      firstContactAt: created,
      lastContactAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("966501112233")
      .collection("messages")
      .doc("msg_1")
      .set({
        customerId: "966501112233",
        direction: "INCOMING",
        senderType: "CUSTOMER",
        text: "السلام عليكم بكم الشاشة؟",
        deliveryStatus: "RECEIVED",
        createdAt: created,
      })
  );

  // Reject mismatched customerId inside message
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("966501112233")
      .collection("messages")
      .doc("msg_2")
      .set({
        customerId: "other_customer",
        direction: "INCOMING",
        senderType: "CUSTOMER",
        text: "محتال",
        deliveryStatus: "RECEIVED",
        createdAt: created,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityLogs").doc("log_1").set({
      eventType: "WHATSAPP_CONNECT",
      title: "تم التحقق من اتصال واتساب",
      details: "Connected via Graph API",
      status: "SUCCESS",
      createdAt: created,
    })
  );

  // Customer data deletion on request succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").collection("messages").doc("msg_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").delete()
  );
});

test("Owner can manage WhatsApp customer complaints while cross-user access and invalid updates are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_1").set({
      customerId: "967770123456",
      phoneNumber: "967770123456",
      customerName: "سالم باوزير",
      subject: "تأخر تسليم الطلب",
      messageText: "عندي شكوى الطلب متأخر يومين ولم يصلني",
      category: "DELIVERY",
      priority: "HIGH",
      status: "OPEN",
      source: "WHATSAPP",
      resolutionNote: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_1").update({
      status: "RESOLVED",
      resolutionNote: "تم التواصل مع المندوب وتسليم الطلب",
      updatedAt: updated,
    })
  );

  // Reject cross-user read/write
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("complaints").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_1").update({
      status: "RESOLVED",
      updatedAt: updated,
    })
  );

  // Reject invalid status
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_2").set({
      customerId: "967770123456",
      phoneNumber: "967770123456",
      customerName: "سالم",
      subject: "شكوى",
      messageText: "شكوى",
      category: "OTHER",
      priority: "HIGH",
      status: "INVALID_STATUS",
      source: "WHATSAPP",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_1").delete()
  );
});

