# FAIZ AI — نظام مساعد واتساب الذكي بالذكاء الاصطناعي (Gemini + WhatsApp Cloud API)

تطبيق أندرويد متكامل وخادم سحابي (24/7) لإدارة خدمة العملاء عبر **WhatsApp Business Cloud API** الرسمي من Meta بالاعتماد على **Gemini AI** و**Cloud Firestore**، بواجهة عربية كاملة (RTL) وتصميم داكن احترافي.

---

## هيكل المستودع (Repository Structure)

- `app/` — تطبيق Android الأصلي بـ Kotlin و Jetpack Compose (Material 3 RTL، مصادقة Google، ربط WhatsApp Cloud API، Gemini AI، لوحة التحكم، معلومات العمل، المحادثات، العملاء، الإعدادات).
- `backend/` — خادم Node.js + Express جاهز للنشر على **Google Cloud Run** لاستقبال Meta Webhooks على مدار 24 ساعة والتحقق من التوقيع وتوليد ردود Gemini وإرسالها عبر واتساب.
- `firestore.rules` & `firebase-blueprint.json` — قواعد أمان Firestore لعزل بيانات كل مستخدم (`users/{userId}/...`).
- `deployment/` — سكربت النشر على Google Cloud Run.
- `.github/workflows/android-apk.yml` — سير عمل GitHub Actions لبناء ملف `FAIZ-AI.apk` تلقائياً.
- `documentation/` — التوثيق المعماري وخطوات الربط الحقيقي.

---

## خطوات التشغيل والربط الحقيقي

### 1. تطبيق Android (FAIZ AI)
1. سجّل الدخول بحساب Google داخل التطبيق.
2. افتح تبويب **معلوماتي** وأضف اسم النشاط التجاري، الخدمات، الأسعار، العروض، أوقات الدوام، السياسات، والأسئلة الشائعة، ثم اضغط **حفظ معلومات العمل**.
3. يمكنك تجربة ذكاء Gemini مباشرة من تبويب **اختبار Gemini** للتحقق من قراءته لمعلوماتك بدقة.
4. افتح تبويب **واتساب** وأدخل بيانات Meta الرسمية:
   - `Phone Number ID`
   - `WhatsApp Business Account ID (WABA ID)`
   - `Meta Permanent Access Token`
   - `App Secret`
   - `Webhook Verify Token`
5. اضغط **اختبار الاتصال الحقيقي** للتحقق المباشر عبر `graph.facebook.com/v21.0`.

### 2. نشر الخادم السحابي على Google Cloud Run (للعمل 24 ساعة)
```bash
PROJECT_ID=your-gcp-project ./deployment/cloudrun-deploy.sh
```
بعد النشر:
- اضبط متغيرات البيئة السرية في Cloud Run (`GEMINI_API_KEY`, `DEFAULT_USER_ID`, `META_APP_SECRET`, `WEBHOOK_VERIFY_TOKEN`, `WHATSAPP_ACCESS_TOKEN`).
- ضع رابط `https://<YOUR_CLOUD_RUN_URL>/webhook` داخل **Meta for Developers > WhatsApp > Configuration > Webhook** واشترك في حقل `messages`.

### 3. بناء ملف FAIZ-AI.apk عبر GitHub Actions
عند رفع المشروع إلى GitHub عبر زر GitHub، سيعمل سير العمل `.github/workflows/android-apk.yml` تلقائياً لإنتاج وتحميل `FAIZ-AI.apk` من تبويب **Actions > Artifacts**.

> تنبيه أمني: لا تقم أبداً برفع ملفات `.env` أو مفاتيح Gemini أو WhatsApp Access Token إلى GitHub.
