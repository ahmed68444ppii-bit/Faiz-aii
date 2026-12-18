# التوثيق المعماري والأمني — FAIZ AI

## 1. عزل البيانات (Multi-Tenant Isolation)
- جميع بيانات كل صاحب عمل محفوظة تحت المسار `/users/{userId}/...` في Cloud Firestore.
- تتحقق قواعد `firestore.rules` من أن `request.auth != null && request.auth.uid == userId` في كل عملية قراءة أو كتابة.
- كل عميل يملك وثيقة مستقلة تحت `/users/{userId}/customers/{customerId}` ومحادثة معزولة تحت `messages/{messageId}` بحيث لا تختلط سياقات المحادثات بين العملاء أبداً.

## 2. أمان خادم Cloud Run و Meta Webhook
- يتحقق الخادم من ترويسة `X-Hub-Signature-256` باستخدام HMAC-SHA256 ومفتاح `META_APP_SECRET`.
- يمنع تكرار معالجة الرسائل عبر `processedMessages/{whatsappMessageId}` باستخدام Firestore Transaction.
- يعيد المحاولة بأمان عند أخطاء الشبكة أو أخطاء 429/5xx مع التوقف الفوري عند أخطاء 4xx غير القابلة للإعادة.

## 3. سياسات Meta و WhatsApp Business
- يدعم النظام نافذة خدمة العملاء (24 ساعة) وإرسال الردود التلقائية أو اليدوية فقط للعملاء المتفاعلين.
- يحفظ موافقة/إيقاف الذكاء الاصطناعي لكل عميل على حدة (`aiPaused`) مع دعم التحويل للتدخل البشري (`HANDOFF`).
- يدعم حذف بيانات العميل وسجل رسائله بالكامل عند الطلب التزاماً بالخصوصية.
