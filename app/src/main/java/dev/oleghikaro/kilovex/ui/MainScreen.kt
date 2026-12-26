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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.atlas.AtlasScreen
import dev.oleghikaro.kilovex.ui.body.BodyTabScreen
import dev.oleghikaro.kilovex.ui.coach.CoachScreen
import dev.oleghikaro.kilovex.ui.components.LocalBodyGender
import dev.oleghikaro.kilovex.ui.settings.SettingsScreen
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import dev.oleghikaro.kilovex.ui.workout.WorkoutScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    WORKOUT("workout", "Треня", Icons.Default.CalendarMonth),
    BODY("body", "Тело", Icons.Default.AccessibilityNew),
    ATLAS("atlas", "База", Icons.AutoMirrored.Filled.MenuBook),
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
    var snackbarJob by remember { mutableStateOf<Job?>(null) }
    var snackbarDismissJob by remember { mutableStateOf<Job?>(null) }
    val bodyGender by graph.prefs.bodyGender.collectAsState()
    val activeSession by graph.db.workoutDao().observeActiveSession().collectAsState(initial = null)
    var pendingAtlasMuscle by remember { mutableStateOf<String?>(null) }
    var pendingCoachPrompt by remember { mutableStateOf<String?>(null) }
    var pendingOpenProgramWizard by remember { mutableStateOf(false) }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Prevent snackbar spam stacking and guarantee short auto-dismiss (~2.2s)
    fun showToast(msg: String) {
        snackbarJob?.cancel()
        snackbarDismissJob?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarJob = scope.launch {
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
        snackbarDismissJob = scope.launch {
            delay(2200L)
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    // Deletion can be reverted for a few seconds
    fun showUndoToast(msg: String, onUndo: () -> Unit) {
        snackbarJob?.cancel()
        snackbarDismissJob?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarJob = scope.launch {
            val result = withTimeoutOrNull(5000L) {
                snackbarHostState.showSnackbar(message = msg, actionLabel = "Отменить", duration = SnackbarDuration.Indefinite)
            }
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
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

    CompositionLocalProvider(LocalBodyGender provides bodyGender) {
    Scaffold(
        containerColor = KiloColors.AmoledBlack,
        // The default light snackbar is unreadable with this theme's light text
        snackbarHost = {
            SnackbarHost(snackbarHostState) {
                Snackbar(it, containerColor = KiloColors.CardElevated, contentColor = Color.White, actionColor = Color.White)
            }
        },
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
                                icon = {
                                    Box {
                                        Icon(dest.icon, dest.label)
                                        if (dest == Dest.WORKOUT && activeSession != null) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 3.dp, y = (-2).dp)
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(KiloColors.Crimson)
                                            )
                                        }
                                    }
                                },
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
                        onToast = ::showToast,
                        onUndoToast = ::showUndoToast
                    )
                }
                composable(Dest.BODY.route) {
                    BodyTabScreen(
                        graph = graph,
                        onAskAi = ::openCoachWithPrompt,
                        onAddExerciseToWorkout = { ex, muscleName ->
                            scope.launch {
                                val dao = graph.db.workoutDao()
                                val existingActive = dao.getActiveSession()
                                val sId = existingActive?.id ?: dao.insertSession(
                                    WorkoutSessionEntity(
                                        title = "Изоляция: $muscleName",
                                        startedAt = System.currentTimeMillis(),
                                        isActive = true
                                    )
                                )
                                val prev = dao.getPreviousCompletedSets(ex.id)
                                val fallback = if (prev.isEmpty()) dao.getLastNonZeroSetForExercise(ex.id) else null
                                val hint = prev.firstOrNull() ?: fallback
                                val maxKg = TrainingMath.maxRealisticWeightKg(ex.name, ex.equipment)
                                val restSec = graph.prefs.defaultRestSec.value
                                dao.insertSets(
                                    (1..3).map { n ->
                                        val src = prev.getOrNull(n - 1) ?: hint
                                        WorkoutSetEntity(
                                            sessionId = sId,
                                            exerciseId = ex.id,
                                            setNumber = n,
                                            weightKg = TrainingMath.sanitizeWeight(src?.weightKg ?: 0.0, maxKg),
                                            reps = TrainingMath.sanitizeReps(src?.reps ?: 10),
                                            restSeconds = restSec
                                        )
                                    }
                                )
                                if (existingActive == null) {
                                    navController.navigate(Dest.WORKOUT.route) {
                                        popUpTo(Dest.WORKOUT.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                                showToast("Добавлено: ${ex.name}")
                            }
                        }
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
}
