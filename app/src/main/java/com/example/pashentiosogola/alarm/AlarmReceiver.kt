package com.example.pashentiosogola.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val medId = intent.getStringExtra("MED_ID") ?: ""
        val medName = intent.getStringExtra("MED_NAME") ?: "Medication"
        val medDosage = intent.getStringExtra("MED_DOSAGE") ?: ""
        val medTime = intent.getStringExtra("MED_TIME") ?: ""
        val medInstructions = intent.getStringExtra("MED_INSTRUCTIONS") ?: ""

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            this.action = action
            putExtra("MED_ID", medId)
            putExtra("MED_NAME", medName)
            putExtra("MED_DOSAGE", medDosage)
            putExtra("MED_TIME", medTime)
            putExtra("MED_INSTRUCTIONS", medInstructions)
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback to direct handling if service start fails
            AlarmController.sendHeadsUpNotification(context, medId, medName, medDosage, medTime, medInstructions)
            AlarmController.playAlarm(context)
            try {
                val alertIntent = Intent(context, AlarmAlertActivity::class.java).apply {
                    putExtra("MED_ID", medId)
                    putExtra("MED_NAME", medName)
                    putExtra("MED_DOSAGE", medDosage)
                    putExtra("MED_TIME", medTime)
                    putExtra("MED_INSTRUCTIONS", medInstructions)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
                context.startActivity(alertIntent)
            } catch (se: Exception) {
                se.printStackTrace()
            }
        }
    }
}
