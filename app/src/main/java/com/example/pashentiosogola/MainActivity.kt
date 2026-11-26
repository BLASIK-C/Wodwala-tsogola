package com.example.pashentiosogola

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pashentiosogola.alarm.AlarmController
import com.example.pashentiosogola.alarm.AppLifecycleTracker
import com.example.pashentiosogola.ui.MainScaffold
import com.example.pashentiosogola.ui.MedicationViewModel
import com.example.pashentiosogola.ui.theme.PashentiOsogolaTheme

class MainActivity : ComponentActivity() {

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission granted or denied handled
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Track application lifecycle state
        AppLifecycleTracker.register(application)

        // Create notification channel for top-of-screen heads-up alerts
        AlarmController.createNotificationChannel(this)

        // Request POST_NOTIFICATIONS runtime permission on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Request EXACT ALARM permission on Android 12+ (API 31+) if not already granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager?.canScheduleExactAlarms() == false) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // Request FULL SCREEN INTENT permission on Android 14+ (API 34+) if not granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager?.canUseFullScreenIntent() == false) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        setContent {
            val viewModel: MedicationViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsState()
            val darkTheme = when (themeMode) {
                "Light Mode" -> false
                "Dark Mode" -> true
                else -> isSystemInDarkTheme()
            }
            PashentiOsogolaTheme(darkTheme = darkTheme) {
                MainScaffold(viewModel = viewModel)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewMainScaffold() {
    val viewModel: MedicationViewModel = viewModel()
    val themeMode by viewModel.themeMode.collectAsState()
    val darkTheme = when (themeMode) {
        "Light Mode" -> false
        "Dark Mode" -> true
        else -> isSystemInDarkTheme()
    }
    PashentiOsogolaTheme(darkTheme = darkTheme) {
        MainScaffold(viewModel = viewModel)
    }
}
