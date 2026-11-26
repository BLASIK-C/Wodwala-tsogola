package com.example.pashentiosogola.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.pashentiosogola.data.db.MedicationRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        ) {
            try {
                AlarmController.createNotificationChannel(context)
                val repository = MedicationRepository(context)
                val medications = repository.loadMedications()
                for (med in medications) {
                    if (!med.isTaken) {
                        AlarmScheduler.scheduleAlarm(context, med)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
