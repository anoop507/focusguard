package com.example.appblocker.ui.screens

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.service.BlockerAccessibilityService
import com.example.appblocker.ui.theme.ActiveEmerald
import com.example.appblocker.ui.theme.BlockedRose
import com.example.appblocker.ui.theme.PrimaryIndigo
import com.example.appblocker.ui.theme.SurfaceDark
import com.example.appblocker.ui.theme.SurfaceElevated
import com.example.appblocker.ui.theme.TextMuted
import com.example.appblocker.ui.theme.TextPrimary
import com.example.appblocker.ui.theme.TextSecondary
import com.example.appblocker.util.TimeScheduleValidator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    preferencesRepository: PreferencesRepository,
    onNavigateToSchedule: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToPermissions: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val schedule by preferencesRepository.scheduleFlow.collectAsState(initial = BlockSchedule())
    val blockedPackages by preferencesRepository.blockedPackagesFlow.collectAsState(initial = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES)

    var currentTime by remember { mutableStateOf(LocalDateTime.now()) }
    var isAccessibilityReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalDateTime.now()
            isAccessibilityReady = BlockerAccessibilityService.isServiceEnabled(context)
            delay(2000L)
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
            Column {
                Text(
                    text = "FocusGuard",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Social Media App Blocker",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            // Quick Status Pill
            Box(
                modifier = Modifier
                    .background(
                        if (isCurrentlyActive) BlockedRose.copy(alpha = 0.15f) else SurfaceElevated,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isCurrentlyActive) "LOCKED" else "STANDBY",
                    color = if (isCurrentlyActive) BlockedRose else TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        // Hero Status Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isCurrentlyActive) SurfaceDark else SurfaceDark
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                if (isCurrentlyActive) BlockedRose else ActiveEmerald,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isCurrentlyActive) "Focus Session in Progress" else "Focus Window Inactive",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isCurrentlyActive && timeRemaining != null) {
                    Text(
                        text = "Apps locked for another ${TimeScheduleValidator.formatRemainingTime(timeRemaining)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Unlocks at ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    Text(
                        text = "Next block starts at ${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Runs overnight until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)} next day",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Toggle schedule row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Master Blocker Switch",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = schedule.isEnabled,
                        enabled = !schedule.strictMode || !isCurrentlyActive,
                        onCheckedChange = { isChecked ->
                            coroutineScope.launch {
                                preferencesRepository.setScheduleEnabled(isChecked)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PrimaryIndigo
                        )
                    )
                }
            }
        }

        // Diagnostic / Warning Banner if Accessibility is not granted
        if (!isAccessibilityReady) {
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
                            text = "Accessibility Service Disabled",
                            color = BlockedRose,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Tap here to enable it in Settings so apps can be blocked.",
                            color = TextSecondary,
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
            text = "Configuration",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )

        NavActionCard(
            title = "Block Schedule",
            subtitle = "${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)} – ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)} (${schedule.activeDays.size} days/week)",
            icon = Icons.Default.Schedule,
            onClick = onNavigateToSchedule
        )

        NavActionCard(
            title = "Blocked Applications",
            subtitle = "${blockedPackages.size} applications configured",
            icon = Icons.Default.Apps,
            onClick = onNavigateToApps
        )

        NavActionCard(
            title = "Permissions & System Health",
            subtitle = if (isAccessibilityReady) "All permissions active" else "Action needed",
            icon = Icons.Default.Security,
            iconTint = if (isAccessibilityReady) ActiveEmerald else BlockedRose,
            onClick = onNavigateToPermissions
        )
    }
}

@Composable
fun NavActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color = PrimaryIndigo,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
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
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = TextMuted
            )
        }
    }
}
