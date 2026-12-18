package com.example.data.whatsapp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "DirectWhatsAppPrefs"
private const val PREFS_NAME = "faiz_direct_whatsapp_prefs"

private const val KEY_AUTO_REPLY_ENABLED = "auto_reply_enabled"
private const val KEY_REPLY_WHATSAPP_PERSONAL = "reply_whatsapp_personal"
private const val KEY_REPLY_WHATSAPP_BUSINESS = "reply_whatsapp_business"
private const val KEY_IGNORE_GROUPS = "ignore_groups"
private const val KEY_COOLDOWN_SECONDS = "cooldown_seconds"
private const val KEY_REPLIED_COUNT = "replied_count"
private const val KEY_LAST_SENDER = "last_sender"
private const val KEY_LAST_REPLY_PREVIEW = "last_reply_preview"
private const val KEY_LAST_REPLY_TIME = "last_reply_time"
private const val KEY_LAST_ERROR = "last_error"

const val PKG_WHATSAPP_PERSONAL = "com.whatsapp"
const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

data class DirectWhatsAppState(
    val permissionGranted: Boolean = false,
    val serviceBound: Boolean = false,
    val autoReplyEnabled: Boolean = true,
    val replyWhatsAppPersonal: Boolean = true,
    val replyWhatsAppBusiness: Boolean = true,
    val ignoreGroups: Boolean = true,
    val cooldownSeconds: Int = 4,
    val repliedCount: Int = 0,
    val lastSenderName: String = "",
    val lastReplyPreview: String = "",
    val lastReplyTimeMillis: Long = 0L,
    val lastError: String = ""
)

object DirectWhatsAppPrefs {

    private val _state = MutableStateFlow(DirectWhatsAppState())
    val state: StateFlow<DirectWhatsAppState> = _state.asStateFlow()

    @Volatile
    private var serviceBound: Boolean = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refresh(context: Context): DirectWhatsAppState {
        val p = prefs(context)
        val granted = isNotificationListenerGranted(context)
        val snapshot = DirectWhatsAppState(
            permissionGranted = granted,
            serviceBound = serviceBound && granted,
            autoReplyEnabled = p.getBoolean(KEY_AUTO_REPLY_ENABLED, true),
            replyWhatsAppPersonal = p.getBoolean(KEY_REPLY_WHATSAPP_PERSONAL, true),
            replyWhatsAppBusiness = p.getBoolean(KEY_REPLY_WHATSAPP_BUSINESS, true),
            ignoreGroups = p.getBoolean(KEY_IGNORE_GROUPS, true),
            cooldownSeconds = p.getInt(KEY_COOLDOWN_SECONDS, 4).coerceIn(0, 60),
            repliedCount = p.getInt(KEY_REPLIED_COUNT, 0),
            lastSenderName = p.getString(KEY_LAST_SENDER, "").orEmpty(),
            lastReplyPreview = p.getString(KEY_LAST_REPLY_PREVIEW, "").orEmpty(),
            lastReplyTimeMillis = p.getLong(KEY_LAST_REPLY_TIME, 0L),
            lastError = p.getString(KEY_LAST_ERROR, "").orEmpty()
        )
        _state.value = snapshot
        return snapshot
    }

    fun setServiceBound(context: Context, bound: Boolean) {
        serviceBound = bound
        refresh(context)
    }

    fun setAutoReplyEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_AUTO_REPLY_ENABLED, enabled)
            .apply()
        refresh(context)
    }

    fun setReplyWhatsAppPersonal(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_REPLY_WHATSAPP_PERSONAL, enabled)
            .apply()
        refresh(context)
    }

    fun setReplyWhatsAppBusiness(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_REPLY_WHATSAPP_BUSINESS, enabled)
            .apply()
        refresh(context)
    }

    fun setIgnoreGroups(context: Context, ignore: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_IGNORE_GROUPS, ignore)
            .apply()
        refresh(context)
    }

    fun recordReplySuccess(context: Context, senderName: String, replyPreview: String) {
        val p = prefs(context)
        val nextCount = p.getInt(KEY_REPLIED_COUNT, 0) + 1
        p.edit()
            .putInt(KEY_REPLIED_COUNT, nextCount)
            .putString(KEY_LAST_SENDER, senderName.take(80))
            .putString(KEY_LAST_REPLY_PREVIEW, replyPreview.take(180))
            .putLong(KEY_LAST_REPLY_TIME, System.currentTimeMillis())
            .putString(KEY_LAST_ERROR, "")
            .apply()
        refresh(context)
    }

    fun recordError(context: Context, message: String) {
        prefs(context).edit()
            .putString(KEY_LAST_ERROR, message.take(300))
            .apply()
        refresh(context)
    }

    fun clearError(context: Context) {
        prefs(context).edit()
            .putString(KEY_LAST_ERROR, "")
            .apply()
        refresh(context)
    }

    fun isNotificationListenerGranted(context: Context): Boolean {
        val appContext = context.applicationContext
        val pkgName = appContext.packageName
        val enabledByCompat = runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(appContext).contains(pkgName)
        }.getOrDefault(false)
        if (enabledByCompat) return true

        val flat = runCatching {
            Settings.Secure.getString(appContext.contentResolver, "enabled_notification_listeners")
        }.getOrNull().orEmpty()
        return flat.split(':').any { entry ->
            val cn = ComponentName.unflattenFromString(entry)
            cn != null && cn.packageName == pkgName
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        try {
            // Open the main Notification Access list directly so users see FAIZ AI and restricted-setting prompts reliably
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Listener list failed, trying detail settings", e)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                            putExtra(
                                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                ComponentName(context.packageName, FaizWhatsAppListenerService::class.java.name)
                                    .flattenToString()
                            )
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                } else {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }.onFailure { fallbackErr ->
                Log.e(TAG, "Could not open notification listener settings", fallbackErr)
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
        }
    }

    fun openAppDetailsSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { e ->
            Log.w(TAG, "Failed to open app details settings", e)
        }
    }

    fun requestRebindIfGranted(context: Context) {
        if (!isNotificationListenerGranted(context)) return
        runCatching {
            NotificationListenerService.requestRebind(
                ComponentName(context.applicationContext, FaizWhatsAppListenerService::class.java)
            )
        }.onFailure { e ->
            Log.w(TAG, "requestRebind failed", e)
        }
    }
}
