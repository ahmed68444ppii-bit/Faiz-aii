package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class WhatsAppVerificationResult(
    val success: Boolean,
    val verifiedName: String = "",
    val displayPhoneNumber: String = "",
    val qualityRating: String = "",
    val errorMessage: String = ""
)

data class WhatsAppSendResult(
    val success: Boolean,
    val messageId: String = "",
    val errorMessage: String = ""
)

data class BackendHealthResult(
    val healthy: Boolean,
    val statusText: String = "",
    val errorMessage: String = ""
)

data class LinkedPairingResult(
    val success: Boolean,
    val status: String = "",
    val pairingCode: String = "",
    val phoneNumber: String = "",
    val deviceName: String = "",
    val lastError: String = "",
    val errorMessage: String = ""
)

class WhatsAppCloudClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val pairingClient = client.newBuilder()
        .readTimeout(50, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val graphVersion = "v21.0"

    suspend fun verifyConnection(
        phoneNumberId: String,
        accessToken: String
    ): WhatsAppVerificationResult = withContext(Dispatchers.IO) {
        val cleanPhoneId = phoneNumberId.trim()
        val cleanToken = accessToken.trim()
        if (cleanPhoneId.isBlank() || cleanToken.isBlank()) {
            return@withContext WhatsAppVerificationResult(
                success = false,
                errorMessage = "يرجى إدخال Phone Number ID و Access Token أولاً."
            )
        }
        try {
            val url = "https://graph.facebook.com/$graphVersion/$cleanPhoneId?fields=display_phone_number,verified_name,quality_rating,code_verification_status"
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Authorization", "Bearer $cleanToken")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    WhatsAppVerificationResult(
                        success = true,
                        verifiedName = json.optString("verified_name", ""),
                        displayPhoneNumber = json.optString("display_phone_number", ""),
                        qualityRating = json.optString("quality_rating", "")
                    )
                } else {
                    val errorMsg = parseGraphError(bodyStr, response.code)
                    WhatsAppVerificationResult(
                        success = false,
                        errorMessage = errorMsg
                    )
                }
            }
        } catch (e: Exception) {
            WhatsAppVerificationResult(
                success = false,
                errorMessage = "تعذر الاتصال بخوادم Meta WhatsApp API: ${e.localizedMessage ?: "خطأ غير معروف"}"
            )
        }
    }

    suspend fun sendTextMessage(
        phoneNumberId: String,
        accessToken: String,
        recipientPhone: String,
        text: String
    ): WhatsAppSendResult = withContext(Dispatchers.IO) {
        val cleanPhoneId = phoneNumberId.trim()
        val cleanToken = accessToken.trim()
        val cleanRecipient = recipientPhone.replace(Regex("[^0-9]"), "")

        if (cleanPhoneId.isBlank() || cleanToken.isBlank()) {
            return@withContext WhatsAppSendResult(
                success = false,
                errorMessage = "بيانات ربط WhatsApp Cloud API غير مكتملة."
            )
        }
        if (cleanRecipient.length < 7) {
            return@withContext WhatsAppSendResult(
                success = false,
                errorMessage = "رقم المستلم غير صالح لإرسال رسالة واتساب."
            )
        }
        try {
            val payload = JSONObject().apply {
                put("messaging_product", "whatsapp")
                put("recipient_type", "individual")
                put("to", cleanRecipient)
                put("type", "text")
                put("text", JSONObject().apply {
                    put("preview_url", false)
                    put("body", text)
                })
            }

            val url = "https://graph.facebook.com/$graphVersion/$cleanPhoneId/messages"
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $cleanToken")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    val messages = json.optJSONArray("messages")
                    val wamid = if (messages != null && messages.length() > 0) {
                        messages.getJSONObject(0).optString("id", "")
                    } else ""
                    WhatsAppSendResult(success = true, messageId = wamid)
                } else {
                    WhatsAppSendResult(
                        success = false,
                        errorMessage = parseGraphError(bodyStr, response.code)
                    )
                }
            }
        } catch (e: Exception) {
            WhatsAppSendResult(
                success = false,
                errorMessage = "فشل إرسال رسالة واتساب: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            )
        }
    }

    suspend fun requestLinkedDevicePairing(
        backendUrl: String,
        idToken: String,
        phoneNumber: String
    ): LinkedPairingResult = withContext(Dispatchers.IO) {
        val base = normalizeBackendBaseUrl(backendUrl)
            ?: return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "يرجى إدخال رابط خادم FAIZ AI الصحيح (يبدأ بـ https://) أولاً."
            )
        if (idToken.isBlank()) {
            return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "يرجى تسجيل الدخول بحساب Google أولاً."
            )
        }
        try {
            val payload = JSONObject().apply {
                put("phoneNumber", phoneNumber.trim())
            }
            val request = Request.Builder()
                .url("$base/api/linked-device/pair")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .build()

            pairingClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    LinkedPairingResult(
                        success = true,
                        status = json.optString("status", "PAIRING_PENDING"),
                        pairingCode = json.optString("pairingCode", ""),
                        phoneNumber = json.optString("phoneNumber", phoneNumber),
                        deviceName = json.optString("deviceName", "")
                    )
                } else {
                    LinkedPairingResult(
                        success = false,
                        errorMessage = parseBackendError(bodyStr, response.code)
                    )
                }
            }
        } catch (e: Exception) {
            LinkedPairingResult(
                success = false,
                errorMessage = "تعذر الاتصال بخادم ربط واتساب: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            )
        }
    }

    suspend fun getLinkedDeviceStatus(
        backendUrl: String,
        idToken: String
    ): LinkedPairingResult = withContext(Dispatchers.IO) {
        val base = normalizeBackendBaseUrl(backendUrl)
            ?: return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "رابط خادم FAIZ AI غير مضبوط."
            )
        if (idToken.isBlank()) {
            return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "يرجى تسجيل الدخول بحساب Google أولاً."
            )
        }
        try {
            val request = Request.Builder()
                .url("$base/api/linked-device/status")
                .get()
                .addHeader("Authorization", "Bearer $idToken")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    LinkedPairingResult(
                        success = true,
                        status = json.optString("status", "DISCONNECTED"),
                        pairingCode = json.optString("pairingCode", ""),
                        phoneNumber = json.optString("phoneNumber", ""),
                        deviceName = json.optString("deviceName", ""),
                        lastError = json.optString("lastError", "")
                    )
                } else {
                    LinkedPairingResult(
                        success = false,
                        errorMessage = parseBackendError(bodyStr, response.code)
                    )
                }
            }
        } catch (e: Exception) {
            LinkedPairingResult(
                success = false,
                errorMessage = "تعذر فحص حالة الربط: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            )
        }
    }

    suspend fun disconnectLinkedDevice(
        backendUrl: String,
        idToken: String
    ): LinkedPairingResult = withContext(Dispatchers.IO) {
        val base = normalizeBackendBaseUrl(backendUrl)
            ?: return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "رابط خادم FAIZ AI غير مضبوط."
            )
        if (idToken.isBlank()) {
            return@withContext LinkedPairingResult(
                success = false,
                errorMessage = "يرجى تسجيل الدخول بحساب Google أولاً."
            )
        }
        try {
            val request = Request.Builder()
                .url("$base/api/linked-device/disconnect")
                .post("{}".toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    LinkedPairingResult(success = true, status = "DISCONNECTED")
                } else {
                    LinkedPairingResult(
                        success = false,
                        errorMessage = parseBackendError(bodyStr, response.code)
                    )
                }
            }
        } catch (e: Exception) {
            LinkedPairingResult(
                success = false,
                errorMessage = "تعذر إلغاء ربط الجهاز: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            )
        }
    }

    suspend fun sendLinkedDeviceText(
        backendUrl: String,
        idToken: String,
        recipientPhone: String,
        text: String
    ): WhatsAppSendResult = withContext(Dispatchers.IO) {
        val base = normalizeBackendBaseUrl(backendUrl)
            ?: return@withContext WhatsAppSendResult(
                success = false,
                errorMessage = "رابط خادم FAIZ AI غير مضبوط."
            )
        if (idToken.isBlank()) {
            return@withContext WhatsAppSendResult(
                success = false,
                errorMessage = "يرجى تسجيل الدخول بحساب Google أولاً."
            )
        }
        val cleanRecipient = recipientPhone.replace(Regex("[^0-9]"), "")
        if (cleanRecipient.length < 7) {
            return@withContext WhatsAppSendResult(
                success = false,
                errorMessage = "رقم المستلم غير صالح لإرسال رسالة واتساب."
            )
        }
        try {
            val payload = JSONObject().apply {
                put("to", cleanRecipient)
                put("text", text)
            }
            val request = Request.Builder()
                .url("$base/api/linked-device/send")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    WhatsAppSendResult(
                        success = true,
                        messageId = json.optString("messageId", "linked_sent")
                    )
                } else {
                    WhatsAppSendResult(
                        success = false,
                        errorMessage = parseBackendError(bodyStr, response.code)
                    )
                }
            }
        } catch (e: Exception) {
            WhatsAppSendResult(
                success = false,
                errorMessage = "فشل الإرسال عبر الجهاز المرتبط: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            )
        }
    }

    suspend fun checkCloudRunHealth(backendUrl: String): BackendHealthResult = withContext(Dispatchers.IO) {
        val base = normalizeBackendBaseUrl(backendUrl)
            ?: return@withContext BackendHealthResult(
                healthy = false,
                errorMessage = "يرجى إدخال رابط خادم Cloud Run صحيح يبدأ بـ https://"
            )
        try {
            val request = Request.Builder()
                .url("$base/health")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    BackendHealthResult(healthy = true, statusText = bodyStr.ifBlank { "OK" })
                } else {
                    BackendHealthResult(
                        healthy = false,
                        errorMessage = "استجاب الخادم برمز ${response.code}"
                    )
                }
            }
        } catch (e: Exception) {
            BackendHealthResult(
                healthy = false,
                errorMessage = "تعذر الوصول إلى خادم Cloud Run: ${e.localizedMessage ?: "خطأ اتصال"}"
            )
        }
    }

    private fun normalizeBackendBaseUrl(backendUrl: String): String? {
        val base = backendUrl.trim().trimEnd('/')
        if (base.isBlank() || (!base.startsWith("https://") && !base.startsWith("http://"))) {
            return null
        }
        return base
    }

    private fun parseBackendError(bodyStr: String, statusCode: Int): String {
        return try {
            val msg = JSONObject(bodyStr).optString("error", "").trim()
            if (msg.isNotBlank()) msg else "خطأ من الخادم ($statusCode)"
        } catch (_: Exception) {
            "خطأ HTTP $statusCode من خادم FAIZ AI"
        }
    }

    private fun parseGraphError(bodyStr: String, statusCode: Int): String {
        return try {
            val errObj = JSONObject(bodyStr).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            val userMsg = errObj?.optString("error_user_msg").orEmpty()
            val code = errObj?.optInt("code", statusCode) ?: statusCode
            val detail = userMsg.ifBlank { msg }
            if (detail.isNotBlank()) "خطأ Meta API ($code): $detail" else "خطأ HTTP $statusCode"
        } catch (_: Exception) {
            "خطأ HTTP $statusCode من Meta Graph API"
        }
    }
}
