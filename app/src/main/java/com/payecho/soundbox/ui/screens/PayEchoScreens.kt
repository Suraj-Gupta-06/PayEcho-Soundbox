package com.payecho.soundbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.os.Build
import com.payecho.soundbox.data.AppSettings
import com.payecho.soundbox.data.ParsedPayment
import com.payecho.soundbox.data.PaymentEvent
import com.payecho.soundbox.data.UpiAppRegistry
import com.payecho.soundbox.data.UpiNotificationParser
import com.payecho.soundbox.data.VoiceLanguage
import com.payecho.soundbox.data.VoiceOption
import com.payecho.soundbox.ui.theme.AmberWarn
import com.payecho.soundbox.ui.theme.EmeraldBright
import com.payecho.soundbox.ui.theme.EmeraldDeep
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class SystemHealth(
    val hasNotificationAccess: Boolean,
    val isListenerBound: Boolean,
    val hasPostNotificationPermission: Boolean,
    val isIgnoringBatteryOptimization: Boolean,
    val ttsStatusText: String,
    val isTtsLanguageReady: Boolean,
    val ttsEngineLabel: String,
    val availableVoices: List<VoiceOption>,
    val installedPackages: Set<String>,
    val lastAlertLagMillis: Long?
)

@Composable
fun HomeScreen(
    settings: AppSettings,
    history: List<PaymentEvent>,
    health: SystemHealth,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onReplayPayment: (PaymentEvent) -> Unit,
    onViewAllHistory: () -> Unit
) {
    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayPayments = remember(history, todayStart) {
        history.filter { it.timestampMillis >= todayStart }
    }
    val todayTotalPaise = remember(todayPayments) {
        todayPayments.sumOf { it.amountPaise }
    }
    val allChecksPassed = health.hasNotificationAccess &&
        health.hasPostNotificationPermission &&
        health.isIgnoringBatteryOptimization &&
        health.isTtsLanguageReady

    var checklistExpanded by remember(allChecksPassed) { mutableStateOf(!allChecksPassed) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Status Card
        item {
            HeroStatusCard(
                settings = settings,
                health = health,
                todayTotal = UpiNotificationParser.formatRupees(todayTotalPaise),
                todayCount = todayPayments.size,
                latestPayment = history.firstOrNull(),
                onToggleEnabled = onToggleEnabled,
                onOpenNotificationAccess = onOpenNotificationAccess,
                onReplayLast = { history.firstOrNull()?.let(onReplayPayment) }
            )
        }

        // Security Guarantee Pill
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "100% offline • Zero internet permission • Verified UPI apps only",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Reliability Checklist (auto-collapses once everything is ready)
        item {
            if (allChecksPassed && !checklistExpanded) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checklistExpanded = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "All reliability checks ready",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Details",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                SetupChecklistCard(
                    health = health,
                    canCollapse = allChecksPassed,
                    onCollapse = { checklistExpanded = false },
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onRequestPostNotifications = onRequestPostNotifications,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onOpenTtsSettings = onOpenTtsSettings
                )
            }
        }

        // Recent Activity Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Payments",
                    style = MaterialTheme.typography.titleMedium
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = onViewAllHistory) {
                        Text("View all (${history.size})")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Waiting for incoming UPI payments",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Received payments from Google Pay, PhonePe, Paytm, and other enabled apps will be announced aloud and listed here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(history.take(8), key = { it.id }) { event ->
                PaymentEventCard(event = event, onReplay = { onReplayPayment(event) })
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    settings: AppSettings,
    health: SystemHealth,
    todayTotal: String,
    todayCount: Int,
    latestPayment: PaymentEvent?,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onReplayLast: () -> Unit
) {
    val active = health.hasNotificationAccess && settings.isEnabled
    val gradientColors = when {
        !health.hasNotificationAccess -> listOf(Color(0xFF7C2D12), Color(0xFFB45309))
        active -> listOf(EmeraldDeep, Color(0xFF0B6E5C))
        else -> listOf(Color(0xFF334155), Color(0xFF475569))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !health.hasNotificationAccess -> "Setup Required"
                                active && health.isListenerBound -> "Soundbox Active"
                                active -> "Armed & Starting"
                                else -> "Soundbox Paused"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                !health.hasNotificationAccess ->
                                    "Enable Notification Access to hear incoming UPI payments."
                                active ->
                                    "Listening to ${settings.enabledPackages.size} verified UPI apps"
                                else ->
                                    "Turn on to resume voice alerts for received payments."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmeraldBright
                        )
                    )
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "TODAY'S RECEIVED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = todayTotal,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$todayCount payment${if (todayCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        if (!health.hasNotificationAccess) {
                            TextButton(
                                onClick = onOpenNotificationAccess,
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFDE68A)),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Grant Access →", fontWeight = FontWeight.Bold)
                            }
                        } else if (latestPayment != null) {
                            TextButton(
                                onClick = onReplayLast,
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFA7F3D0)),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Repeat Last", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    health: SystemHealth,
    canCollapse: Boolean,
    onCollapse: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenTtsSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reliability Checklist",
                    style = MaterialTheme.typography.titleMedium
                )
                if (canCollapse) {
                    TextButton(onClick = onCollapse, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Hide")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            ChecklistRow(
                title = "Notification Access",
                subtitle = if (health.hasNotificationAccess) "Granted — reads verified UPI alerts only"
                else "Required to detect GPay, PhonePe, Paytm payments",
                done = health.hasNotificationAccess,
                actionLabel = if (health.hasNotificationAccess) "Manage" else "Enable",
                onClick = onOpenNotificationAccess
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ChecklistRow(
                title = "Alert Notifications",
                subtitle = if (health.hasPostNotificationPermission) "Allowed — shows visual confirmation banners"
                else "Grant permission for heads-up payment alerts",
                done = health.hasPostNotificationPermission,
                actionLabel = if (health.hasPostNotificationPermission) "Done" else "Allow",
                onClick = onRequestPostNotifications
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ChecklistRow(
                title = "Battery Optimization",
                subtitle = if (health.isIgnoringBatteryOptimization) "Unrestricted — safe on Xiaomi / Oppo / Vivo"
                else "Recommended so OS won't pause background voice",
                done = health.isIgnoringBatteryOptimization,
                actionLabel = if (health.isIgnoringBatteryOptimization) "OK" else "Set",
                onClick = onOpenBatterySettings
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ChecklistRow(
                title = "Speech Voice Engine",
                subtitle = health.ttsStatusText,
                done = health.isTtsLanguageReady,
                actionLabel = "Voice",
                onClick = onOpenTtsSettings
            )

            health.lastAlertLagMillis?.let { lagMs ->
                Spacer(Modifier.height(10.dp))
                val isSlow = lagMs > 10_000L
                val lagText = if (lagMs < 1_000L) {
                    "${lagMs}ms (instant)"
                } else if (lagMs < 60_000L) {
                    String.format(Locale.getDefault(), "%.1fs", lagMs / 1000.0)
                } else {
                    val mins = lagMs / 60_000L
                    val secs = (lagMs % 60_000L) / 1000L
                    "${mins}m ${secs}s delayed — check Battery & Autostart"
                }
                Text(
                    text = "Last alert speed: $lagText",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSlow) AmberWarn else EmeraldBright,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!health.isIgnoringBatteryOptimization || (health.lastAlertLagMillis ?: 0L) > 10_000L) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = oemBackgroundTip(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

private fun oemBackgroundTip(): String {
    val maker = Build.MANUFACTURER.lowercase(Locale.ROOT)
    return when {
        maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") ->
            "Xiaomi/Redmi/POCO tip: Enable Autostart, set Battery saver to 'No restrictions', and lock PayEcho in Recents to prevent 10-min delays."
        maker.contains("vivo") || maker.contains("iqoo") ->
            "Vivo/iQOO tip: Allow Autostart & High Background Power Usage for PayEcho in Settings → Battery."
        maker.contains("oppo") || maker.contains("realme") || maker.contains("oneplus") ->
            "Oppo/Realme/OnePlus tip: Enable 'Allow background activity' and 'Allow auto-launch' for PayEcho to keep alerts instant."
        maker.contains("samsung") ->
            "Samsung tip: Set PayEcho Battery to 'Unrestricted' and add it to 'Never sleeping apps'."
        else ->
            "Delay tip: Set Battery to 'Unrestricted' and keep 'Stay active in background' ON in Settings for instant alerts."
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    done: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = if (done) EmeraldBright else AmberWarn,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        if (done) {
            TextButton(onClick = onClick) { Text(actionLabel) }
        } else {
            Button(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun HistoryScreen(
    history: List<PaymentEvent>,
    onReplayPayment: (PaymentEvent) -> Unit,
    onClearHistory: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val availableApps = remember(history) {
        history.map { it.appName }.distinct().sorted()
    }
    val filtered = remember(history, searchQuery, selectedApp) {
        history.filter { event ->
            val appMatches = selectedApp == null || event.appName == selectedApp
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val queryMatches = q.isEmpty() ||
                (event.senderName?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                event.formattedAmount.contains(q) ||
                event.appName.lowercase(Locale.ROOT).contains(q)
            appMatches && queryMatches
        }
    }
    val totalFilteredPaise = remember(filtered) { filtered.sumOf { it.amountPaise } }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Payment History", style = MaterialTheme.typography.headlineMedium)
                if (history.isNotEmpty()) {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Clear history")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search sender, amount, or app") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                shape = RoundedCornerShape(14.dp)
            )
            if (availableApps.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedApp == null,
                            onClick = { selectedApp = null },
                            label = { Text("All") }
                        )
                    }
                    items(availableApps) { appName ->
                        FilterChip(
                            selected = selectedApp == appName,
                            onClick = { selectedApp = if (selectedApp == appName) null else appName },
                            label = { Text(appName) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${filtered.size} alert${if (filtered.size == 1) "" else "s"} • Total ${UpiNotificationParser.formatRupees(totalFilteredPaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (history.isEmpty()) "No payment alerts recorded yet."
                    else "No alerts match your current filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { event ->
                    PaymentEventCard(event = event, onReplay = { onReplayPayment(event) })
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear payment history?") },
            text = { Text("This deletes all locally saved PayEcho logs from your device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AppsScreen(
    settings: AppSettings,
    installedPackages: Set<String>,
    onTogglePackage: (String, Boolean) -> Unit
) {
    val sortedApps = remember(installedPackages) {
        UpiAppRegistry.allApps.sortedByDescending { it.packageName in installedPackages }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Verified UPI Apps", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "PayEcho only listens to notifications from these exact package names. SMS and unknown apps are strictly ignored.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
        }

        items(sortedApps, key = { it.packageName }) { app ->
            val enabled = app.packageName in settings.enabledPackages
            val installed = app.packageName in installedPackages
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(app.badgeColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = app.shortName.take(2).uppercase(Locale.ROOT),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = app.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (installed) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (installed) "Installed" else "Not installed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (installed) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (app.isChatApp) {
                            Text(
                                text = "Extra filter enabled: ignores regular chat messages",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarn
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onTogglePackage(app.packageName, it) }
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    health: SystemHealth,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onPreviewPhrase: (String) -> Unit,
    onOpenTtsSettings: () -> Unit
) {
    val samplePhrase = remember(settings) {
        UpiNotificationParser.buildSpokenText(
            ParsedPayment(
                packageName = "com.google.android.apps.nbu.paisa.user",
                appName = "Google Pay",
                senderName = "Rahul Sharma",
                amountPaise = 500_00L,
                formattedAmount = "₹500"
            ),
            settings
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Voice & Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Voice Language Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Announcement Language", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    VoiceLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdateSettings { it.copy(voiceLanguage = lang, selectedVoiceName = null) }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.voiceLanguage == lang,
                                onClick = {
                                    onUpdateSettings { it.copy(voiceLanguage = lang, selectedVoiceName = null) }
                                }
                            )
                            Column {
                                Text(lang.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    lang.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))

                    Text("Speaker Voice", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Engine: ${health.ttsEngineLabel} (tap any voice to switch & preview)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = settings.selectedVoiceName == null,
                                onClick = {
                                    onUpdateSettings { it.copy(selectedVoiceName = null) }
                                    onPreviewPhrase(samplePhrase)
                                },
                                label = { Text("System Default") }
                            )
                        }
                        items(health.availableVoices, key = { it.id }) { voice ->
                            FilterChip(
                                selected = settings.selectedVoiceName == voice.id,
                                onClick = {
                                    onUpdateSettings { it.copy(selectedVoiceName = voice.id) }
                                    onPreviewPhrase(samplePhrase)
                                },
                                label = { Text(voice.label) }
                            )
                        }
                    }
                    if (health.availableVoices.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No extra offline voices found yet. Open TTS Settings below to download more Indian English or Hindi voices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val activeVoice = health.availableVoices.firstOrNull { it.id == settings.selectedVoiceName }
                        if (activeVoice != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Selected: ${activeVoice.label} • ${activeVoice.detail} (${activeVoice.localeTag})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Preview phrase", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text("\"$samplePhrase\"", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onPreviewPhrase(samplePhrase) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview Voice")
                        }
                        OutlinedButton(onClick = onOpenTtsSettings) {
                            Text("More Voices")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = health.ttsStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (health.isTtsLanguageReady) EmeraldBright else AmberWarn
                    )
                }
            }
        }

        // Audio Behavior Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Sound & Voice Controls", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    ToggleSettingRow(
                        title = "Play chime before speaking",
                        subtitle = "Plays a crisp payment bell before the voice readout",
                        checked = settings.playChimeBeforeSpeech,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(playChimeBeforeSpeech = v) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ToggleSettingRow(
                        title = "Loud Mode (auto-boost)",
                        subtitle = "Temporarily raises volume to 90% and restores it after speaking",
                        checked = settings.loudMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(loudMode = v) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ToggleSettingRow(
                        title = "Speak sender name",
                        subtitle = "Announce who sent the payment along with the amount",
                        checked = settings.speakSenderName,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakSenderName = v) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ToggleSettingRow(
                        title = "Speak app name",
                        subtitle = "Append \"on GPay\", \"on PhonePe\", etc.",
                        checked = settings.speakAppName,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakAppName = v) } }
                    )

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Speech Speed: ${(settings.speechRate * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.speechRate,
                        onValueChange = { v -> onUpdateSettings { it.copy(speechRate = v) } },
                        valueRange = 0.7f..1.4f
                    )

                    Text(
                        text = "Voice Pitch: ${(settings.speechPitch * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.speechPitch,
                        onValueChange = { v -> onUpdateSettings { it.copy(speechPitch = v) } },
                        valueRange = 0.8f..1.3f
                    )
                }
            }
        }

        // Notification & Privacy Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Notifications & Privacy", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    ToggleSettingRow(
                        title = "Keep active in background",
                        subtitle = "Shows a tiny silent status notification so Android never freezes PayEcho or delays alerts",
                        checked = settings.keepAliveForegroundService,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(keepAliveForegroundService = v) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ToggleSettingRow(
                        title = "Show confirmation notification",
                        subtitle = "Post a clean PayEcho banner with sender and amount",
                        checked = settings.postVisualNotification,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(postVisualNotification = v) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ToggleSettingRow(
                        title = "Hide details on lockscreen",
                        subtitle = "Mask sender name & amount until your phone is unlocked",
                        checked = settings.hideDetailsOnLockscreen,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(hideDetailsOnLockscreen = v) } }
                    )
                }
            }
        }

        // Security Architecture Info Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Security Model", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "• No INTERNET permission — zero data ever leaves this device.\n" +
                            "• No SMS permissions — blocks fake SMS spoofing attacks.\n" +
                            "• Strict package allowlist — only verified UPI apps are read.\n" +
                            "• Outgoing, failed, request & promo alerts are filtered out.\n" +
                            "• Cloud backup disabled (`allowBackup=false`).\n" +
                            "• FIFO queue serializes overlapping payments cleanly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun PaymentEventCard(
    event: PaymentEvent,
    onReplay: () -> Unit
) {
    val appColor = remember(event.packageName) {
        Color(UpiAppRegistry.findByPackage(event.packageName)?.badgeColorHex ?: 0xFF0F766E)
    }
    val timeText = remember(event.timestampMillis) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(event.timestampMillis))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(appColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (event.senderName ?: event.appName).take(1).uppercase(Locale.ROOT),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.senderName ?: "UPI Payment",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${event.appName} • $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = event.formattedAmount,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onReplay) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Replay announcement",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
