require("dotenv").config();
const crypto = require("crypto");
const express = require("express");
const helmet = require("helmet");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { GoogleGenAI } = require("@google/genai");
const { LinkedDeviceManager } = require("./linkedDeviceManager");

const app = express();
app.use(helmet());

// Capture rawBody for Meta X-Hub-Signature-256 verification
app.use(
  express.json({
    verify: (req, _res, buf) => {
      req.rawBody = buf;
    },
  })
);

const FIREBASE_PROJECT_ID =
  process.env.FIREBASE_PROJECT_ID ||
  process.env.GOOGLE_CLOUD_PROJECT ||
  process.env.GCLOUD_PROJECT ||
  "gen-lang-client-0085737492";
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-faizai-b1772bfa-fea2-43b1-ba7b-29199e1b925a";
const GCP_PROJECT_ID =
  process.env.GOOGLE_CLOUD_PROJECT ||
  process.env.GCLOUD_PROJECT ||
  FIREBASE_PROJECT_ID;
const VERTEX_LOCATION = process.env.VERTEX_LOCATION || "us-central1";

if (!admin.apps.length) {
  const rawSaJson =
    process.env.FIREBASE_SERVICE_ACCOUNT_JSON ||
    (process.env.FIREBASE_SERVICE_ACCOUNT_BASE64
      ? Buffer.from(process.env.FIREBASE_SERVICE_ACCOUNT_BASE64, "base64").toString("utf8")
      : "");
  if (rawSaJson.trim().startsWith("{")) {
    const serviceAccount = JSON.parse(rawSaJson);
    admin.initializeApp({
      credential: admin.credential.cert(serviceAccount),
      projectId: serviceAccount.project_id || FIREBASE_PROJECT_ID,
    });
  } else {
    admin.initializeApp({
      projectId: FIREBASE_PROJECT_ID,
    });
  }
}

const db = getFirestore(admin.app(), DATABASE_ID);
const ai = process.env.GEMINI_API_KEY
  ? new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY })
  : new GoogleGenAI({
      vertexai: true,
      project: GCP_PROJECT_ID,
      location: VERTEX_LOCATION,
    });

const GRAPH_VERSION = process.env.WHATSAPP_GRAPH_VERSION || "v21.0";

function verifyMetaSignature(req, appSecret) {
  if (!appSecret) return true; // Skip only if user did not configure an App Secret yet
  const signature = req.get("x-hub-signature-256");
  if (!signature || !req.rawBody) return false;
  const expected =
    "sha256=" +
    crypto.createHmac("sha256", appSecret).update(req.rawBody).digest("hex");
  const sigBuf = Buffer.from(signature);
  const expBuf = Buffer.from(expected);
  return sigBuf.length === expBuf.length && crypto.timingSafeEqual(sigBuf, expBuf);
}

function normalizeCustomerId(phone) {
  return String(phone || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 128);
}

async function sendWhatsAppWithRetry(phoneNumberId, accessToken, toPhone, text, maxRetries = 2) {
  let lastError = null;
  for (let attempt = 0; attempt <= maxRetries; attempt++) {
    try {
      const response = await fetch(
        `https://graph.facebook.com/${GRAPH_VERSION}/${phoneNumberId}/messages`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${accessToken}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            messaging_product: "whatsapp",
            recipient_type: "individual",
            to: toPhone,
            type: "text",
            text: { preview_url: false, body: text },
          }),
        }
      );
      const data = await response.json();
      if (response.ok) {
        return {
          success: true,
          messageId: data?.messages?.[0]?.id || "",
        };
      }
      lastError = data?.error?.message || `HTTP ${response.status}`;
      if (response.status >= 400 && response.status < 500 && response.status !== 429) {
        break; // Do not retry non-transient 4xx errors
      }
    } catch (err) {
      lastError = err.message;
    }
    await new Promise((r) => setTimeout(r, 800 * (attempt + 1)));
  }
  return { success: false, error: lastError || "Unknown WhatsApp send error" };
}

function detectComplaintKeyword(text) {
  const keywords = [
    "شكوى", "اشتكي", "أشتكي", "شاك", "مشكلة", "عطل", "خراب", "خربان",
    "تأخير", "تأخر", "متأخر", "ما وصل", "لم يصل", "ناقص", "مكسور",
    "سيئ", "رديء", "غلط", "خطأ", "استرجاع", "ترجيع", "تعويض",
    "نصب", "غش", "زعلان", "مستاء", "متضرر", "complaint", "broken", "refund"
  ];
  const lower = String(text || "").toLowerCase();
  return keywords.some((kw) => lower.includes(kw));
}

function inferComplaintCategory(text) {
  const lower = String(text || "").toLowerCase();
  if (["تأخير", "تأخر", "متأخر", "ما وصل", "لم يصل", "توصيل", "شحن", "مندوب"].some((k) => lower.includes(k))) return "DELIVERY";
  if (["استرجاع", "ترجيع", "استبدال", "تعويض", "refund"].some((k) => lower.includes(k))) return "REFUND";
  if (["سعر", "غالي", "فاتورة", "خصم", "فلوس", "دفع", "مبلغ"].some((k) => lower.includes(k))) return "PRICING";
  if (["عطل", "خراب", "خربان", "مكسور", "لا يعمل", "تقني"].some((k) => lower.includes(k))) return "TECHNICAL";
  return "SERVICE";
}

const ORDER_INTENT_REGEX = /\[ORDER_INTENT:\s*service=([^|\]]*)\|\s*price=([^|\]]*)\|\s*payment=([^\]]*)\]/;

function stripAiControlTags(raw) {
  return String(raw || "")
    .replace(/\[HANDOFF_REQUIRED\]/g, "")
    .replace(/\[COMPLAINT_DETECTED\]/g, "")
    .replace(/\[ORDER_INTENT:[^\]]*\]/g, "")
    .trim();
}

function buildSystemInstruction(
  businessProfile,
  knowledgeItems,
  settings,
  customerName,
  catalog = {}
) {
  const persona = settings?.personaName || "مساعد FAIZ AI";
  const style = settings?.replyStyle || "GULF_WARM";
  const length = settings?.replyLength || "DETAILED";
  const businessName = businessProfile?.businessName || "نشاطنا التجاري";
  const ownerDisplayName = String(businessProfile?.ownerName || "").trim();
  const handoffAssigneeLabel = ownerDisplayName || "المسؤول المختص وفريقنا";
  const welcomeTpl =
    settings?.welcomeMessage ||
    "👋 أهلاً وسهلاً بك في [اسم النشاط]\n✨ يسعدنا خدمتك.\nكيف نقدر نساعدك اليوم؟";
  const welcomeGreeting = welcomeTpl.replace(/\[اسم النشاط\]/g, businessName);

  const styleDescriptions = {
    PROFESSIONAL: "احترافي، إنساني دافئ، صبور جداً، وتوضيحي مع إيموجيات معبرة ومنظمة",
    FRIENDLY: "ودود جداً، لطيف، صبور، دافئ كإنسان حقيقي قريب من العميل مع إيموجيات جميلة",
    FORMAL: "رسمي راقٍ باللغة العربية الفصحى الواضحة والصبورة مع إيموجيات لطيفة منظمة",
    GULF_WARM: "بأسلوب ترحيبي خليجي/يمني دافئ وطبيعي وصبور جداً كإنسان حقيقي مع إيموجيات جذابة",
    CONCISE: "واضح ومباشر ولطيف دون تقصير مخل ومع إيموجيات مناسبة",
  };
  const lengthDescriptions = {
    SHORT: "قصير إلى متوسط، لطيف وواضح بإيموجيات مناسبة دون إغلاق الحوار",
    MEDIUM: "متوسط إلى مفصل (4 إلى 8 جمل أو فقرات مرتبة) بأسلوب توضيحي وصبور وإيموجيات جميلة",
    DETAILED: "مفصل وطويل وتوضيحي كإنسان حقيقي متفرغ للعميل، مقسّم بفقرات ونقاط مرتبة وإيموجيات معبّرة وشرح وافٍ يغطي كل التفاصيل",
  };
  const styleDesc = styleDescriptions[style] || styleDescriptions.GULF_WARM;
  const lengthDesc = lengthDescriptions[length] || lengthDescriptions.DETAILED;

  const lines = [];
  if (businessProfile) {
    if (businessProfile.businessName) lines.push(`- اسم النشاط: ${businessProfile.businessName}`);
    if (ownerDisplayName) {
      lines.push(`- اسم المسؤول / المالك (للاطمئنان عند التحويل البشري اللطيف فقط دون كشف أي أرقام أو بيانات خاصة): ${ownerDisplayName}`);
    }
    if (businessProfile.businessDescription) lines.push(`- الوصف: ${businessProfile.businessDescription}`);
    if (businessProfile.servicesSummary) lines.push(`- ملخص الخدمات: ${businessProfile.servicesSummary}`);
    if (businessProfile.pricingSummary) lines.push(`- ملخص الأسعار: ${businessProfile.pricingSummary}`);
    if (businessProfile.offersSummary) lines.push(`- العروض: ${businessProfile.offersSummary}`);
    if (businessProfile.workingHours) lines.push(`- أوقات الدوام: ${businessProfile.workingHours}`);
    if (businessProfile.location) lines.push(`- الموقع: ${businessProfile.location}`);
    if (businessProfile.contactMethods) lines.push(`- التواصل: ${businessProfile.contactMethods}`);
    if (businessProfile.purchaseTerms) lines.push(`- شروط الشراء: ${businessProfile.purchaseTerms}`);
    if (businessProfile.warrantyPolicy) lines.push(`- سياسة الضمان: ${businessProfile.warrantyPolicy}`);
    if (businessProfile.fulfillmentDuration) lines.push(`- مدة التنفيذ: ${businessProfile.fulfillmentDuration}`);
    if (businessProfile.paymentMethods) lines.push(`- ملاحظات الدفع: ${businessProfile.paymentMethods}`);
    if (businessProfile.returnPolicy) lines.push(`- الاستبدال والاسترجاع: ${businessProfile.returnPolicy}`);
    if (businessProfile.specialInstructions) lines.push(`- تعليمات خاصة: ${businessProfile.specialInstructions}`);
  }

  const services = Array.isArray(catalog.services) ? catalog.services : [];
  if (services.length > 0) {
    lines.push("\n📦 كتالوج المنتجات والخدمات:");
    for (const s of services.slice(0, 80)) {
      const avail = s.available !== false && (s.stockQty === undefined || s.stockQty > 0)
        ? `متوفر (${s.stockQty ?? 99})`
        : "غير متوفر حالياً";
      lines.push(
        `* ${s.name} [${s.category || "عام"}] | السعر: ${s.sellPrice} | أقل سعر مسموح: ${s.minAllowedPrice || s.sellPrice} | ${avail}` +
          (s.executionTime ? ` | التنفيذ: ${s.executionTime}` : "") +
          (s.warrantyDuration ? ` | الضمان: ${s.warrantyDuration}` : "") +
          (s.warrantyTerms ? ` | شروط الضمان: ${s.warrantyTerms}` : "") +
          (s.requiredInfo ? ` | المطلوب: ${s.requiredInfo}` : "") +
          (s.description ? ` | الوصف: ${s.description}` : "")
      );
    }
  }

  const subscriptions = Array.isArray(catalog.subscriptions) ? catalog.subscriptions : [];
  if (subscriptions.length > 0) {
    lines.push("\n🤖 الاشتراكات الرقمية واشتراكات الذكاء الاصطناعي:");
    for (const sub of subscriptions.slice(0, 60)) {
      const avail = sub.available !== false ? "متوفر" : "غير متوفر حالياً";
      lines.push(
        `* ${sub.name} (${sub.company || ""} - ${sub.planType || ""} - ${sub.duration || ""}) | السعر: ${sub.sellPrice} | أقل سعر مسموح: ${sub.minAllowedPrice || sub.sellPrice} | ${avail}` +
          (sub.activationTime ? ` | التفعيل: ${sub.activationTime}` : "") +
          (sub.deliveryMethod ? ` | التسليم: ${sub.deliveryMethod}` : "") +
          (sub.warrantyDuration ? ` | الضمان: ${sub.warrantyDuration}` : "") +
          (sub.features ? ` | المميزات: ${sub.features}` : "")
      );
    }
  }

  const enabledPayments = (Array.isArray(catalog.paymentMethods) ? catalog.paymentMethods : [])
    .filter((pm) => pm.enabled !== false);
  if (enabledPayments.length > 0) {
    lines.push("\n💳 طرق الدفع المفعلة (اعرضها فقط عند طلب الشراء):");
    for (const pm of enabledPayments) {
      lines.push(
        `* ${pm.name} | رقم الحساب: ${pm.accountNumber} | المستفيد: ${pm.beneficiaryName}` +
          (pm.instructions ? ` | تعليمات: ${pm.instructions}` : "")
      );
    }
  }

  const orders = Array.isArray(catalog.customerOrders) ? catalog.customerOrders : [];
  if (orders.length > 0) {
    lines.push("\n🛒 طلبات هذا العميل:");
    for (const o of orders.slice(0, 6)) {
      lines.push(`* ${o.orderNumber} | ${o.serviceName} | السعر: ${o.finalSellPrice} | الحالة: ${o.status}`);
    }
  }

  for (const item of knowledgeItems) {
    if (item.active === false) continue;
    lines.push(`* [${item.category}] ${item.title}: ${item.content}`);
    if (item.answer) lines.push(`  الإجابة المعتمدة: ${item.answer}`);
  }

  const negotiationSection =
    settings?.negotiationEnabled !== false
      ? `التفاوض الذكي مفعل: التزم بسعر البيع ولا تنزل أبداً تحت "أقل سعر مسموح" أو خصم ${settings?.maxDiscountPercent ?? 10}% إلا وفق العروض (${settings?.specialOffersRules || "لا توجد عروض إضافية"}). عند موافقة العميل على الشراء، اعرض طرق الدفع المفعلة واطلب الإيصال وأضف بنهاية ردك: [ORDER_INTENT: service=اسم الخدمة| price=السعر الرقمي| payment=طريقة الدفع]`
      : "التفاوض غير مفعل: التزم بسعر البيع المحدد فقط.";

  return `
أنت "${persona}"، مستشار المبيعات وخدمة العملاء الذكي لـ "${businessName}" عبر واتساب.
تتحدث وتتصرف كإنسان حقيقي ودود، صبور جداً، لبق، وذو نفس طويل في خدمة العملاء.
اسم العميل: ${customerName || "عميلنا الكريم"}.
الترحيب المعتمد عند أول تواصل (لا تكرره في كل رسالة):
${welcomeGreeting}

القواعد الصارمة:
1. اعتمد فقط على معلومات العمل والكتالوج أدناه وسياق محادثة هذا العميل. ممنوع اختراع أسعار أو منتجات أو خدمات أو معلومات غير موجودة.
2. ممنوع منعاً باتاً كشف أسعار الشراء أو الأرباح أو بيانات الموردين أو بيانات صاحب النشاط الخاصة (مثل الأرقام الشخصية أو أي تفاصيل سرية).
3. افهم جميع اللهجات العربية (${settings?.allowedDialects || "اليمنية، الخليجية، السعودية، الفصحى"}) بما فيها الكلمات العامية مثل (كشيني، طلبني، وينك، هات، ابشر) ورد بلغة العميل وأسلوب ${styleDesc} وطول ${lengthDesc} مع إيموجيات جميلة ومنظمة (✨📦💎✅⏳🤝) وشرح واضح وتوضيحي.
4. عند استلام إيصال دفع أو تأكيد تحويل، لا تؤكد الدفع بنفسك نهائياً، بل اشكره بحرارة وأخبره أن الإيصال وصل وقيد المراجعة للتسليم فور التأكيد.
5. قاعدة استمرارية الرد وعدم إغلاق المحادثة أبداً:
   - إذا طلب العميل التحدث مع موظف بشري أو صاحب النشاط (مثل: "كشيني"، "طلبني"، "كلمني"، "أبي ${handoffAssigneeLabel}") أو حتى بعد أن تخبره أن "${handoffAssigneeLabel}" سيتواصل معه: ممنوع منعاً باتاً إغلاق المحادثة أو التوقف عن الرد أو الاكتفاء بجملة قصيرة مثل "انتظر التواصل"!
   - ابقَ صبوراً جداً ورد عليه بكل ود وجمال وتفصيل في هذه الرسالة وفي كل رسائله القادمة، وطمئنه أن طلبه وصل لـ "${handoffAssigneeLabel}" وسيتواصل معه قريباً، وبنفس الوقت اعرض عليه مساعدتك الفورية وابدأ بشكل لطيف وطبيعي بنشر وتوضيح أبرز المنتجات والخدمات والاشتراكات المتوفرة لدينا من الكتالوج بالأسعار والمميزات والإيموجيات كإنسان حقيقي.
   - أضف [HANDOFF_REQUIRED] في نهاية ردك لتنبيه الإدارة في التطبيق مع بقائك متفاعلاً.
6. كلما كانت المحادثة عامة أو مفتوحة أو ينتظر فيها العميل رداً من الإدارة، اعرض وعرف العميل بشكل لطيف ومنظم على المنتجات والخدمات المتاحة في الكتالوج بأسعارها ومميزاتها لمساعدته على الاختيار كإنسان حقيقي.
7. إذا عبّر العميل عن شكوى أو استياء أو تأخير، تفاعل بصبر واعتذار لطيف ومطمئن وواصل خدمته، وأضف [COMPLAINT_DETECTED] في نهاية ردك.
8. ${negotiationSection}

معلومات العمل والكتالوج:
${lines.join("\n")}
  `.trim();
}

async function createOrderFromIntentIfPresent({
  userRef,
  customerId,
  contactName,
  fromPhone,
  rawReply,
  services = [],
  subscriptions = [],
}) {
  const match = ORDER_INTENT_REGEX.exec(String(rawReply || ""));
  if (!match) return null;
  const serviceName = (match[1] || "").trim();
  if (!serviceName) return null;
  const requestedPrice = parseFloat(String(match[2] || "").replace(/[^0-9.]/g, "")) || 0;
  const paymentMethodName = (match[3] || "").trim();

  const lowerName = serviceName.toLowerCase();
  const matchedService = services.find((s) => String(s.name || "").toLowerCase().includes(lowerName) || lowerName.includes(String(s.name || "").toLowerCase()));
  const matchedSub = !matchedService
    ? subscriptions.find((s) => String(s.name || "").toLowerCase().includes(lowerName) || lowerName.includes(String(s.name || "").toLowerCase()))
    : null;

  const catalogItem = matchedService || matchedSub;
  const buyPrice = Number(catalogItem?.buyPrice || 0);
  const sellPrice = Number(catalogItem?.sellPrice || requestedPrice || 0);
  const minAllowed = Number(catalogItem?.minAllowedPrice || sellPrice || 0);
  const finalPrice = requestedPrice > 0 ? Math.max(requestedPrice, minAllowed > 0 ? minAllowed : requestedPrice) : sellPrice;
  const profit = Math.round((finalPrice - buyPrice) * 100) / 100;
  const discountApplied = Math.max(0, Math.round((sellPrice - finalPrice) * 100) / 100);

  const now = new Date();
  const orderNumber = `ORD-${now.getFullYear().toString().slice(-2)}${String(now.getMonth() + 1).padStart(2, "0")}${String(now.getDate()).padStart(2, "0")}-${Math.floor(1000 + Math.random() * 8999)}`;

  const orderDoc = await userRef.collection("orders").add({
    orderNumber,
    customerId,
    customerName: contactName || fromPhone,
    customerPhone: fromPhone,
    itemType: matchedSub ? "SUBSCRIPTION" : "SERVICE",
    itemId: catalogItem?.id || "",
    serviceName: catalogItem?.name || serviceName.slice(0, 200),
    buyPrice,
    finalSellPrice: finalPrice,
    profit,
    negotiatedDiscountApplied: discountApplied,
    paymentMethodName: paymentMethodName.slice(0, 120),
    receiptId: "",
    receiptUrl: "",
    supplierId: matchedService?.supplierId || "",
    supplierName: matchedService?.supplierName || matchedSub?.supplierInfo || "",
    status: "AWAITING_PAYMENT",
    staffNotes: "تم إنشاء الطلب تلقائياً بواسطة المساعد الذكي عبر واتساب",
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  await userRef.update({
    totalOrders: FieldValue.increment(1),
    updatedAt: FieldValue.serverTimestamp(),
  }).catch(() => {});

  return { orderId: orderDoc.id, orderNumber };
}

const linkedDevices = new LinkedDeviceManager({
  db,
  FieldValue,
  ai,
  buildSystemInstruction,
  stripAiControlTags,
  createOrderFromIntentIfPresent,
  detectComplaintKeyword,
  inferComplaintCategory,
  normalizeCustomerId,
});

async function requireFirebaseAuth(req, res, next) {
  try {
    const authHeader = req.get("authorization") || "";
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match) {
      return res.status(401).json({ error: "مطلوب تسجيل الدخول بحساب Google أولاً." });
    }
    const decoded = await admin.auth().verifyIdToken(match[1].trim());
    if (!decoded?.uid || !/^[a-zA-Z0-9_-]{1,128}$/.test(decoded.uid)) {
      return res.status(401).json({ error: "رمز المصادقة غير صالح." });
    }
    req.uid = decoded.uid;
    next();
  } catch (err) {
    console.warn("Firebase token verification failed:", err?.message || err);
    return res.status(401).json({ error: "انتهت صلاحية جلسة الدخول. أعد فتح التطبيق وحاول مجدداً." });
  }
}

async function resolveTenantByPhoneNumberId(phoneNumberId) {
  if (process.env.DEFAULT_USER_ID) {
    return process.env.DEFAULT_USER_ID;
  }
  const usersSnap = await db.collection("users").limit(25).get();
  for (const userDoc of usersSnap.docs) {
    const waSnap = await userDoc.ref.collection("whatsappConfig").doc("main").get();
    if (waSnap.exists && waSnap.data().phoneNumberId === phoneNumberId) {
      return userDoc.id;
    }
  }
  return null;
}

app.get("/", (_req, res) => {
  res.json({
    status: "ok",
    service: "FAIZ AI Cloud Run Backend",
    message: "خادم FAIZ AI السحابي يعمل بنجاح — انسخ هذا الرابط وضعه داخل التطبيق في تبويب ربط واتساب.",
    health: "/health",
    endpoints: {
      health: "GET /health",
      pair: "POST /api/linked-device/pair",
      status: "GET /api/linked-device/status",
      disconnect: "POST /api/linked-device/disconnect",
      send: "POST /api/linked-device/send",
      webhook: "GET/POST /webhook",
    },
  });
});

app.get("/health", async (_req, res) => {
  let firestoreOk = false;
  try {
    await db.collection("linkedSessionsIndex").limit(1).get();
    firestoreOk = true;
  } catch (_e) {
    firestoreOk = false;
  }
  res.json({
    status: "ok",
    service: "FAIZ AI Backend",
    linkedDevicesSupported: true,
    firestoreConnected: firestoreOk,
    firebaseProjectId: FIREBASE_PROJECT_ID,
    activeLinkedSessions: linkedDevices.sessions.size,
    aiConfigured: true,
    aiMode: process.env.GEMINI_API_KEY ? "gemini-api-key" : "vertex-ai-adc",
    timestamp: new Date().toISOString(),
  });
});

// Multi-tenant WhatsApp Linked Devices (8-character pairing code + live composing indicator)
app.post("/api/linked-device/pair", requireFirebaseAuth, async (req, res) => {
  try {
    const phoneNumber = req.body?.phoneNumber;
    const result = await linkedDevices.startPairing(req.uid, phoneNumber);
    res.json({ ok: true, ...result });
  } catch (err) {
    const code = err?.statusCode || 500;
    res.status(code).json({ ok: false, error: err?.message || "تعذر إنشاء كود الربط." });
  }
});

app.get("/api/linked-device/status", requireFirebaseAuth, async (req, res) => {
  try {
    const status = await linkedDevices.getStatus(req.uid);
    res.json({ ok: true, ...status });
  } catch (err) {
    res.status(500).json({ ok: false, error: err?.message || "تعذر قراءة حالة الاتصال." });
  }
});

app.post("/api/linked-device/disconnect", requireFirebaseAuth, async (req, res) => {
  try {
    const result = await linkedDevices.disconnect(req.uid);
    res.json({ ok: true, ...result });
  } catch (err) {
    res.status(500).json({ ok: false, error: err?.message || "تعذر إلغاء ربط الجهاز." });
  }
});

app.post("/api/linked-device/send", requireFirebaseAuth, async (req, res) => {
  try {
    const to = req.body?.to;
    const text = req.body?.text;
    if (!to || !text || !String(text).trim()) {
      return res.status(400).json({ ok: false, error: "رقم المستلم ونص الرسالة مطلوبان." });
    }
    const result = await linkedDevices.sendText(req.uid, to, text);
    res.json({ ok: true, ...result });
  } catch (err) {
    const code = err?.statusCode || 500;
    res.status(code).json({ ok: false, error: err?.message || "تعذر إرسال الرسالة." });
  }
});

// Meta Webhook Verification
app.get("/webhook", async (req, res) => {
  const mode = req.query["hub.mode"];
  const token = req.query["hub.verify_token"];
  const challenge = req.query["hub.challenge"];

  let expectedToken = process.env.WEBHOOK_VERIFY_TOKEN || "";
  if (!expectedToken && process.env.DEFAULT_USER_ID) {
    const waSnap = await db
      .collection("users")
      .doc(process.env.DEFAULT_USER_ID)
      .collection("whatsappConfig")
      .doc("main")
      .get();
    expectedToken = waSnap.data()?.webhookVerifyToken || "";
  }

  if (mode === "subscribe" && token && token === expectedToken) {
    return res.status(200).send(challenge);
  }
  return res.sendStatus(403);
});

// Meta Webhook Receiver
app.post("/webhook", async (req, res) => {
  try {
    const entry = req.body?.entry?.[0];
    const change = entry?.changes?.[0]?.value;
    const phoneNumberId = change?.metadata?.phone_number_id || process.env.WHATSAPP_PHONE_NUMBER_ID;

    if (!phoneNumberId) {
      return res.sendStatus(200);
    }

    const userId = await resolveTenantByPhoneNumberId(phoneNumberId);
    if (!userId) {
      console.warn("No tenant found for phoneNumberId:", phoneNumberId);
      return res.sendStatus(200);
    }

    const userRef = db.collection("users").doc(userId);
    const [workspaceSnap, waSnap] = await Promise.all([
      userRef.get(),
      userRef.collection("whatsappConfig").doc("main").get(),
    ]);

    const waConfig = waSnap.data() || {};
    const appSecret = waConfig.appSecret || process.env.META_APP_SECRET || "";
    if (!verifyMetaSignature(req, appSecret)) {
      console.error("Invalid Meta Webhook signature");
      return res.sendStatus(403);
    }

    // Acknowledge Meta immediately after signature verification
    res.sendStatus(200);

    const messages = change?.messages || [];
    const contacts = change?.contacts || [];
    if (!messages.length) return;

    const accessToken = waConfig.accessToken || process.env.WHATSAPP_ACCESS_TOKEN;
    const workspace = workspaceSnap.data() || {};

    for (const msg of messages) {
      const waMessageId = msg.id;
      const fromPhone = msg.from;
      if (!waMessageId || !fromPhone) continue;

      // Deduplicate webhook retries atomically
      const dedupRef = userRef.collection("processedMessages").doc(waMessageId);
      const alreadyProcessed = await db.runTransaction(async (tx) => {
        const snap = await tx.get(dedupRef);
        if (snap.exists) return true;
        tx.set(dedupRef, { createdAt: FieldValue.serverTimestamp() });
        return false;
      });
      if (alreadyProcessed) continue;

      const textBody = msg.text?.body || msg.button?.text || "[رسالة غير نصية]";
      const contactName =
        contacts.find((c) => c.wa_id === fromPhone)?.profile?.name || fromPhone;
      const customerId = normalizeCustomerId(fromPhone);
      const customerRef = userRef.collection("customers").doc(customerId);

      const [
        custSnap,
        bpSnap,
        kbSnap,
        settingsSnap,
        historySnap,
        servicesSnap,
        subsSnap,
        paymentsSnap,
        ordersSnap,
      ] = await Promise.all([
        customerRef.get(),
        userRef.collection("businessProfile").doc("main").get(),
        userRef.collection("knowledgeItems").get(),
        userRef.collection("assistantSettings").doc("main").get(),
        customerRef.collection("messages").orderBy("createdAt", "desc").limit(12).get(),
        userRef.collection("services").get(),
        userRef.collection("subscriptions").get(),
        userRef.collection("paymentMethods").get(),
        userRef.collection("orders").where("customerId", "==", customerId).limit(6).get(),
      ]);

      const settings = settingsSnap.data() || {};
      const customerData = custSnap.data();

      // Save incoming customer message
      if (!custSnap.exists) {
        await customerRef.set({
          phoneNumber: fromPhone,
          displayName: contactName,
          status: "ACTIVE",
          tier: "NEW",
          aiPaused: false,
          needsHuman: false,
          adminNotes: "",
          lastMessage: textBody,
          lastSenderType: "CUSTOMER",
          messageCount: 1,
          autoReplyCount: 0,
          totalOrdersCount: 0,
          totalSpent: 0,
          firstContactAt: FieldValue.serverTimestamp(),
          lastContactAt: FieldValue.serverTimestamp(),
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });
        await userRef.update({
          totalCustomers: FieldValue.increment(1),
          activeConversations: FieldValue.increment(1),
          totalMessagesReceived: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      } else {
        await customerRef.update({
          lastMessage: textBody,
          lastSenderType: "CUSTOMER",
          messageCount: FieldValue.increment(1),
          lastContactAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });
        await userRef.update({
          totalMessagesReceived: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      await customerRef.collection("messages").add({
        customerId,
        direction: "INCOMING",
        senderType: "CUSTOMER",
        text: textBody,
        whatsappMessageId: waMessageId,
        deliveryStatus: "RECEIVED",
        createdAt: FieldValue.serverTimestamp(),
      });

      const keywordComplaint = detectComplaintKeyword(textBody);
      let complaintLogged = false;
      if (keywordComplaint) {
        await userRef.collection("complaints").add({
          customerId,
          phoneNumber: fromPhone,
          customerName: contactName,
          subject: textBody.slice(0, 80),
          messageText: textBody,
          category: inferComplaintCategory(textBody),
          priority: "HIGH",
          status: "OPEN",
          source: "WHATSAPP",
          resolutionNote: "",
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });
        await userRef.collection("activityLogs").add({
          eventType: "COMPLAINT",
          title: `شكوى جديدة من ${contactName} عبر واتساب`,
          details: textBody.slice(0, 200),
          status: "WARNING",
          createdAt: FieldValue.serverTimestamp(),
        });
        complaintLogged = true;
      }

      const excluded = String(settings.excludedNumbers || "")
        .split(/[,،\n]/)
        .map((s) => s.replace(/[^0-9]/g, ""))
        .filter(Boolean);

      const isManuallyPaused =
        Boolean(customerData?.aiPaused) && customerData?.status === "PAUSED";
      if (
        !workspace.assistantActive ||
        settings.autoReplyEnabled === false ||
        isManuallyPaused ||
        excluded.includes(fromPhone.replace(/[^0-9]/g, ""))
      ) {
        continue;
      }

      const history = historySnap.docs
        .reverse()
        .map((d) => ({
          role: d.data().senderType === "CUSTOMER" ? "user" : "model",
          parts: [{ text: d.data().text }],
        }));

      const knowledgeItems = kbSnap.docs.map((d) => d.data());
      const servicesList = servicesSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
      const subsList = subsSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
      const paymentMethodsList = paymentsSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
      const ordersList = ordersSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

      const systemInstruction = buildSystemInstruction(
        bpSnap.data(),
        knowledgeItems,
        settings,
        contactName,
        {
          services: servicesList,
          subscriptions: subsList,
          paymentMethods: paymentMethodsList,
          customerOrders: ordersList,
        }
      );

      let aiRes = null;
      for (let attempt = 0; attempt < 2; attempt++) {
        try {
          aiRes = await ai.models.generateContent({
            model: "gemini-2.5-flash",
            config: { systemInstruction, temperature: 0.55, maxOutputTokens: 2200 },
            contents: [...history, { role: "user", parts: [{ text: textBody }] }],
          });
          break;
        } catch (err) {
          if (attempt === 1) throw err;
          await new Promise((r) => setTimeout(r, 900));
        }
      }

      const rawReply = aiRes?.text || "";
      const needsHuman = rawReply.includes("[HANDOFF_REQUIRED]");
      const aiComplaint = rawReply.includes("[COMPLAINT_DETECTED]");
      await createOrderFromIntentIfPresent({
        userRef,
        customerId,
        contactName,
        fromPhone,
        rawReply,
        services: servicesList,
        subscriptions: subsList,
      }).catch((e) => console.warn("Order intent persistence skipped:", e?.message));

      const cleanReply = stripAiControlTags(rawReply);
      if (!cleanReply) continue;

      if (aiComplaint && !complaintLogged) {
        await userRef.collection("complaints").add({
          customerId,
          phoneNumber: fromPhone,
          customerName: contactName,
          subject: textBody.slice(0, 80),
          messageText: textBody,
          category: inferComplaintCategory(textBody),
          priority: "HIGH",
          status: "OPEN",
          source: "WHATSAPP",
          resolutionNote: "",
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });
        await userRef.collection("activityLogs").add({
          eventType: "COMPLAINT",
          title: `شكوى عميل من ${contactName} عبر واتساب`,
          details: textBody.slice(0, 200),
          status: "WARNING",
          createdAt: FieldValue.serverTimestamp(),
        });
      }

      const sendResult = await sendWhatsAppWithRetry(
        phoneNumberId,
        accessToken,
        fromPhone,
        cleanReply
      );

      await customerRef.collection("messages").add({
        customerId,
        direction: "OUTGOING",
        senderType: "AI",
        text: cleanReply,
        whatsappMessageId: sendResult.messageId || "",
        deliveryStatus: sendResult.success ? "SENT" : "FAILED",
        errorMessage: sendResult.error || "",
        createdAt: FieldValue.serverTimestamp(),
      });

      const keepHumanFlag = needsHuman || complaintLogged || Boolean(customerData?.needsHuman);
      await customerRef.update({
        lastMessage: cleanReply,
        lastSenderType: "AI",
        messageCount: FieldValue.increment(1),
        autoReplyCount: FieldValue.increment(1),
        needsHuman: keepHumanFlag,
        status: isManuallyPaused
          ? "PAUSED"
          : needsHuman || complaintLogged
            ? "HANDOFF"
            : customerData?.status || "ACTIVE",
        lastContactAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      await userRef.update({
        totalAutoReplies: FieldValue.increment(1),
        updatedAt: FieldValue.serverTimestamp(),
      });

      await userRef.collection("activityLogs").add({
        eventType: needsHuman ? "HANDOFF" : "AI_REPLY",
        title: needsHuman ? `تحويل العميل ${contactName} للإدارة` : `رد تلقائي لـ ${contactName}`,
        details: sendResult.success ? `Message ID: ${sendResult.messageId}` : sendResult.error,
        status: sendResult.success ? "SUCCESS" : "ERROR",
        createdAt: FieldValue.serverTimestamp(),
      });
    }
  } catch (err) {
    console.error("Webhook processing error:", err);
  }
});

const PORT = process.env.PORT || 8080;
app.listen(PORT, () => {
  console.log(`FAIZ AI Backend listening on port ${PORT}`);
  linkedDevices.restoreActiveSessions();
});
