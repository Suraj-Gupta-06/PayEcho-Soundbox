package com.payecho.soundbox

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.payecho.soundbox.data.UpiAppRegistry
import com.payecho.soundbox.service.PaymentNotificationHelper
import com.payecho.soundbox.service.PaymentNotificationListenerService
import com.payecho.soundbox.service.SoundboxKeepAliveService
import com.payecho.soundbox.ui.screens.AppsScreen
import com.payecho.soundbox.ui.screens.HistoryScreen
import com.payecho.soundbox.ui.screens.HomeScreen
import com.payecho.soundbox.ui.screens.SettingsScreen
import com.payecho.soundbox.ui.screens.SystemHealth
import com.payecho.soundbox.ui.theme.PayEchoTheme

private enum class PayEchoTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    HISTORY("History", Icons.AutoMirrored.Rounded.List),
    APPS("Apps", Icons.Rounded.Notifications),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PayEchoApp
        setContent {
            PayEchoTheme {
                PayEchoRoot(app = app)
            }
        }
    }
}

@Composable
private fun PayEchoRoot(app: PayEchoApp) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by app.store.settings.collectAsStateWithLifecycle()
    val history by app.store.history.collectAsStateWithLifecycle()
    val lastAlertLag by app.store.lastAlertLagMillis.collectAsStateWithLifecycle()
    val listenerConnected by PaymentNotificationListenerService.isConnected.collectAsStateWithLifecycle()
    val ttsReady by app.audioManager.ttsReadyFlow.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(PayEchoTab.HOME) }
    var refreshTick by remember { mutableStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                app.audioManager.warmUp()
                SoundboxKeepAliveService.sync(context)
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val health = remember(refreshTick, listenerConnected, ttsReady, settings.voiceLanguage, lastAlertLag) {
        val pm = context.getSystemService(PowerManager::class.java)
        val installed = queryInstalledUpiApps(context.packageManager)
        SystemHealth(
            hasNotificationAccess = PaymentNotificationListenerService.hasNotificationAccess(context),
            isListenerBound = listenerConnected,
            hasPostNotificationPermission = PaymentNotificationHelper.hasPostNotificationPermission(context),
            isIgnoringBatteryOptimization = pm?.isIgnoringBatteryOptimizations(context.packageName) == true,
            ttsStatusText = app.audioManager.getLanguageStatus(settings.voiceLanguage),
            isTtsLanguageReady = app.audioManager.isLanguagePackReady(settings.voiceLanguage),
            ttsEngineLabel = app.audioManager.getCurrentEngineLabel(),
            availableVoices = app.audioManager.getAvailableVoices(settings.voiceLanguage),
            installedPackages = installed,
            lastAlertLagMillis = lastAlertLag
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                PayEchoTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                PayEchoTab.HOME -> HomeScreen(
                    settings = settings,
                    history = history,
                    health = health,
                    onToggleEnabled = { enabled ->
                        app.store.updateSettings { it.copy(isEnabled = enabled) }
                        SoundboxKeepAliveService.sync(context)
                    },
                    onOpenNotificationAccess = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                    onRequestPostNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenBatterySettings = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }
                    },
                    onOpenTtsSettings = {
                        runCatching {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                        }
                    },
                    onReplayPayment = { event ->
                        app.audioManager.enqueueAnnouncement(event.spokenText, settings)
                    },
                    onViewAllHistory = { currentTab = PayEchoTab.HISTORY }
                )

                PayEchoTab.HISTORY -> HistoryScreen(
                    history = history,
                    onReplayPayment = { event ->
                        app.audioManager.enqueueAnnouncement(event.spokenText, settings)
                    },
                    onClearHistory = { app.store.clearHistory() }
                )

                PayEchoTab.APPS -> AppsScreen(
                    settings = settings,
                    installedPackages = health.installedPackages,
                    onTogglePackage = { pkg, enabled ->
                        app.store.updateSettings { current ->
                            val updated = current.enabledPackages.toMutableSet()
                            if (enabled) updated.add(pkg) else updated.remove(pkg)
                            current.copy(enabledPackages = updated)
                        }
                    }
                )

                PayEchoTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    health = health,
                    onUpdateSettings = { transform ->
                        val before = app.store.settings.value
                        app.store.updateSettings(transform)
                        val after = app.store.settings.value
                        if (before.isEnabled != after.isEnabled ||
                            before.keepAliveForegroundService != after.keepAliveForegroundService ||
                            before.enabledPackages != after.enabledPackages
                        ) {
                            SoundboxKeepAliveService.sync(context)
                        }
                    },
                    onPreviewPhrase = { phrase -> app.audioManager.enqueueAnnouncement(phrase, app.store.settings.value) },
                    onOpenTtsSettings = {
                        runCatching {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                        }
                    }
                )
            }
        }
    }
}

private fun queryInstalledUpiApps(packageManager: PackageManager): Set<String> {
    return UpiAppRegistry.allApps
        .map { it.packageName }
        .filter { pkg ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
        .toSet()
}
