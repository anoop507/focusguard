package com.example.appblocker.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.components.ScreenHeader
import com.example.appblocker.ui.theme.ActiveEmerald
import com.example.appblocker.ui.theme.BlockedRose
import com.example.appblocker.util.TimeScheduleValidator
import kotlinx.coroutines.launch

@Composable
fun ScheduleScreen(preferencesRepository: PreferencesRepository) {
    val schedule by preferencesRepository.scheduleFlow.collectAsState(initial = BlockSchedule())
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var showFrozenDialog by remember { mutableStateOf(false) }

    val dayNames = listOf("M", "T", "W", "T", "F", "S", "S")

    val isCurrentlyActive = TimeScheduleValidator.isScheduleActive(schedule)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ScreenHeader(
            title = "Block Schedule",
            subtitle = "Configure your daily focus window and active days."
        )

        // Master Enable Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Schedule Enforcement",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isCurrentlyActive)
                            "🔒 Strict Lock Active: Cannot be paused until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}"
                        else if (schedule.isEnabled)
                            "Ready to lock from 9:00 PM to 12:00 PM"
                        else
                            "Temporarily paused",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isCurrentlyActive) BlockedRose else if (schedule.isEnabled) ActiveEmerald else MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Switch(
                    checked = schedule.isEnabled,
                    onCheckedChange = { isChecked ->
                        if (!isChecked && isCurrentlyActive) {
                            showFrozenDialog = true
                        } else {
                            coroutineScope.launch {
                                preferencesRepository.setScheduleEnabled(isChecked)
                            }
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        // Time Windows Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Time Window",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Start Time Box (9:00 PM)
                    TimeSelectorBox(
                        label = "Starts At",
                        timeFormatted = TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute),
                        icon = Icons.Default.NightsStay,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isCurrentlyActive) {
                                showFrozenDialog = true
                            } else {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        coroutineScope.launch {
                                            preferencesRepository.updateSchedule(
                                                schedule.copy(startHour = hour, startMinute = minute)
                                            )
                                        }
                                    },
                                    schedule.startHour,
                                    schedule.startMinute,
                                    false
                                ).show()
                            }
                        }
                    )

                    // End Time Box (12:00 PM)
                    TimeSelectorBox(
                        label = "Unlocks At",
                        timeFormatted = TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute),
                        icon = Icons.Default.WbSunny,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isCurrentlyActive) {
                                showFrozenDialog = true
                            } else {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        coroutineScope.launch {
                                            preferencesRepository.updateSchedule(
                                                schedule.copy(endHour = hour, endMinute = minute)
                                            )
                                        }
                                    },
                                    schedule.endHour,
                                    schedule.endMinute,
                                    false
                                ).show()
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Overnight Explanatory Badge
                val isOvernight = schedule.startHour > schedule.endHour ||
                        (schedule.startHour == schedule.endHour && schedule.startMinute > schedule.endMinute)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = if (isOvernight) {
                            "🌙 Overnight Schedule: Apps will be blocked starting at ${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)} and remain locked until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)} the next day."
                        } else {
                            "☀️ Daytime Schedule: Apps will be blocked from ${TimeScheduleValidator.formatTime12Hour(schedule.startHour, schedule.startMinute)} to ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        // Days of the week selection
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Active Days",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..7).forEachIndexed { index, dayNum ->
                        val isSelected = schedule.activeDays.contains(dayNum)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape
                                )
                                .clickable {
                                    if (isCurrentlyActive) {
                                        showFrozenDialog = true
                                    } else {
                                        val updatedDays = if (isSelected) {
                                            if (schedule.activeDays.size > 1) schedule.activeDays - dayNum else schedule.activeDays
                                        } else {
                                            schedule.activeDays + dayNum
                                        }
                                        coroutineScope.launch {
                                            preferencesRepository.updateSchedule(schedule.copy(activeDays = updatedDays))
                                        }
                                    }
                                }
                        ) {
                            Text(
                                text = dayNames[index],
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }

        // Strict Mode
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Strict Mode",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Disallows pausing or modifying apps during an active lock session.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Switch(
                    checked = schedule.strictMode,
                    onCheckedChange = { isChecked ->
                        if (!isChecked && isCurrentlyActive) {
                            showFrozenDialog = true
                        } else {
                            coroutineScope.launch {
                                preferencesRepository.updateSchedule(schedule.copy(strictMode = isChecked))
                            }
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }

    if (showFrozenDialog) {
        AlertDialog(
            onDismissRequest = { showFrozenDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = BlockedRose)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Schedule is Frozen", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "A focus session is currently active until ${TimeScheduleValidator.formatTime12Hour(schedule.endHour, schedule.endMinute)}.\n\nTo ensure ironclad discipline, schedule hours and active days cannot be shortened or modified while locked.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showFrozenDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Understood")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
fun TimeSelectorBox(
    label: String,
    timeFormatted: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = timeFormatted,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}
