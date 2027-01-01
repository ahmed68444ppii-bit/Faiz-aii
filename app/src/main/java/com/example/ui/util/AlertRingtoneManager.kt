package com.example.ui.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AlertConfig
import com.example.data.model.AlertToneType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "AlertRingtoneManager"
private const val CHANNEL_ID = "faiz_receipt_alerts"
private const val NOTIFICATION_ID = 9027

class AlertRingtoneManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ringJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private val _activeReceiptId = MutableStateFlow<String?>(null)
    val activeReceiptId: StateFlow<String?> = _activeReceiptId.asStateFlow()

    fun triggerReceiptAlert(
        receiptId: String,
        customerName: String,
        serviceName: String,
        amountText: String,
        config: AlertConfig
    ) {
        if (!config.enabled) return
        if (_activeReceiptId.value == receiptId && _isRinging.value) return

        stopRinging()
        _activeReceiptId.value = receiptId
        _isRinging.value = true

        postNotification(customerName, serviceName, amountText)

        ringJob = scope.launch {
            val repeats = config.repeatCount.coerceIn(1, 20)
            val ringMs = (config.ringDurationSec.coerceIn(5, 600)) * 1000L
            val pauseMs = (config.pauseDurationSec.coerceIn(0, 600)) * 1000L

            for (cycle in 1..repeats) {
                if (!isActive || !_isRinging.value) break
                startToneAndVibration(config)
                delay(ringMs)
                stopToneAndVibration()
                if (cycle < repeats && pauseMs > 0L && isActive && _isRinging.value) {
                    delay(pauseMs)
                }
            }
            _isRinging.value = false
        }
    }

    fun testRing(config: AlertConfig) {
        triggerReceiptAlert(
            receiptId = "test_${System.currentTimeMillis()}",
            customerName = "اختبار التنبيه",
            serviceName = "تنبيه وصول إيصال دفع",
            amountText = "100",
            config = config.copy(ringDurationSec = 6, pauseDurationSec = 0, repeatCount = 1, enabled = true)
        )
    }

    fun stopRinging() {
        ringJob?.cancel()
        ringJob = null
        stopToneAndVibration()
        _isRinging.value = false
        _activeReceiptId.value = null
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }

    private fun startToneAndVibration(config: AlertConfig) {
        stopToneAndVibration()
        val toneUri = when (config.toneEnum()) {
            AlertToneType.ALARM, AlertToneType.CUSTOM_LOUD ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            AlertToneType.RINGTONE ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            AlertToneType.NOTIFICATION ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (toneUri != null) {
            runCatching {
                val vol = (config.volumePercent.coerceIn(0, 100) / 100f)
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(appContext, toneUri)
                    isLooping = true
                    setVolume(vol, vol)
                    prepare()
                    start()
                }
                mediaPlayer = player
            }.onFailure { err ->
                Log.w(TAG, "Unable to play alert tone", err)
            }
        }

        if (config.vibrationEnabled) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator != null && vibrator.hasVibrator()) {
                    val pattern = longArrayOf(0, 600, 400, 600, 400)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(pattern, 0)
                    }
                }
            }
        }
    }

    private fun stopToneAndVibration() {
        runCatching {
            mediaPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        mediaPlayer = null

        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        }
    }

    private fun postNotification(customerName: String, serviceName: String, amountText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    appContext.getString(R.string.receipt_alert_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = appContext.getString(R.string.receipt_alert_channel_desc)
                    enableVibration(true)
                }
                nm.createNotificationChannel(ch)
            }
            val notif = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("وصل إيصال دفع جديد من $customerName")
                .setContentText("$serviceName • المبلغ: $amountText")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notif)
        }
    }
}
