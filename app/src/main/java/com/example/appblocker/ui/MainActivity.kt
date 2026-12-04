package com.example.appblocker.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.service.BlockerMonitorService
import com.example.appblocker.ui.screens.AppSelectionScreen
import com.example.appblocker.ui.screens.HomeScreen
import com.example.appblocker.ui.screens.PermissionSetupScreen
import com.example.appblocker.ui.screens.QuotesScreen
import com.example.appblocker.ui.screens.ScheduleScreen
import com.example.appblocker.ui.theme.AppBlockerTheme
import com.example.appblocker.ui.theme.AppThemeStyle

enum class AppTab(val label: String) {
    HOME("Home"),
    APPS("Apps"),
    SCHEDULE("Schedule"),
    QUOTES("Quotes"),
    PERMISSIONS("Setup")
}

class MainActivity : ComponentActivity() {

    private lateinit var preferencesRepository: PreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferencesRepository = PreferencesRepository.getInstance(applicationContext)
        BlockerMonitorService.startIfPermitted(applicationContext)

        setContent {
            val themeStyle by preferencesRepository.themeStyleFlow.collectAsState(initial = AppThemeStyle.MONOCHROME)
            AppBlockerTheme(themeStyle = themeStyle) {
                MainAppScaffold(preferencesRepository)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        BlockerMonitorService.startIfPermitted(applicationContext)
    }
}

@Composable
fun MainAppScaffold(preferencesRepository: PreferencesRepository) {
    var selectedTab by remember { mutableStateOf(AppTab.HOME) }

    val navItems = listOf(
        AppTab.HOME to Icons.Default.Home,
        AppTab.SCHEDULE to Icons.Default.Schedule,
        AppTab.APPS to Icons.Default.Apps,
        AppTab.QUOTES to Icons.Default.FormatQuote,
        AppTab.PERMISSIONS to Icons.Default.Security
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp
                ) {
                    navItems.forEach { (tab, icon) ->
                        val isSelected = selectedTab == tab
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.outlineVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.outlineVariant,
                                indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(180),
                label = "tabTransition"
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> HomeScreen(
                        preferencesRepository = preferencesRepository,
                        onNavigateToSchedule = { selectedTab = AppTab.SCHEDULE },
                        onNavigateToApps = { selectedTab = AppTab.APPS },
                        onNavigateToPermissions = { selectedTab = AppTab.PERMISSIONS },
                        onNavigateToQuotes = { selectedTab = AppTab.QUOTES }
                    )
                    AppTab.SCHEDULE -> ScheduleScreen(preferencesRepository = preferencesRepository)
                    AppTab.APPS -> AppSelectionScreen(preferencesRepository = preferencesRepository)
                    AppTab.QUOTES -> QuotesScreen(preferencesRepository = preferencesRepository)
                    AppTab.PERMISSIONS -> PermissionSetupScreen(preferencesRepository = preferencesRepository)
                }
            }
        }
    }
}
