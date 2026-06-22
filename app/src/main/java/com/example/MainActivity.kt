package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.*
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBg

enum class AppScreen {
    MAIN_HUD,              // Displays screens within the bottom navigation bar (Home vs History)
    CAMERA_EVALUATION,     // Fullscreen on-device camera tracking workspace
    RESULTS_REPORT         // Fullscreen workout evaluation report page
}

enum class NavigationTab {
    HOME,
    HISTORY
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.MAIN_HUD) }
                var selectedTab by rememberSaveable { mutableStateOf(NavigationTab.HOME) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBg
                ) {
                    when (currentScreen) {
                        AppScreen.MAIN_HUD -> {
                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                bottomBar = {
                                    FormCheckBottomBar(
                                        selectedTab = selectedTab,
                                        onTabSelected = { selectedTab = it }
                                    )
                                },
                                containerColor = ObsidianBg
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    when (selectedTab) {
                                        NavigationTab.HOME -> {
                                            HomeScreen(
                                                viewModel = viewModel,
                                                onStartFormCheck = {
                                                    currentScreen = AppScreen.CAMERA_EVALUATION
                                                }
                                            )
                                        }
                                        NavigationTab.HISTORY -> {
                                            HistoryScreen(
                                                viewModel = viewModel
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AppScreen.CAMERA_EVALUATION -> {
                            CameraScreen(
                                viewModel = viewModel,
                                onNavigateBack = {
                                    currentScreen = AppScreen.MAIN_HUD
                                },
                                onNavigateToResults = {
                                    currentScreen = AppScreen.RESULTS_REPORT
                                }
                            )
                        }

                        AppScreen.RESULTS_REPORT -> {
                            ResultsScreen(
                                viewModel = viewModel,
                                onNavigateBackToHome = {
                                    currentScreen = AppScreen.MAIN_HUD
                                    selectedTab = NavigationTab.HOME
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FormCheckBottomBar(
    selectedTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier.testTag("app_bottom_navigation"),
        containerColor = ObsidianBg,
        tonalElevation = 8.dp
    ) {
        NavigationBarItem(
            selected = selectedTab == NavigationTab.HOME,
            onClick = { onTabSelected(NavigationTab.HOME) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == NavigationTab.HOME) Icons.Filled.FitnessCenter else Icons.Outlined.FitnessCenter,
                    contentDescription = "Home"
                )
            },
            label = {
                Text(
                    text = "Home",
                    fontWeight = if (selectedTab == NavigationTab.HOME) FontWeight.Bold else FontWeight.Normal
                )
            },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = Color.Gray,
                unselectedTextColor = Color.Gray
            ),
            modifier = Modifier.testTag("tab_home")
        )

        NavigationBarItem(
            selected = selectedTab == NavigationTab.HISTORY,
            onClick = { onTabSelected(NavigationTab.HISTORY) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == NavigationTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                    contentDescription = "History"
                )
            },
            label = {
                Text(
                    text = "History",
                    fontWeight = if (selectedTab == NavigationTab.HISTORY) FontWeight.Bold else FontWeight.Normal
                )
            },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = Color.Gray,
                unselectedTextColor = Color.Gray
            ),
            modifier = Modifier.testTag("tab_history")
        )
    }
}
