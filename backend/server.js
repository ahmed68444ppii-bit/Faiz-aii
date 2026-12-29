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

if (!admin.apps.length) {
  admin.initializeApp();
}

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-faizai-b1772bfa-fea2-43b1-ba7b-29199e1b925a";
const GCP_PROJECT_ID =
  process.env.GOOGLE_CLOUD_PROJECT ||
  process.env.GCLOUD_PROJECT ||
  "gen-lang-client-0085737492";
const VERTEX_LOCATION = process.env.VERTEX_LOCATION || "us-central1";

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

function buildSystemInstruction(businessProfile, knowledgeItems, settings, customerName) {
  const persona = settings?.personaName || "مساعد FAIZ AI";
  const style = settings?.replyStyle || "PROFESSIONAL";
  const length = settings?.replyLength || "MEDIUM";

  const lines = [];
  if (businessProfile) {
    if (businessProfile.businessName) lines.push(`- اسم النشاط: ${businessProfile.businessName}`);
    if (businessProfile.ownerName) lines.push(`- صاحب العمل: ${businessProfile.ownerName}`);
    if (businessProfile.businessDescription) lines.push(`- الوصف: ${businessProfile.businessDescription}`);
    if (businessProfile.servicesSummary) lines.push(`- الخدمات: ${businessProfile.servicesSummary}`);
    if (businessProfile.pricingSummary) lines.push(`- الأسعار: ${businessProfile.pricingSummary}`);
    if (businessProfile.offersSummary) lines.push(`- العروض: ${businessProfile.offersSummary}`);
    if (businessProfile.workingHours) lines.push(`- أوقات الدوام: ${businessProfile.workingHours}`);
    if (businessProfile.location) lines.push(`- الموقع: ${businessProfile.location}`);
    if (businessProfile.contactMethods) lines.push(`- التواصل: ${businessProfile.contactMethods}`);
    if (businessProfile.paymentMethods) lines.push(`- الدفع: ${businessProfile.paymentMethods}`);
    if (businessProfile.returnPolicy) lines.push(`- الاستبدال والاسترجاع: ${businessProfile.returnPolicy}`);
    if (businessProfile.specialInstructions) lines.push(`- تعليمات خاصة: ${businessProfile.specialInstructions}`);
  }

  for (const item of knowledgeItems) {
    if (item.active === false) continue;
    lines.push(`* [${item.category}] ${item.title}: ${item.content}`);
    if (item.answer) lines.push(`  الإجابة المعتمدة: ${item.answer}`);
  }

  return `
أنت "${persona}"، مساعد خدمة العملاء الذكي عبر واتساب.
اسم العميل: ${customerName || "عميلنا الكريم"}.
القواعد الصارمة:
1. اعتمد فقط على معلومات العمل أدناه وسياق محادثة هذا العميل.
2. ممنوع اختراع أسعار أو عروض أو معلومات غير موجودة. إذا لم تتوفر الإجابة، وضح للعميل أنك تحتاج للتأكد من الإدارة.
3. افهم العربية الفصحى واللهجات الخليجية واليمنية والأخطاء الإملائية.
4. أسلوب الرد: ${style} | طول الرد: ${length} — ورد بإيجاز وذكاء على قدر السؤال فقط دون إطالة أو رسائل مكررة.
5. إذا طلب العميل التحدث مع شخص معيّن أو موظف بشري، رحّب بطلبه واستمر بمساعدته دون إيقاف الرد، وأضف [HANDOFF_REQUIRED] في نهاية ردك كتنبيه داخلي لصاحب التطبيق.
6. إذا عبّر العميل عن شكوى أو استياء أو تأخير أو مشكلة في الطلب/الخدمة، أضف [COMPLAINT_DETECTED] في نهاية ردك.

معلومات العمل:
${lines.join("\n")}
  `.trim();
}

const linkedDevices = new LinkedDeviceManager({
  db,
  FieldValue,
  ai,
  buildSystemInstruction,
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

app.get("/health", (_req, res) => {
  res.json({
    status: "ok",
    service: "FAIZ AI Backend",
    linkedDevicesSupported: true,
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

      const [custSnap, bpSnap, kbSnap, settingsSnap, historySnap] = await Promise.all([
        customerRef.get(),
        userRef.collection("businessProfile").doc("main").get(),
        userRef.collection("knowledgeItems").get(),
        userRef.collection("assistantSettings").doc("main").get(),
        customerRef.collection("messages").orderBy("createdAt", "desc").limit(12).get(),
      ]);

      const settings = settingsSnap.data() || {};
      const customerData = custSnap.data();

      // Save incoming customer message
      if (!custSnap.exists) {
        await customerRef.set({
          phoneNumber: fromPhone,
          displayName: contactName,
          status: "ACTIVE",
          aiPaused: false,
          needsHuman: false,
          adminNotes: "",
          lastMessage: textBody,
          lastSenderType: "CUSTOMER",
          messageCount: 1,
          autoReplyCount: 0,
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
      const systemInstruction = buildSystemInstruction(
        bpSnap.data(),
        knowledgeItems,
        settings,
        contactName
      );

      const aiRes = await ai.models.generateContent({
        model: "gemini-2.5-flash",
        config: { systemInstruction, temperature: 0.4 },
        contents: [...history, { role: "user", parts: [{ text: textBody }] }],
      });

      const rawReply = aiRes.text || "";
      const needsHuman = rawReply.includes("[HANDOFF_REQUIRED]");
      const aiComplaint = rawReply.includes("[COMPLAINT_DETECTED]");
      const cleanReply = rawReply
        .replace(/\[HANDOFF_REQUIRED\]/g, "")
        .replace(/\[COMPLAINT_DETECTED\]/g, "")
        .trim();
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

      await customerRef.update({
        lastMessage: cleanReply,
        lastSenderType: "AI",
        messageCount: FieldValue.increment(1),
        autoReplyCount: FieldValue.increment(1),
        needsHuman,
        status: needsHuman ? "HANDOFF" : customerData?.status || "ACTIVE",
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
