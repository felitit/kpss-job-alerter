package com.kpss.balikesir

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kpss.balikesir.ui.nav.AppNavHost
import com.kpss.balikesir.ui.theme.KpssTheme

class MainActivity : ComponentActivity() {

    private var pendingIlanId by mutableStateOf<String?>(null)

    private var notificationsOff by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Bayrak yalnizca kullanici yanit verdikten sonra yazilir.
            prefs().edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
            refreshNotificationState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Klavye acilinca pencere kaydirilmasin; Compose ime inset'i ile icerigi kendisi ayarlar.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val fromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !fromHistory) {
            pendingIlanId = readIlanId(intent)
        }

        setContent {
            var bannerDismissed by rememberSaveable { mutableStateOf(false) }
            KpssTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavHost(
                        pendingIlanId = pendingIlanId,
                        onPendingConsumed = ::consumePendingIlan,
                        notificationsOff = notificationsOff && !bannerDismissed,
                        onEnableNotifications = ::openNotificationSettings,
                        onDismissNotifications = { bannerDismissed = true }
                    )
                }
            }
        }

        refreshNotificationState()
        requestNotificationPermissionOnce()
    }

    override fun onResume() {
        super.onResume()
        // Kullanici ayarlardan donunce durumu yeniler.
        refreshNotificationState()
    }

    private fun prefs() = getSharedPreferences("kpss_prefs", MODE_PRIVATE)

    private fun refreshNotificationState() {
        val asked = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            prefs().getBoolean(KEY_PERMISSION_ASKED, false)
        notificationsOff = asked && !NotificationManagerCompat.from(this).areNotificationsEnabled()
    }

    private fun openNotificationSettings() {
        val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(appSettings)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.fromParts("package", packageName, null))
                )
            } catch (e2: ActivityNotFoundException) {
                // Ayarlar acilamadi; sessizce gec.
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIlanId = readIlanId(intent)
    }

    private fun readIlanId(source: Intent?): String? =
        source?.getStringExtra(NotificationConfig.EXTRA_ILAN_ID)?.takeIf { it.isNotBlank() }

    private fun consumePendingIlan() {
        pendingIlanId = null
        intent?.removeExtra(NotificationConfig.EXTRA_ILAN_ID)
    }

    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        if (prefs().getBoolean(KEY_PERMISSION_ASKED, false)) return
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val KEY_PERMISSION_ASKED = "notification_permission_asked"
    }
}
