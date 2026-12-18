package com.example.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val CUSTOM_PREFS = "faiz_appcheck_prefs"
private const val KEY_CUSTOM_DEBUG_ENABLED = "custom_debug_enabled"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"

const val FIREBASE_APP_CHECK_CONSOLE_URL =
    "https://console.firebase.google.com/project/gen-lang-client-0085737492/appcheck/apps"

@Volatile
private var appCheckConfigured: Boolean = false

@Volatile
private var activeProviderLabel: String = "لم يُهيأ بعد"

fun isAppCheckConfigured(): Boolean = appCheckConfigured

fun getActiveAppCheckProviderLabel(): String = activeProviderLabel

private fun customPrefs(context: Context) =
    context.applicationContext.getSharedPreferences(CUSTOM_PREFS, Context.MODE_PRIVATE)

fun isCustomDebugTokenEnabled(context: Context): Boolean =
    customPrefs(context).getBoolean(KEY_CUSTOM_DEBUG_ENABLED, false)

fun getOrCreateDeviceDebugToken(context: Context): String {
    val prefs = customPrefs(context)
    val existing = prefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)?.trim()
    if (!existing.isNullOrEmpty()) return existing
    val created = UUID.randomUUID().toString()
    prefs.edit().putString(KEY_CUSTOM_DEBUG_TOKEN, created).commit()
    return created
}

fun enableCustomDebugToken(context: Context): String {
    val token = getOrCreateDeviceDebugToken(context)
    customPrefs(context).edit()
        .putBoolean(KEY_CUSTOM_DEBUG_ENABLED, true)
        .putString(KEY_CUSTOM_DEBUG_TOKEN, token)
        .commit()
    writeDebugSecretToFirebaseStore(context, token)
    return token
}

fun disableCustomDebugToken(context: Context) {
    customPrefs(context).edit()
        .putBoolean(KEY_CUSTOM_DEBUG_ENABLED, false)
        .commit()
}

private fun writeDebugSecretToFirebaseStore(context: Context, token: String) {
    runCatching {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context) ?: return
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX${app.persistenceKey}",
            Context.MODE_PRIVATE
        )
        // Synchronous commit required before DebugAppCheckProviderFactory initializes
        prefs.edit()
            .putString(DEBUG_SECRET_KEY, token)
            .commit()
    }.onFailure { err ->
        Log.e(TAG, "Failed writing debug token to Firebase store", err)
    }
}

fun openFirebaseAppCheckConsole(context: Context) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(FIREBASE_APP_CHECK_CONSOLE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure { err ->
        Log.e(TAG, "Failed to open Firebase App Check console URL", err)
    }
}

private fun isLikelyEmulator(): Boolean {
    return (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
        Build.FINGERPRINT.startsWith("generic") ||
        Build.FINGERPRINT.startsWith("unknown") ||
        Build.HARDWARE.contains("goldfish") ||
        Build.HARDWARE.contains("ranchu") ||
        Build.MODEL.contains("google_sdk") ||
        Build.MODEL.contains("Emulator") ||
        Build.MODEL.contains("Android SDK built for") ||
        Build.MANUFACTURER.contains("Genymotion") ||
        Build.PRODUCT.contains("sdk_gphone") ||
        Build.PRODUCT.contains("google_sdk") ||
        Build.PRODUCT.contains("vbox86p") ||
        Build.PRODUCT.contains("emulator") ||
        Build.PRODUCT.contains("simulator") ||
        Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
    if (resId == 0) return null
    val siteKey = context.getString(resId)
    return siteKey.takeIf { it.isNotBlank() }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    if (appCheckConfigured && intent?.getStringExtra(DEBUG_TOKEN_EXTRA).isNullOrEmpty()) {
        return
    }
    try {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        if (app == null) {
            Log.e(TAG, "FirebaseApp failed to initialize; skipping App Check setup.")
            return
        }

        // Priority 1: Launch Intent debug token (AI Studio streaming emulator)
        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (BuildConfig.DEBUG && !intentDebugToken.isNullOrEmpty()) {
            writeDebugSecretToFirebaseStore(context, intentDebugToken)
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug Token (Emulator Intent)"
            appCheckConfigured = true
            Log.d(TAG, "App Check debug secret configured from Intent extra.")
            return
        }

        // Priority 2: User-enabled device debug token for physical phones (registered in Firebase Console)
        if (isCustomDebugTokenEnabled(context)) {
            val savedToken = getOrCreateDeviceDebugToken(context)
            writeDebugSecretToFirebaseStore(context, savedToken)
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug Token (مفعّل يدوياً للجهاز)"
            appCheckConfigured = true
            Log.d(TAG, "Custom device DebugAppCheckProviderFactory installed.")
            return
        }

        // Priority 3: Standard reCAPTCHA Enterprise on physical devices (or Release builds)
        val siteKey = resolveRecaptchaSiteKey(context)
        if (!isLikelyEmulator() && siteKey != null) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            activeProviderLabel = "reCAPTCHA Enterprise"
            appCheckConfigured = true
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            return
        }

        // Priority 4: Debug fallback on emulators or when recaptcha_site_key is unavailable
        if (BuildConfig.DEBUG) {
            val localToken = getOrCreateDeviceDebugToken(context)
            writeDebugSecretToFirebaseStore(context, localToken)
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug Token (تلقائي)"
            appCheckConfigured = true
            Log.w(TAG, "Fallback DebugAppCheckProviderFactory installed.")
        } else {
            activeProviderLabel = "غير متوفر (مفتاح reCAPTCHA مفقود)"
            Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
        }
    } catch (t: Throwable) {
        activeProviderLabel = "خطأ في التهيئة: ${t.localizedMessage}"
        Log.e(TAG, "Failed to initialize Firebase App Check", t)
    }
}
