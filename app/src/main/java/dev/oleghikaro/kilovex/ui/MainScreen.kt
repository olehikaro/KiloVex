package dev.oleghikaro.kilovex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.ui.atlas.AtlasScreen
import dev.oleghikaro.kilovex.ui.coach.CoachScreen
import dev.oleghikaro.kilovex.ui.settings.SettingsScreen
import dev.oleghikaro.kilovex.ui.stats.StatsScreen
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import dev.oleghikaro.kilovex.ui.workout.WorkoutScreen
import kotlinx.coroutines.launch

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    WORKOUT("workout", "Треня", Icons.Default.FitnessCenter),
    ATLAS("atlas", "База", Icons.AutoMirrored.Filled.MenuBook),
    STATS("stats", "Прогресс", Icons.AutoMirrored.Filled.ShowChart),
    COACH("coach", "Тренер", Icons.Default.AutoAwesome),
    SETTINGS("settings", "Профиль", Icons.Default.Person)
}

@Composable
fun MainScreen(graph: AppGraph) {
    val ready by graph.ready.collectAsState()
    if (!ready) {
        Box(
            modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = KiloColors.Crimson)
        }
        return
    }

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Dest.WORKOUT.route
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingAtlasMuscle by remember { mutableStateOf<String?>(null) }
    var pendingCoachPrompt by remember { mutableStateOf<String?>(null) }
    var pendingOpenProgramWizard by remember { mutableStateOf(false) }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    fun showToast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun openCoachWithPrompt(prompt: String) {
        pendingCoachPrompt = prompt
        navController.navigate(Dest.COACH.route) {
            popUpTo(Dest.WORKOUT.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openCoachProgramWizard() {
        pendingOpenProgramWizard = true
        navController.navigate(Dest.COACH.route) {
            popUpTo(Dest.WORKOUT.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = KiloColors.AmoledBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!imeVisible) {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))
                    NavigationBar(containerColor = Color(0xFF090C11), tonalElevation = 0.dp) {
                        Dest.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = currentRoute == dest.route,
                                onClick = {
                                    if (currentRoute != dest.route) {
                                        navController.navigate(dest.route) {
                                            popUpTo(Dest.WORKOUT.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = { Icon(dest.icon, dest.label) },
                                label = { Text(dest.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    unselectedIconColor = KiloColors.TextMuted,
                                    unselectedTextColor = KiloColors.TextMuted,
                                    indicatorColor = KiloColors.Crimson.copy(alpha = 0.24f)
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            NavHost(navController = navController, startDestination = Dest.WORKOUT.route) {
                composable(Dest.WORKOUT.route) {
                    WorkoutScreen(
                        graph = graph,
                        onExploreMuscleExercises = { muscleGroupId ->
                            pendingAtlasMuscle = muscleGroupId
                            navController.navigate(Dest.ATLAS.route) {
                                popUpTo(Dest.WORKOUT.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onAskAi = ::openCoachWithPrompt,
                        onOpenAiProgramWizard = ::openCoachProgramWizard,
                        onToast = ::showToast
                    )
                }
                composable(Dest.ATLAS.route) {
                    AtlasScreen(
                        graph = graph,
                        initialMuscleFilter = pendingAtlasMuscle,
                        onConsumeFilter = { pendingAtlasMuscle = null },
                        onAskAi = ::openCoachWithPrompt
                    )
                }
                composable(Dest.STATS.route) {
                    StatsScreen(
                        graph = graph,
                        onAskAi = ::openCoachWithPrompt
                    )
                }
                composable(Dest.COACH.route) {
                    CoachScreen(
                        graph = graph,
                        onOpenSettings = { navController.navigate(Dest.SETTINGS.route) { launchSingleTop = true } },
                        onMessageToast = ::showToast,
                        initialPrompt = pendingCoachPrompt,
                        onConsumeInitialPrompt = { pendingCoachPrompt = null },
                        openProgramWizardInitially = pendingOpenProgramWizard,
                        onConsumeOpenWizard = { pendingOpenProgramWizard = false }
                    )
                }
                composable(Dest.SETTINGS.route) {
                    SettingsScreen(graph = graph, onToast = ::showToast)
                }
            }
        }
    }
}
