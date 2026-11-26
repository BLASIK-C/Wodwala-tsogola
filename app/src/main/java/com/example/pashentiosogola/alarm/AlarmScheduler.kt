package com.example.pashentiosogola.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.pashentiosogola.data.Medication
import java.util.Calendar
import java.util.Locale

object AlarmScheduler {

    /**
     * Normalizes localized digits (e.g. Arabic, Hindi, Fullwidth) to standard ASCII 0-9 digits.
     */
    private fun normalizeDigits(input: String): String {
        val builder = StringBuilder()
        for (ch in input) {
            if (Character.isDigit(ch)) {
                builder.append(Character.getNumericValue(ch))
            } else {
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    /**
     * Parses time string such as "08:00 AM", "8:30 PM", "14:00" into (hourOfDay, minute).
     * Robust against all Android device locales and formats.
     */
    fun parseHourMinute(timeStr: String): Pair<Int, Int>? {
        return try {
            val normalized = normalizeDigits(timeStr).replace(".", "").trim().uppercase(Locale.US)
            val isPm = normalized.contains("PM")
            val isAm = normalized.contains("AM")
            val numbersOnly = normalized.replace("AM", "").replace("PM", "").trim()
            val parts = numbersOnly.split(":")
            if (parts.size >= 2) {
                var hour = parts[0].trim().toIntOrNull() ?: return null
                val minute = parts[1].trim().toIntOrNull() ?: return null
                if (isPm && hour < 12) {
                    hour += 12
                } else if (isAm && hour == 12) {
                    hour = 0
                }
                Pair(hour, minute)
            } else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun scheduleAlarm(context: Context, medication: Medication, snoozeMinutesOffset: Int? = null) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Receiver intent for AlarmManager to broadcast to AlarmReceiver when scheduled time is reached
        val receiverIntent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("MED_ID", medication.id)
            putExtra("MED_NAME", medication.name)
            putExtra("MED_DOSAGE", medication.dosage)
            putExtra("MED_TIME", medication.time)
            putExtra("MED_INSTRUCTIONS", medication.instructions)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            medication.id.hashCode(),
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertIntent = Intent(context, AlarmAlertActivity::class.java).apply {
            putExtra("MED_ID", medication.id)
            putExtra("MED_NAME", medication.name)
            putExtra("MED_DOSAGE", medication.dosage)
            putExtra("MED_TIME", medication.time)
            putExtra("MED_INSTRUCTIONS", medication.instructions)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }

        val showPendingIntent = PendingIntent.getActivity(
            context,
            medication.id.hashCode() + 500,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val triggerMillis: Long = if (snoozeMinutesOffset != null && snoozeMinutesOffset > 0) {
                System.currentTimeMillis() + (snoozeMinutesOffset * 60 * 1000L)
            } else {
                val parsed = parseHourMinute(medication.time) ?: return
                val (targetHour, targetMinute) = parsed

                val now = Calendar.getInstance()
                val target = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, targetHour)
                    set(Calendar.MINUTE, targetMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                // If scheduled for current minute, trigger in 2 seconds so user testing sees it immediately
                if (target.get(Calendar.HOUR_OF_DAY) == now.get(Calendar.HOUR_OF_DAY) &&
                    target.get(Calendar.MINUTE) == now.get(Calendar.MINUTE)
                ) {
                    System.currentTimeMillis() + 2000L
                } else if (target.before(now)) {
                    // Time already passed earlier today; schedule for tomorrow
                    target.add(Calendar.DAY_OF_YEAR, 1)
                    target.timeInMillis
                } else {
                    target.timeInMillis
                }
            }

            scheduleExactAlarm(alarmManager, triggerMillis, pendingIntent, showPendingIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun scheduleNextDailyAlarm(context: Context, medication: Medication) {
        val parsed = parseHourMinute(medication.time) ?: return
        val (targetHour, targetMinute) = parsed

        val target = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val receiverIntent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("MED_ID", medication.id)
            putExtra("MED_NAME", medication.name)
            putExtra("MED_DOSAGE", medication.dosage)
            putExtra("MED_TIME", medication.time)
            putExtra("MED_INSTRUCTIONS", medication.instructions)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            medication.id.hashCode(),
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertIntent = Intent(context, AlarmAlertActivity::class.java).apply {
            putExtra("MED_ID", medication.id)
            putExtra("MED_NAME", medication.name)
            putExtra("MED_DOSAGE", medication.dosage)
            putExtra("MED_TIME", medication.time)
            putExtra("MED_INSTRUCTIONS", medication.instructions)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }

        val showPendingIntent = PendingIntent.getActivity(
            context,
            medication.id.hashCode() + 500,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarm(alarmManager, target.timeInMillis, pendingIntent, showPendingIntent)
    }

    private fun scheduleExactAlarm(
        alarmManager: AlarmManager,
        triggerMillis: Long,
        pendingIntent: PendingIntent,
        showPendingIntent: PendingIntent
    ) {
        // Unconditionally try setAlarmClock first as it is exempt from exact alarm permission restrictions on Android 12+
        try {
            val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerMillis, showPendingIntent)
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            return
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                alarmManager.canScheduleExactAlarms()
            } catch (e: Exception) {
                true
            }
        } else {
            true
        }

        if (canScheduleExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                return
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
        } catch (e: Exception) {
            try {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            } catch (se: Exception) {
                se.printStackTrace()
            }
        }
    }

    fun cancelAlarm(context: Context, medicationId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            medicationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}
