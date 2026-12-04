package com.example.appblocker.ui.screens

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.appblocker.service.FocusGuardDeviceAdminReceiver
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.service.BlockerMonitorService
import com.example.appblocker.ui.components.FocusGuardBrandIcon
import com.example.appblocker.ui.theme.ActiveEmerald
import com.example.appblocker.ui.theme.BlockedRose
import com.example.appblocker.util.TimeScheduleValidator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    preferencesRepository: PreferencesRepository,
    onNavigateToSchedule: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToQuotes: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val schedule by preferencesRepository.scheduleFlow.collectAsState(initial = BlockSchedule(strictMode = true))
    val blockedPackages by preferencesRepository.blockedPackagesFlow.collectAsState(initial = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES)
    val quotes by preferencesRepository.allQuotesFlow.collectAsState(initial = PreferencesRepository.DEFAULT_QUOTES)
    val uninstallProtection by preferencesRepository.uninstallProtectionFlow.collectAsState(initial = true)

    var currentTime by remember { mutableStateOf(LocalDateTime.now()) }
    var isUsageAccessReady by remember { mutableStateOf(false) }
    var isDeviceAdminActive by remember { mutableStateOf(false) }
    var showStrictLockedDialog by remember { mutableStateOf(false) }

    val dpm = remember { context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager }
    val adminComponent = remember { ComponentName(context, FocusGuardDeviceAdminReceiver::class.java) }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentTime = LocalDateTime.now()
                isUsageAccessReady = BlockerMonitorService.hasUsageStatsPermission(context)
                if (isUsageAccessReady) {
                    BlockerMonitorService.startIfPermitted(context)
                }
                isDeviceAdminActive = dpm?.isAdminActive(adminComponent) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(10_000L)
                currentTime = LocalDateTime.now()
            }
        }
    }

    val isCurrentlyActive = TimeScheduleValidator.isScheduleActive(schedule, currentTime)
    val timeRemaining = TimeScheduleValidator.getTimeRemaining(schedule, currentTime)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // App Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusGuardBrandIcon(size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "FocusGuard",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "Intentional Focus Blocker",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Status Pill
            Surface(
                color = if (isCurrentlyActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    if (isCurrentlyActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                )
            ) {
                Text(
                    text = if (isCurrentlyActive) "● ACTIVE" else "STANDBY",
                    color = if (isCurrentlyActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Hero Status Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (isCurrentlyActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                if (isCurrentlyActive) MaterialTheme.colorScheme.primary else ActiveEmerald,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isCurrentlyActive) "Focus Window Active" else "Focus Window Inactive",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isCurrentlyActive && timeRemaining != null) {
                    Text(
                        text = "Locked for ${TimeScheduleValidator.formatRemainingTime(timeRemaining)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Unlocks automatically at ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Next block starts at ${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Runs until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Toggle schedule row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Block Enforcement",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isCurrentlyActive)
                                "Locked until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}"
                            else
                                "Ready • Starts at ${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCurrentlyActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            fontSize = 12.sp
                        )
                    }

                    Switch(
                        checked = schedule.isEnabled,
                        onCheckedChange = { isChecked ->
                            if (!isChecked && isCurrentlyActive) {
                                // Strictly non-bypassable!
                                showStrictLockedDialog = true
                            } else {
                                coroutineScope.launch {
                                    preferencesRepository.setScheduleEnabled(isChecked)
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = if (isCurrentlyActive) BlockedRose else MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        // Uninstall & Tamper Protection Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (uninstallProtection) ActiveEmerald else MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Uninstall & Tamper Lock",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCurrentlyActive && uninstallProtection)
                                "🔒 Active: Cannot uninstall or modify in Settings until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}"
                            else if (uninstallProtection)
                                "Blocks uninstall attempts & Settings tampering while locked"
                            else
                                "Tamper protection disabled",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCurrentlyActive && uninstallProtection) BlockedRose else if (uninstallProtection) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant,
                            fontSize = 12.sp
                        )
                    }

                    Switch(
                        checked = uninstallProtection,
                        onCheckedChange = { isChecked ->
                            if (!isChecked && isCurrentlyActive) {
                                showStrictLockedDialog = true
                            } else {
                                coroutineScope.launch {
                                    preferencesRepository.setUninstallProtection(isChecked)
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = if (isCurrentlyActive && uninstallProtection) BlockedRose else MaterialTheme.colorScheme.primary
                        )
                    )
                }

                if (uninstallProtection && !isDeviceAdminActive) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                putExtra(
                                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                    "Prevents FocusGuard from being uninstalled from the home screen launcher during active focus sessions."
                                )
                            }
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lock Launcher Uninstall (Device Admin)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (uninstallProtection && isDeviceAdminActive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ActiveEmerald.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "🛡️ System Device Admin: Active (OS blocks launcher uninstall)",
                            color = ActiveEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Diagnostic / Warning Banner if Usage Access is not granted
        if (!isUsageAccessReady) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BlockedRose.copy(alpha = 0.12f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToPermissions() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = BlockedRose,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Usage Access Required",
                            color = BlockedRose,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Tap here to grant Usage Access so selected apps can be blocked without affecting payment apps.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = BlockedRose
                    )
                }
            }
        }

        // Diagnostic / Warning Banner if Device Admin is not granted
        if (!isDeviceAdminActive) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BlockedRose.copy(alpha = 0.12f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "Prevents FocusGuard from being uninstalled from the home screen launcher during active focus sessions."
                            )
                        }
                        context.startActivity(intent)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = BlockedRose,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Uninstall Lock Disabled",
                            color = BlockedRose,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Tap here to activate Device Admin so the app cannot be uninstalled from your home screen.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = BlockedRose
                    )
                }
            }
        }

        // Navigation Action Cards
        Text(
            text = "Controls & Content",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )

        NavActionCard(
            title = "Mindfulness & Quotes",
            subtitle = "${quotes.size} quotes active • Add personal reminders",
            icon = Icons.Default.FormatQuote,
            iconTint = MaterialTheme.colorScheme.primary,
            onClick = onNavigateToQuotes
        )

        NavActionCard(
            title = "Block Schedule",
            subtitle = "${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)} – ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}",
            icon = Icons.Default.Schedule,
            onClick = onNavigateToSchedule
        )

        NavActionCard(
            title = "Blocked Applications",
            subtitle = "${blockedPackages.size} applications configured (Instagram, etc.)",
            icon = Icons.Default.Apps,
            onClick = onNavigateToApps
        )

        NavActionCard(
            title = "Permissions & Setup",
            subtitle = if (isUsageAccessReady) "Active & protecting" else "Action needed",
            icon = Icons.Default.Security,
            iconTint = if (isUsageAccessReady) ActiveEmerald else BlockedRose,
            onClick = onNavigateToPermissions
        )
    }

    // Unbreakable Strict Lock Dialog
    if (showStrictLockedDialog) {
        AlertDialog(
            onDismissRequest = { showStrictLockedDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = BlockedRose)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Strict Mode Lockdown", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "You requested unbreakable protection. FocusGuard cannot be turned off and apps cannot be unblocked until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}.\n\nTake a deep breath and stay focused on what truly matters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showStrictLockedDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("I Understand, Stay Focused")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
fun NavActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(iconTint.copy(alpha = 0.15f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}
