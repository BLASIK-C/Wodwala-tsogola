package com.example.pashentiosogola.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.pashentiosogola.MainActivity
import com.example.pashentiosogola.R
import com.example.pashentiosogola.data.db.MedicationRepository

object AlarmController {
    const val CHANNEL_ID = "medication_alarm_heads_up_v6"
    const val MISSED_CHANNEL_ID = "missed_medications_channel_v2"
    const val NOTIFICATION_ID = 1001

    const val ACTION_TAKE_NOW = "com.example.pashentiosogola.ACTION_TAKE_NOW"
    const val ACTION_SNOOZE = "com.example.pashentiosogola.ACTION_SNOOZE"
    const val ACTION_DISMISS = "com.example.pashentiosogola.ACTION_DISMISS"

    private var mediaPlayer: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    var isAlarmPlaying: Boolean = false
        private set

    fun getAlarmToneUri(context: Context, tone: String?): Uri {
        return when (tone) {
            "Default Notification" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            "Gentle Chime" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            "Classic Beep" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            "Marimba Chime" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            "Digital Buzzer" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: Settings.System.DEFAULT_RINGTONE_URI
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

            val headsUpChannel = NotificationChannel(
                CHANNEL_ID,
                "Medication Alarms & Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority heads-up alerts and reminders"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000)
                setSound(null, null) // Silent channel sound so audio plays cleanly via MediaPlayer
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            notificationManager?.createNotificationChannel(headsUpChannel)

            val missedChannel = NotificationChannel(
                MISSED_CHANNEL_ID,
                "Missed Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Persistent notifications for missed medication doses"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(missedChannel)
        }
    }

    fun buildHeadsUpNotification(
        context: Context,
        medId: String,
        medName: String,
        medDosage: String,
        medTime: String,
        medInstructions: String
    ): Notification {
        createNotificationChannel(context)

        val fullScreenIntent = Intent(context, AlarmAlertActivity::class.java).apply {
            putExtra("MED_ID", medId)
            putExtra("MED_NAME", medName)
            putExtra("MED_DOSAGE", medDosage)
            putExtra("MED_TIME", medTime)
            putExtra("MED_INSTRUCTIONS", medInstructions)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            medId.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takeNowIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TAKE_NOW
            putExtra("MED_ID", medId)
            putExtra("MED_NAME", medName)
        }
        val takeNowPendingIntent = PendingIntent.getBroadcast(
            context,
            medId.hashCode() + 101,
            takeNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("MED_ID", medId)
            putExtra("MED_NAME", medName)
            putExtra("MED_DOSAGE", medDosage)
            putExtra("MED_TIME", medTime)
            putExtra("MED_INSTRUCTIONS", medInstructions)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            medId.hashCode() + 202,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = buildString {
            append("Scheduled: $medTime")
            if (medDosage.isNotBlank()) append(" • Dosage: $medDosage")
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wodwala_logo)
            .setContentTitle("🚨 Medication Reminder: $medName")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "$contentText\n${if (medInstructions.isNotBlank()) "Instructions: $medInstructions\n" else ""}Choose an action below:"
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(null)
            .setVibrate(longArrayOf(0, 1000, 500, 1000))
            .setFullScreenIntent(contentPendingIntent, true)
            .setContentIntent(contentPendingIntent)
            .addAction(R.drawable.ic_wodwala_logo, "✓ TAKE NOW", takeNowPendingIntent)
            .addAction(R.drawable.ic_wodwala_logo, "⏰ SNOOZE", snoozePendingIntent)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
    }

    fun sendHeadsUpNotification(
        context: Context,
        medId: String,
        medName: String,
        medDosage: String,
        medTime: String,
        medInstructions: String
    ) {
        try {
            val notification = buildHeadsUpNotification(
                context, medId, medName, medDosage, medTime, medInstructions
            )
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Auto-dismisses the top heads-up notification banner after specified milliseconds (default 3.5s).
     * The alarm ringtone and reminder screen remain active waiting for user input.
     */
    fun scheduleAutoDismissNotification(context: Context, delayMillis: Long = 3500L) {
        handler.postDelayed({
            cancelNotification(context)
        }, delayMillis)
    }

    /**
     * Posts a swipeable missed dose notification at the top of the screen (like WhatsApp missed messages).
     * The user can slide it sideways to remove it whenever they want.
     */
    fun sendMissedDoseNotification(
        context: Context,
        medId: String,
        medName: String,
        medTime: String,
        medDosage: String
    ) {
        try {
            createNotificationChannel(context)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                medId.hashCode() + 700,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_wodwala_logo)
                .setContentTitle("⚠️ Missed Dose: $medName")
                .setContentText("Scheduled at $medTime${if (medDosage.isNotBlank()) " • $medDosage" else ""}. Slide sideways to clear.")
                .setStyle(NotificationCompat.BigTextStyle().bigText(
                    "You missed your scheduled dose of $medName at $medTime. Tap to open the app and log it when taken."
                ))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setOngoing(false) // Swipeable sideways like WhatsApp notifications!
                .setContentIntent(openPendingIntent)
                .build()

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(medId.hashCode() + 9000, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun playAlarm(context: Context, tone: String? = null) {
        try {
            stopAudioOnly()

            val repository = MedicationRepository(context)
            val settings = repository.loadSettings()
            val soundEnabled = settings["soundEnabled"] as? Boolean ?: true
            val vibrationEnabled = settings["vibrationEnabled"] as? Boolean ?: true
            val effectiveTone = tone ?: (settings["alarmTone"] as? String ?: "Default Alarm")

            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0
                val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 7
                if (currentVol <= 0) {
                    audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, (maxVol * 0.8).toInt(), 0)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            try {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                @Suppress("DEPRECATION")
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK or
                            PowerManager.ACQUIRE_CAUSES_WAKEUP or
                            PowerManager.ON_AFTER_RELEASE,
                    "WodwalaOtsogola:AlarmLock"
                )
                wakeLock?.acquire(3 * 60 * 1000L)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            if (vibrationEnabled) {
                try {
                    @Suppress("DEPRECATION")
                    vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    val pattern = longArrayOf(0, 1000, 800, 1000, 800)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(pattern, 0)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            if (soundEnabled) {
                var started = false
                val urisToTry = listOfNotNull(
                    getAlarmToneUri(context, effectiveTone),
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    Settings.System.DEFAULT_RINGTONE_URI,
                    Settings.System.DEFAULT_NOTIFICATION_URI
                )

                for (soundUri in urisToTry) {
                    try {
                        val player = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED)
                                    .build()
                            )
                            setDataSource(context.applicationContext, soundUri)
                            isLooping = true
                            prepare()
                            start()
                        }
                        mediaPlayer = player
                        started = true
                        break
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                if (!started) {
                    for (soundUri in urisToTry) {
                        try {
                            val rt = RingtoneManager.getRingtone(context.applicationContext, soundUri)
                            if (rt != null) {
                                rt.audioAttributes = AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED)
                                    .build()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    rt.isLooping = true
                                }
                                rt.play()
                                ringtone = rt
                                break
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }

            isAlarmPlaying = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopAudioOnly() {
        try {
            mediaPlayer?.stop()
        } catch (e: Exception) {}
        try {
            mediaPlayer?.reset()
            mediaPlayer?.release()
        } catch (e: Exception) {}
        mediaPlayer = null

        try {
            ringtone?.stop()
        } catch (e: Exception) {}
        ringtone = null

        try {
            vibrator?.cancel()
        } catch (e: Exception) {}
        vibrator = null

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {}
        wakeLock = null

        isAlarmPlaying = false
    }

    fun stopAlarm(context: Context) {
        stopAudioOnly()
        cancelNotification(context)
    }

    fun cancelNotification(context: Context) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
