package com.example.appblocker.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.service.BlockerMonitorService
import com.example.appblocker.ui.screens.AppSelectionScreen
import com.example.appblocker.ui.screens.HomeScreen
import com.example.appblocker.ui.screens.PermissionSetupScreen
import com.example.appblocker.ui.screens.QuotesScreen
import com.example.appblocker.ui.screens.ScheduleScreen
import com.example.appblocker.ui.theme.AppBlockerTheme
import com.example.appblocker.ui.theme.BackgroundDark
import com.example.appblocker.ui.theme.PrimaryIndigo
import com.example.appblocker.ui.theme.SurfaceDark
import com.example.appblocker.ui.theme.TextMuted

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
            AppBlockerTheme {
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

    Scaffold(
        containerColor = BackgroundDark,
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceDark
            ) {
                NavigationBarItem(
                    selected = selectedTab == AppTab.HOME,
                    onClick = { selectedTab = AppTab.HOME },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Home") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = PrimaryIndigo.copy(alpha = 0.15f)
                    )
                )

                NavigationBarItem(
                    selected = selectedTab == AppTab.SCHEDULE,
                    onClick = { selectedTab = AppTab.SCHEDULE },
                    icon = { Icon(Icons.Default.Schedule, contentDescription = "Schedule") },
                    label = { Text("Schedule") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = PrimaryIndigo.copy(alpha = 0.15f)
                    )
                )

                NavigationBarItem(
                    selected = selectedTab == AppTab.APPS,
                    onClick = { selectedTab = AppTab.APPS },
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = PrimaryIndigo.copy(alpha = 0.15f)
                    )
                )

                NavigationBarItem(
                    selected = selectedTab == AppTab.QUOTES,
                    onClick = { selectedTab = AppTab.QUOTES },
                    icon = { Icon(Icons.Default.FormatQuote, contentDescription = "Quotes") },
                    label = { Text("Quotes") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = PrimaryIndigo.copy(alpha = 0.15f)
                    )
                )

                NavigationBarItem(
                    selected = selectedTab == AppTab.PERMISSIONS,
                    onClick = { selectedTab = AppTab.PERMISSIONS },
                    icon = { Icon(Icons.Default.Security, contentDescription = "Setup") },
                    label = { Text("Setup") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = PrimaryIndigo.copy(alpha = 0.15f)
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(BackgroundDark)
        ) {
            when (selectedTab) {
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
                AppTab.PERMISSIONS -> PermissionSetupScreen()
            }
        }
    }
}
