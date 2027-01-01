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
    unauthDb.collection("users").doc(ALICE_UID).collection("orders").get()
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
      themeAccent: "GOLD",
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

  // BusinessProfile singleton 'main' with new branding & policy fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("businessProfile").doc("main").set({
      ownerName: "أحمد فايز",
      businessName: "متجر فايز للإلكترونيات",
      businessDescription: "بيع وصيانة الأجهزة الذكية",
      servicesSummary: "صيانة فورية، توصيل سريع",
      pricingSummary: "تبدأ الأسعار من 50 ريال",
      workingHours: "9 صباحاً - 11 مساءً",
      purchaseTerms: "الدفع مقدم عبر الحسابات المعتمدة",
      warrantyPolicy: "ضمان شهر كامل ضد العيوب",
      fulfillmentDuration: "خلال 15 دقيقة",
      themeAccent: "GOLD",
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

test("Cross-user isolation prevents Bob from reading or modifying Alice's customers, WhatsApp config, or commerce data", async () => {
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
    await db.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").set({
      orderNumber: "ORD-1001",
      customerId: "966501112233",
      customerName: "عميل 1",
      customerPhone: "966501112233",
      serviceName: "ChatGPT Plus",
      buyPrice: 40,
      finalSellPrice: 65,
      profit: 25,
      status: "NEW",
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("whatsappConfig").doc("main").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("orders").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("receipts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("services").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customers").doc("966501112233").update({
      adminNotes: "hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("linkedDeviceAuth").doc("creds").get());
  await assertFails(aliceDb.collection("linkedSessionsIndex").doc(ALICE_UID).get());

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

test("Owner can manage Services, Subscriptions, PaymentMethods, Suppliers, Orders, Receipts, Staff, and AlertSettings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("services").doc("srv_1").set({
      name: "تصميم متجر إلكتروني",
      category: "برمجة وتصميم",
      description: "متجر متكامل مع بوابة دفع",
      buyPrice: 120,
      sellPrice: 200,
      minAllowedPrice: 170,
      profit: 80,
      executionTime: "3 أيام",
      warrantyDuration: "شهرين",
      warrantyTerms: "صيانة مجانية للأخطاء البرمجية",
      stockQty: 99,
      available: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subscriptions").doc("sub_1").set({
      name: "ChatGPT Plus",
      company: "OpenAI",
      planType: "حساب مشترك / خاص",
      duration: "شهر واحد",
      buyPrice: 12.5,
      sellPrice: 20,
      minAllowedPrice: 18,
      features: "GPT-4o + توليد صور",
      deliveryMethod: "تسليم فوري عبر واتساب",
      activationTime: "10 دقائق",
      warrantyDuration: "30 يوم",
      warrantyTerms: "ضمان كامل المدة",
      available: true,
      supplierInfo: "مورد النخبة",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentMethods").doc("pm_1").set({
      name: "ون كاش",
      methodType: "ONECASH",
      accountNumber: "777000111",
      beneficiaryName: "أحمد فايز",
      instructions: "أرسل صورة الإيصال بعد التحويل مباشرة",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("suppliers").doc("sup_1").set({
      name: "مورد النخبة الرقمي",
      contactInfo: "967770000111",
      servicesSummary: "اشتراكات ChatGPT و Canva",
      totalOrders: 5,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").set({
      orderNumber: "ORD-2027-01",
      customerId: "967771112233",
      customerName: "ياسر صالح",
      customerPhone: "967771112233",
      itemType: "SUBSCRIPTION",
      itemId: "sub_1",
      serviceName: "ChatGPT Plus",
      buyPrice: 12.5,
      finalSellPrice: 19,
      profit: 6.5,
      paymentMethodName: "ون كاش",
      status: "RECEIPT_RECEIVED",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "PAYMENT_CONFIRMED",
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rcpt_1").set({
      orderId: "ord_1",
      orderNumber: "ORD-2027-01",
      customerId: "967771112233",
      customerName: "ياسر صالح",
      customerPhone: "967771112233",
      amount: 19,
      expectedAmount: 19,
      transactionRef: "TXN-887766",
      txDate: "2027-01-01",
      beneficiaryName: "أحمد فايز",
      paymentMethodName: "ون كاش",
      duplicateFlag: false,
      verificationStatus: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid order status
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_2").set({
      orderNumber: "ORD-BAD",
      customerId: "967771112233",
      customerName: "ياسر",
      customerPhone: "967771112233",
      serviceName: "Test",
      buyPrice: 10,
      finalSellPrice: 20,
      profit: 10,
      status: "NOT_A_VALID_STATUS",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff").doc("stf_1").set({
      name: "محمد الموظف",
      roleTitle: "موظف مبيعات",
      active: true,
      canViewOrders: true,
      canReplyCustomers: true,
      canConfirmPayment: false,
      canDeliverOrders: true,
      canManageServices: false,
      canEditPrices: false,
      canViewProfits: false,
      canManageSettings: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alertSettings").doc("main").set({
      enabled: true,
      ringtoneName: "ALARM",
      volumePercent: 95,
      ringDurationSec: 120,
      pauseDurationSec: 60,
      repeatCount: 3,
      vibrationEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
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

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("complaints").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("complaints").doc("comp_1").delete()
  );
});
