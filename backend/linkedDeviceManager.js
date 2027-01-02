const pino = require("pino");
const { useFirestoreAuthState, clearFirestoreAuthState } = require("./baileysFirestoreAuth");

let baileysPromise = null;
async function getBaileys() {
  if (!baileysPromise) {
    baileysPromise = import("@whiskeysockets/baileys");
  }
  return baileysPromise;
}

function normalizePhoneDigits(rawPhone) {
  let digits = String(rawPhone || "").replace(/[^0-9]/g, "");
  if (digits.startsWith("00")) {
    digits = digits.slice(2);
  }
  return digits;
}

function formatPairingCode(rawCode) {
  const clean = String(rawCode || "")
    .replace(/[^a-zA-Z0-9]/g, "")
    .toUpperCase();
  if (clean.length === 8) {
    return `${clean.slice(0, 4)}-${clean.slice(4)}`;
  }
  return clean;
}

function isMeaningfulIncomingText(raw) {
  const cleaned = String(raw || "")
    .replace(/[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00A0]/g, "")
    .trim();
  if (!cleaned) return false;

  const alnum = cleaned.match(/[\p{L}\p{N}]/gu) || [];
  if (alnum.length < 2) return false;

  const allLetters = alnum.every((ch) => /\p{L}/u.test(ch));
  if (allLetters && new Set(alnum).size < 2) return false;

  return true;
}

function extractMessageText(message) {
  if (!message) return "";
  if (message.ephemeralMessage?.message) {
    return extractMessageText(message.ephemeralMessage.message);
  }
  if (message.viewOnceMessage?.message) {
    return extractMessageText(message.viewOnceMessage.message);
  }
  if (message.viewOnceMessageV2?.message) {
    return extractMessageText(message.viewOnceMessageV2.message);
  }
  return (
    message.conversation ||
    message.extendedTextMessage?.text ||
    message.imageMessage?.caption ||
    message.videoMessage?.caption ||
    message.buttonsResponseMessage?.selectedDisplayText ||
    message.listResponseMessage?.title ||
    ""
  ).trim();
}

function extractSenderPhone(remoteJid, altJid) {
  const candidates = [altJid, remoteJid].filter(Boolean);
  for (const jid of candidates) {
    if (String(jid).endsWith("@s.whatsapp.net")) {
      const num = String(jid).split("@")[0].split(":")[0].replace(/[^0-9]/g, "");
      if (num.length >= 6) return num;
    }
  }
  return String(remoteJid || "").split("@")[0].replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 32);
}

class LinkedDeviceManager {
  constructor({ db, FieldValue, ai, buildSystemInstruction, stripAiControlTags, createOrderFromIntentIfPresent, detectComplaintKeyword, inferComplaintCategory, normalizeCustomerId }) {
    this.db = db;
    this.FieldValue = FieldValue;
    this.ai = ai;
    this.buildSystemInstruction = buildSystemInstruction;
    this.stripAiControlTags = stripAiControlTags || ((t) => String(t || "").trim());
    this.createOrderFromIntentIfPresent = createOrderFromIntentIfPresent;
    this.detectComplaintKeyword = detectComplaintKeyword;
    this.inferComplaintCategory = inferComplaintCategory;
    this.normalizeCustomerId = normalizeCustomerId;
    this.sessions = new Map();
    this.logger = pino({ level: "silent" });
  }

  async _mirrorLinkedState(userId, patch) {
    const userRef = this.db.collection("users").doc(userId);
    const waRef = userRef.collection("whatsappConfig").doc("main");
    const waSnap = await waRef.get();
    if (!waSnap.exists) {
      await waRef.set({
        phoneNumberId: "",
        wabaId: "",
        accessToken: "",
        appSecret: "",
        webhookVerifyToken: "",
        webhookUrl: "",
        backendUrl: "",
        connectionStatus: "DISCONNECTED",
        verifiedPhoneName: "",
        verifiedDisplayNumber: "",
        lastError: "",
        connectionMode: "LINKED_DEVICE",
        linkedPhoneNumber: "",
        linkedStatus: "DISCONNECTED",
        linkedPairingCode: "",
        linkedDeviceName: "",
        linkedError: "",
        ...patch,
        createdAt: this.FieldValue.serverTimestamp(),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
    } else {
      await waRef.update({
        ...patch,
        updatedAt: this.FieldValue.serverTimestamp(),
      });
    }

    if (typeof patch.linkedStatus === "string") {
      const isConnected = patch.linkedStatus === "CONNECTED";
      const userPatch = {
        whatsappConnected: isConnected,
        updatedAt: this.FieldValue.serverTimestamp(),
      };
      if (isConnected) {
        if (patch.linkedPhoneNumber) userPatch.whatsappDisplayPhone = patch.linkedPhoneNumber;
        if (patch.linkedDeviceName) userPatch.whatsappVerifiedName = patch.linkedDeviceName;
      }
      const userSnap = await userRef.get();
      if (userSnap.exists) {
        await userRef.update(userPatch);
      }
    }
  }

  async _closeSocket(userId) {
    const existing = this.sessions.get(userId);
    if (!existing) return;
    existing.manualClose = true;
    if (existing.reconnectTimer) {
      clearTimeout(existing.reconnectTimer);
      existing.reconnectTimer = null;
    }
    try {
      existing.sock?.ev?.removeAllListeners();
      existing.sock?.end?.(new Error("Replaced by newer session"));
    } catch (_e) {}
    this.sessions.delete(userId);
  }

  async startPairing(userId, rawPhoneNumber) {
    const cleanPhone = normalizePhoneDigits(rawPhoneNumber);
    if (cleanPhone.length < 8 || cleanPhone.length > 15) {
      const err = new Error("يرجى إدخال رقم واتساب صحيح مع رمز الدولة (8 إلى 15 رقماً).");
      err.statusCode = 400;
      throw err;
    }
    if (!this.ai) {
      const err = new Error("محرك الذكاء الاصطناعي Gemini غير مهيأ على الخادم السحابي بعد.");
      err.statusCode = 503;
      throw err;
    }

    await this._closeSocket(userId);
    await clearFirestoreAuthState(this.db, userId);

    const session = await this._connectSession(userId, cleanPhone, { freshPairing: true });

    // Wait briefly for WebSocket noise handshake before requesting pairing code
    let rawCode = "";
    let lastErr = null;
    for (let attempt = 0; attempt < 3; attempt++) {
      await new Promise((r) => setTimeout(r, attempt === 0 ? 2200 : 1800));
      if (session.manualClose) break;
      if (session.sock?.authState?.creds?.registered) {
        return {
          status: "CONNECTED",
          phoneNumber: cleanPhone,
          pairingCode: "",
          formattedCode: "",
        };
      }
      try {
        rawCode = await session.sock.requestPairingCode(cleanPhone);
        if (rawCode) break;
      } catch (err) {
        lastErr = err;
        console.warn(`[${userId}] requestPairingCode attempt ${attempt + 1} failed:`, err?.message || err);
      }
    }

    if (!rawCode) {
      const msg = lastErr?.message || "تعذر توليد كود الربط من خوادم واتساب. تأكد من الرقم وحاول مجدداً.";
      session.status = "ERROR";
      session.lastError = msg;
      await this._mirrorLinkedState(userId, {
        connectionMode: "LINKED_DEVICE",
        linkedPhoneNumber: cleanPhone,
        linkedStatus: "ERROR",
        linkedPairingCode: "",
        linkedError: msg.slice(0, 900),
      });
      const err = new Error(msg);
      err.statusCode = 502;
      throw err;
    }

    const formatted = formatPairingCode(rawCode);
    session.status = "PAIRING_PENDING";
    session.pairingCode = formatted;
    session.lastError = "";

    await this._mirrorLinkedState(userId, {
      connectionMode: "LINKED_DEVICE",
      linkedPhoneNumber: cleanPhone,
      linkedStatus: "PAIRING_PENDING",
      linkedPairingCode: formatted,
      linkedError: "",
    });

    return {
      status: "PAIRING_PENDING",
      phoneNumber: cleanPhone,
      pairingCode: formatted,
      formattedCode: formatted,
    };
  }

  async _connectSession(userId, phoneNumber, { freshPairing = false } = {}) {
    const baileys = await getBaileys();
    const {
      makeWASocket,
      fetchLatestBaileysVersion,
      DisconnectReason,
      makeCacheableSignalKeyStore,
      Browsers,
    } = baileys;

    const { state, saveCreds } = await useFirestoreAuthState(this.db, userId, baileys);
    const { version } = await fetchLatestBaileysVersion();

    const sock = makeWASocket({
      version,
      logger: this.logger,
      printQRInTerminal: false,
      browser: Browsers.ubuntu("Chrome"),
      auth: {
        creds: state.creds,
        keys: makeCacheableSignalKeyStore(state.keys, this.logger),
      },
      markOnlineOnConnect: true,
      syncFullHistory: false,
      generateHighQualityLinkPreview: false,
    });

    const session = {
      userId,
      sock,
      phoneNumber: phoneNumber || normalizePhoneDigits(state.creds?.me?.id?.split(":")[0] || ""),
      status: freshPairing ? "PAIRING_PENDING" : "CONNECTING",
      pairingCode: "",
      verifiedName: state.creds?.me?.name || "",
      lastError: "",
      connectedAt: 0,
      reconnectAttempts: 0,
      manualClose: false,
      reconnectTimer: null,
    };
    this.sessions.set(userId, session);

    sock.ev.on("creds.update", async () => {
      try {
        await saveCreds();
      } catch (err) {
        console.error(`[${userId}] saveCreds failed:`, err?.message || err);
      }
    });

    sock.ev.on("connection.update", async (update) => {
      if (session.manualClose) return;
      const { connection, lastDisconnect } = update;

      if (connection === "open") {
        const connectedPhone =
          normalizePhoneDigits(sock.user?.id?.split(":")[0] || session.phoneNumber) ||
          session.phoneNumber;
        const verifiedName = sock.user?.name || "WhatsApp Linked Device";

        session.status = "CONNECTED";
        session.phoneNumber = connectedPhone;
        session.verifiedName = verifiedName;
        session.pairingCode = "";
        session.lastError = "";
        session.connectedAt = Date.now();
        session.reconnectAttempts = 0;

        await this.db.collection("linkedSessionsIndex").doc(userId).set({
          userId,
          phoneNumber: connectedPhone,
          active: true,
          updatedAt: this.FieldValue.serverTimestamp(),
        });

        await this._mirrorLinkedState(userId, {
          connectionMode: "LINKED_DEVICE",
          linkedPhoneNumber: connectedPhone,
          linkedStatus: "CONNECTED",
          linkedPairingCode: "",
          linkedDeviceName: verifiedName,
          linkedError: "",
        });

        await this.db.collection("users").doc(userId).collection("activityLogs").add({
          eventType: "WHATSAPP_CONNECT",
          title: "تم ربط واتساب بنجاح (الأجهزة المرتبطة)",
          details: `الرقم المرتبط: ${connectedPhone}`,
          status: "SUCCESS",
          createdAt: this.FieldValue.serverTimestamp(),
        });
      } else if (connection === "close") {
        const statusCode =
          lastDisconnect?.error?.output?.statusCode ||
          lastDisconnect?.error?.statusCode ||
          0;
        const loggedOut = statusCode === DisconnectReason.loggedOut || statusCode === 401;

        if (loggedOut) {
          session.status = "DISCONNECTED";
          session.pairingCode = "";
          session.lastError = "تم إلغاء ربط الجهاز من داخل تطبيق واتساب.";
          await this.db.collection("linkedSessionsIndex").doc(userId).delete().catch(() => {});
          await clearFirestoreAuthState(this.db, userId).catch(() => {});
          await this._mirrorLinkedState(userId, {
            linkedStatus: "DISCONNECTED",
            linkedPairingCode: "",
            linkedError: session.lastError,
          });
          this.sessions.delete(userId);
          return;
        }

        // Only auto-reconnect if creds are already registered (or pairing restart 515)
        const isRegistered = Boolean(sock.authState?.creds?.registered) || statusCode === DisconnectReason.restartRequired;
        if (isRegistered && session.reconnectAttempts < 6) {
          session.reconnectAttempts += 1;
          session.status = "CONNECTING";
          const backoffMs = Math.min(2000 * session.reconnectAttempts, 15000);
          session.reconnectTimer = setTimeout(() => {
            if (!session.manualClose) {
              this._connectSession(userId, session.phoneNumber, { freshPairing: false }).catch((err) => {
                console.error(`[${userId}] Reconnect failed:`, err?.message || err);
              });
            }
          }, backoffMs);
        } else {
          session.status = "ERROR";
          session.lastError = lastDisconnect?.error?.message || `انقطع الاتصال (${statusCode})`;
          await this._mirrorLinkedState(userId, {
            linkedStatus: "ERROR",
            linkedError: String(session.lastError).slice(0, 900),
          });
        }
      }
    });

    sock.ev.on("messages.upsert", async ({ messages, type }) => {
      if (type !== "notify" || !Array.isArray(messages)) return;
      for (const msg of messages) {
        this._handleIncomingMessage(userId, sock, msg).catch((err) => {
          console.error(`[${userId}] Linked message handling failed:`, err);
        });
      }
    });

    return session;
  }

  async _handleIncomingMessage(userId, sock, msg) {
    if (!msg?.message || msg.key?.fromMe) return;
    const remoteJid = msg.key?.remoteJid;
    if (!remoteJid || remoteJid === "status@broadcast") return;

    const isGroup = remoteJid.endsWith("@g.us");
    const textBody = extractMessageText(msg.message);
    if (!isMeaningfulIncomingText(textBody)) return;

    const waMessageId = msg.key?.id;
    if (!waMessageId) return;

    const userRef = this.db.collection("users").doc(userId);

    // Atomic deduplication so socket reconnects never send duplicate replies
    const dedupRef = userRef.collection("processedMessages").doc(`baileys_${waMessageId}`);
    const alreadyProcessed = await this.db.runTransaction(async (tx) => {
      const snap = await tx.get(dedupRef);
      if (snap.exists) return true;
      tx.set(dedupRef, { createdAt: this.FieldValue.serverTimestamp() });
      return false;
    });
    if (alreadyProcessed) return;

    const senderPhone = extractSenderPhone(remoteJid, msg.key?.remoteJidAlt);
    const contactName = (msg.pushName || senderPhone || "عميل واتساب").trim().slice(0, 120);
    const customerId = this.normalizeCustomerId(senderPhone || remoteJid);
    const customerRef = userRef.collection("customers").doc(customerId);

    const [
      workspaceSnap,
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
      userRef.get(),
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

    const workspace = workspaceSnap.data() || {};
    const settings = settingsSnap.data() || {};
    const customerData = custSnap.data();

    if (isGroup) return; // Keep groups silent by default to protect customer privacy

    // Record incoming message immediately
    if (!custSnap.exists) {
      await customerRef.set({
        phoneNumber: senderPhone || customerId,
        displayName: contactName,
        status: "ACTIVE",
        aiPaused: false,
        needsHuman: false,
        adminNotes: "",
        lastMessage: textBody.slice(0, 2000),
        lastSenderType: "CUSTOMER",
        messageCount: 1,
        autoReplyCount: 0,
        firstContactAt: this.FieldValue.serverTimestamp(),
        lastContactAt: this.FieldValue.serverTimestamp(),
        createdAt: this.FieldValue.serverTimestamp(),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
      await userRef.update({
        totalCustomers: this.FieldValue.increment(1),
        activeConversations: this.FieldValue.increment(1),
        totalMessagesReceived: this.FieldValue.increment(1),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
    } else {
      await customerRef.update({
        displayName: contactName,
        lastMessage: textBody.slice(0, 2000),
        lastSenderType: "CUSTOMER",
        messageCount: this.FieldValue.increment(1),
        lastContactAt: this.FieldValue.serverTimestamp(),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
      await userRef.update({
        totalMessagesReceived: this.FieldValue.increment(1),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
    }

    await customerRef.collection("messages").add({
      customerId,
      direction: "INCOMING",
      senderType: "CUSTOMER",
      text: textBody.slice(0, 4096),
      whatsappMessageId: waMessageId,
      deliveryStatus: "RECEIVED",
      createdAt: this.FieldValue.serverTimestamp(),
    });

    const keywordComplaint = this.detectComplaintKeyword(textBody);
    let complaintLogged = false;
    if (keywordComplaint) {
      await userRef.collection("complaints").add({
        customerId,
        phoneNumber: senderPhone || customerId,
        customerName: contactName,
        subject: textBody.slice(0, 80),
        messageText: textBody.slice(0, 4096),
        category: this.inferComplaintCategory(textBody),
        priority: "HIGH",
        status: "OPEN",
        source: "WHATSAPP",
        resolutionNote: "",
        createdAt: this.FieldValue.serverTimestamp(),
        updatedAt: this.FieldValue.serverTimestamp(),
      });
      complaintLogged = true;
    }

    const excluded = String(settings.excludedNumbers || "")
      .split(/[,،\n]/)
      .map((s) => s.replace(/[^0-9]/g, ""))
      .filter((s) => s.length >= 4);

    const isManuallyPaused =
      Boolean(customerData?.aiPaused) && customerData?.status === "PAUSED";
    const isExcluded = excluded.some((token) => senderPhone.includes(token));

    if (
      workspace.assistantActive === false ||
      settings.autoReplyEnabled === false ||
      isManuallyPaused ||
      isExcluded
    ) {
      return;
    }

    // Show live "يكتب الآن..." (typing...) indicator on the customer's WhatsApp while AI generates reply
    let typingInterval = null;
    try {
      await sock.presenceSubscribe(remoteJid).catch(() => {});
      await sock.sendPresenceUpdate("composing", remoteJid).catch(() => {});
      typingInterval = setInterval(() => {
        sock.sendPresenceUpdate("composing", remoteJid).catch(() => {});
      }, 3500);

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

      const systemInstruction = this.buildSystemInstruction(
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
          aiRes = await this.ai.models.generateContent({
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
      const needsHuman =
        settings.humanHandoffEnabled !== false && rawReply.includes("[HANDOFF_REQUIRED]");
      const aiComplaint = rawReply.includes("[COMPLAINT_DETECTED]");
      if (this.createOrderFromIntentIfPresent) {
        await this.createOrderFromIntentIfPresent({
          userRef,
          customerId,
          contactName,
          fromPhone: senderPhone || customerId,
          rawReply,
          services: servicesList,
          subscriptions: subsList,
        }).catch((e) => console.warn(`[${userId}] Order intent save skipped:`, e?.message));
      }
      const cleanReply = this.stripAiControlTags(rawReply);

      if (!cleanReply) return;

      if (aiComplaint && !complaintLogged) {
        await userRef.collection("complaints").add({
          customerId,
          phoneNumber: senderPhone || customerId,
          customerName: contactName,
          subject: textBody.slice(0, 80),
          messageText: textBody.slice(0, 4096),
          category: this.inferComplaintCategory(textBody),
          priority: "HIGH",
          status: "OPEN",
          source: "WHATSAPP",
          resolutionNote: "",
          createdAt: this.FieldValue.serverTimestamp(),
          updatedAt: this.FieldValue.serverTimestamp(),
        });
        complaintLogged = true;
      }

      await sock.sendMessage(remoteJid, { text: cleanReply });

      await customerRef.collection("messages").add({
        customerId,
        direction: "OUTGOING",
        senderType: "AI",
        text: cleanReply.slice(0, 4096),
        whatsappMessageId: `linked_${waMessageId}`,
        deliveryStatus: "SENT",
        createdAt: this.FieldValue.serverTimestamp(),
      });

      const customerUpdate = {
        lastMessage: cleanReply.slice(0, 2000),
        lastSenderType: "AI",
        messageCount: this.FieldValue.increment(1),
        autoReplyCount: this.FieldValue.increment(1),
        needsHuman: needsHuman || complaintLogged || Boolean(customerData?.needsHuman),
        status:
          isManuallyPaused
            ? "PAUSED"
            : needsHuman || complaintLogged
              ? "HANDOFF"
              : customerData?.status || "ACTIVE",
        lastContactAt: this.FieldValue.serverTimestamp(),
        updatedAt: this.FieldValue.serverTimestamp(),
      };
      await customerRef.update(customerUpdate);

      await userRef.update({
        totalAutoReplies: this.FieldValue.increment(1),
        updatedAt: this.FieldValue.serverTimestamp(),
      });

      await userRef.collection("activityLogs").add({
        eventType: needsHuman ? "HANDOFF" : "AI_REPLY",
        title: `رد مباشر (الأجهزة المرتبطة): ${contactName}`,
        details: cleanReply.slice(0, 200),
        status: "SUCCESS",
        createdAt: this.FieldValue.serverTimestamp(),
      });
    } finally {
      if (typingInterval) clearInterval(typingInterval);
      await sock.sendPresenceUpdate("paused", remoteJid).catch(() => {});
    }
  }

  async getStatus(userId) {
    const active = this.sessions.get(userId);
    const waSnap = await this.db
      .collection("users")
      .doc(userId)
      .collection("whatsappConfig")
      .doc("main")
      .get();
    const wa = waSnap.data() || {};

    return {
      status: active?.status || wa.linkedStatus || "DISCONNECTED",
      phoneNumber: active?.phoneNumber || wa.linkedPhoneNumber || "",
      verifiedName: active?.verifiedName || wa.linkedDeviceName || "",
      pairingCode: active?.pairingCode || wa.linkedPairingCode || "",
      lastError: active?.lastError || wa.linkedError || "",
      connectedAt: active?.connectedAt || 0,
    };
  }

  async disconnect(userId) {
    const existing = this.sessions.get(userId);
    if (existing?.sock) {
      await existing.sock.logout().catch(() => {});
    }
    await this._closeSocket(userId);
    await this.db.collection("linkedSessionsIndex").doc(userId).delete().catch(() => {});
    await clearFirestoreAuthState(this.db, userId).catch(() => {});
    await this._mirrorLinkedState(userId, {
      linkedStatus: "DISCONNECTED",
      linkedPairingCode: "",
      linkedError: "",
      linkedDeviceName: "",
    });
    return { status: "DISCONNECTED" };
  }

  async sendText(userId, rawPhone, text) {
    const session = this.sessions.get(userId);
    if (!session?.sock || session.status !== "CONNECTED") {
      const err = new Error("جهاز الواتساب غير متصل حالياً عبر الأجهزة المرتبطة.");
      err.statusCode = 409;
      throw err;
    }
    const cleanDigits = normalizePhoneDigits(rawPhone);
    if (cleanDigits.length < 7) {
      const err = new Error("رقم المستلم غير صالح.");
      err.statusCode = 400;
      throw err;
    }
    const jid = `${cleanDigits}@s.whatsapp.net`;
    await session.sock.presenceSubscribe(jid).catch(() => {});
    await session.sock.sendPresenceUpdate("composing", jid).catch(() => {});
    try {
      await new Promise((r) => setTimeout(r, 450));
      const sent = await session.sock.sendMessage(jid, { text: String(text || "").trim() });
      return { success: true, messageId: sent?.key?.id || `linked_${Date.now()}` };
    } finally {
      await session.sock.sendPresenceUpdate("paused", jid).catch(() => {});
    }
  }

  async restoreActiveSessions() {
    try {
      const snap = await this.db
        .collection("linkedSessionsIndex")
        .where("active", "==", true)
        .get();
      for (const doc of snap.docs) {
        const data = doc.data() || {};
        const userId = doc.id;
        if (!this.sessions.has(userId)) {
          this._connectSession(userId, data.phoneNumber || "", { freshPairing: false }).catch((err) => {
            console.warn(`[${userId}] Failed restoring linked session on boot:`, err?.message || err);
          });
        }
      }
      console.log(`Restored ${snap.size} active WhatsApp Linked Device session(s)`);
    } catch (err) {
      console.warn("Could not restore active linked sessions on boot:", err?.message || err);
    }
  }
}

module.exports = {
  LinkedDeviceManager,
  normalizePhoneDigits,
  formatPairingCode,
  isMeaningfulIncomingText,
};
