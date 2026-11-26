package com.example.pashentiosogola.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.example.pashentiosogola.data.Medication
import com.example.pashentiosogola.data.db.MedicationRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val action = intent.action
        val medId = intent.getStringExtra("MED_ID") ?: ""
        val medName = intent.getStringExtra("MED_NAME") ?: "Medication"
        val medDosage = intent.getStringExtra("MED_DOSAGE") ?: ""
        val medTime = intent.getStringExtra("MED_TIME") ?: ""
        val medInstructions = intent.getStringExtra("MED_INSTRUCTIONS") ?: ""

        when (action) {
            AlarmController.ACTION_TAKE_NOW -> {
                handleTakeNow(medId)
                stopAlarmAndService()
            }
            AlarmController.ACTION_SNOOZE -> {
                handleSnooze(medId, medName, medDosage, medTime, medInstructions)
                stopAlarmAndService()
            }
            AlarmController.ACTION_DISMISS -> {
                stopAlarmAndService()
                if (medId.isNotBlank()) {
                    AlarmController.sendMissedDoseNotification(this, medId, medName, medTime, medDosage)
                }
            }
            else -> {
                // Main Scheduled Alarm Action Triggered:
                // 1. Build high-priority Heads-up / FullScreen Notification
                val notification = AlarmController.buildHeadsUpNotification(
                    context = this,
                    medId = medId,
                    medName = medName,
                    medDosage = medDosage,
                    medTime = medTime,
                    medInstructions = medInstructions
                )

                // 2. Start Foreground Service so Android OS won't kill process or audio when app is exited
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        } else {
                            0
                        }
                        if (serviceType != 0) {
                            startForeground(AlarmController.NOTIFICATION_ID, notification, serviceType)
                        } else {
                            startForeground(AlarmController.NOTIFICATION_ID, notification)
                        }
                    } else {
                        startForeground(AlarmController.NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    try {
                        startForeground(AlarmController.NOTIFICATION_ID, notification)
                    } catch (se: Exception) {
                        se.printStackTrace()
                    }
                }

                // 3. Play alarm ringtone audio & vibration with WakeLock continuously
                AlarmController.playAlarm(this)

                // 4. Auto-dismiss ONLY top notification banner after 3.5 seconds if user is inside the app
                if (AppLifecycleTracker.isAppInForeground) {
                    AlarmController.scheduleAutoDismissNotification(this, 3500L)
                }

                // 5. Automatically schedule alarm for tomorrow at the same time
                if (medId.isNotBlank() && medTime.isNotBlank()) {
                    val dummyMed = Medication(
                        id = medId,
                        name = medName,
                        dosage = medDosage,
                        time = medTime,
                        instructions = medInstructions
                    )
                    AlarmScheduler.scheduleNextDailyAlarm(this, dummyMed)
                }

                // 6. Launch full-screen AlarmAlertActivity over the lock screen / home screen
                try {
                    val alertIntent = Intent(this, AlarmAlertActivity::class.java).apply {
                        putExtra("MED_ID", medId)
                        putExtra("MED_NAME", medName)
                        putExtra("MED_DOSAGE", medDosage)
                        putExtra("MED_TIME", medTime)
                        putExtra("MED_INSTRUCTIONS", medInstructions)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    }
                    startActivity(alertIntent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // 7. Schedule missed dose notification after 90 seconds if unhandled
                Handler(Looper.getMainLooper()).postDelayed({
                    if (AlarmController.isAlarmPlaying) {
                        stopAlarmAndService()
                        AlarmController.sendMissedDoseNotification(this, medId, medName, medTime, medDosage)
                    }
                }, 90000L)
            }
        }

        return START_STICKY
    }

    private fun handleTakeNow(medId: String) {
        if (medId.isBlank()) return
        try {
            val repo = MedicationRepository(this)
            val meds = repo.loadMedications()
            val timeFormat = SimpleDateFormat("hh:mm a, MMM dd", Locale.getDefault())
            val currentTime = timeFormat.format(Date())

            val updated = meds.map {
                if (it.id == medId) {
                    val newPills = if (it.pillCount > 0) it.pillCount - 1 else it.pillCount
                    it.copy(isTaken = true, takenTimestamp = currentTime, pillCount = newPills)
                } else it
            }
            repo.saveMedications(updated)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleSnooze(medId: String, medName: String, medDosage: String, medTime: String, medInstructions: String) {
        try {
            val repo = MedicationRepository(this)
            val settings = repo.loadSettings()
            val snoozeStr = settings["snoozeTime"] as? String ?: "10 Minutes"
            val snoozeMins = snoozeStr.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 10

            val dummyMed = Medication(
                id = medId,
                name = medName,
                dosage = medDosage,
                time = medTime,
                instructions = medInstructions
            )
            AlarmScheduler.scheduleAlarm(this, dummyMed, snoozeMinutesOffset = snoozeMins)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopAlarmAndService() {
        AlarmController.stopAlarm(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        AlarmController.stopAlarm(this)
    }
}
