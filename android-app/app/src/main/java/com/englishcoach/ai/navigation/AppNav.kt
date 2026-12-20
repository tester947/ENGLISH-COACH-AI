package com.englishcoach.ai.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.englishcoach.ai.AppContainer
import com.englishcoach.ai.ui.aimodel.AiModelScreen
import com.englishcoach.ai.ui.assessment.DailyTestScreen
import com.englishcoach.ai.ui.categories.CategoriesScreen
import com.englishcoach.ai.ui.downloads.DownloadsScreen
import com.englishcoach.ai.ui.feedback.FeedbackScreen
import com.englishcoach.ai.ui.home.HomeScreen
import com.englishcoach.ai.ui.lesson.LessonScreen
import com.englishcoach.ai.ui.levels.LevelScreen
import com.englishcoach.ai.ui.listening.ListeningScreen
import com.englishcoach.ai.ui.onboarding.AssessmentScreen
import com.englishcoach.ai.ui.onboarding.WelcomeScreen
import com.englishcoach.ai.ui.plans.PlanScreen
import com.englishcoach.ai.ui.premium.PremiumScreen
import com.englishcoach.ai.ui.profile.ProfileScreen
import com.englishcoach.ai.ui.progress.ProgressScreen
import com.englishcoach.ai.ui.pronunciation.PronunciationScreen
import com.englishcoach.ai.ui.roleplay.RoleplayScreen
import com.englishcoach.ai.ui.tutor.TutorHubScreen
import com.englishcoach.ai.ui.tutor.TutorScreen
import com.englishcoach.ai.ui.vocabulary.VocabularyScreen
import com.englishcoach.ai.ui.assessment.BonusPracticeScreen
import com.englishcoach.ai.ui.lesson.GrammarLibraryScreen

val LocalContainer = compositionLocalOf<AppContainer> { error("No container") }

object Routes {
    const val WELCOME = "welcome"
    const val ASSESSMENT = "assessment"
    const val HOME = "home"
    const val LEARN = "learn"
    const val TUTOR_HUB = "tutor_hub"
    const val PROGRESS = "progress"
    const val PROFILE = "profile"
    const val LEVEL = "level/{category}"
    const val PLAN = "plan/{category}/{level}"
    const val LESSON = "lesson/{day}"
    const val TUTOR = "tutor?mode={mode}&scenario={scenario}&lesson={lesson}"
    const val ROLEPLAY = "roleplay"
    const val FEEDBACK = "feedback/{id}"
    const val VOCABULARY = "vocabulary"
    const val PRONUNCIATION = "pronunciation"
    const val LISTENING = "listening"
    const val DAILY_TEST = "daily_test/{day}"
    const val PREMIUM = "premium"
    const val DOWNLOADS = "downloads"
    const val BONUS = "bonus"
    const val GRAMMAR = "grammar"
    const val AI_MODEL = "ai_model"

    fun level(category: String) = "level/$category"
    fun plan(category: String, level: String) = "plan/$category/$level"
    fun lesson(day: Int) = "lesson/$day"
    fun tutor(mode: String = "tutor", scenario: String = "", lesson: String = "") = "tutor?mode=$mode&scenario=$scenario&lesson=$lesson"
    fun feedback(id: Long) = "feedback/$id"
    fun dailyTest(day: Int) = "daily_test/$day"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Default.Home),
    Tab(Routes.LEARN, "Learn", Icons.Default.MenuBook),
    Tab(Routes.TUTOR_HUB, "AI Tutor", Icons.Default.Mic),
    Tab(Routes.PROGRESS, "Progress", Icons.Default.Insights),
    Tab(Routes.PROFILE, "Profile", Icons.Default.Person),
)

@Composable
fun AppNav(startOnboarding: Boolean) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = tabs.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { nav.navigateTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            NavHost(nav, startDestination = if (startOnboarding) Routes.WELCOME else Routes.HOME) {
                composable(Routes.WELCOME) { WelcomeScreen(onStart = { nav.navigate(Routes.ASSESSMENT) }) }
                composable(Routes.ASSESSMENT) {
                    // Finishing sets "onboarded", which swaps in the main graph (see MainActivity).
                    AssessmentScreen(onDone = {})
                }
                composable(Routes.HOME) { HomeScreen(nav) }
                composable(Routes.LEARN) { CategoriesScreen(nav) }
                composable(Routes.TUTOR_HUB) { TutorHubScreen(nav) }
                composable(Routes.PROGRESS) { ProgressScreen(nav) }
                composable(Routes.PROFILE) { ProfileScreen(nav) }
                composable(Routes.LEVEL) { LevelScreen(nav, it.arguments?.getString("category") ?: "") }
                composable(Routes.PLAN) {
                    PlanScreen(nav, it.arguments?.getString("category") ?: "", it.arguments?.getString("level") ?: "beginner")
                }
                composable(Routes.LESSON, arguments = listOf(navArgument("day") { type = NavType.IntType })) {
                    LessonScreen(nav, it.arguments?.getInt("day") ?: 1)
                }
                composable(
                    Routes.TUTOR,
                    arguments = listOf(
                        navArgument("mode") { defaultValue = "tutor" },
                        navArgument("scenario") { defaultValue = "" },
                        navArgument("lesson") { defaultValue = "" },
                    ),
                ) {
                    TutorScreen(
                        nav,
                        mode = it.arguments?.getString("mode") ?: "tutor",
                        scenarioId = it.arguments?.getString("scenario").orEmpty(),
                        lessonDay = it.arguments?.getString("lesson").orEmpty().toIntOrNull(),
                    )
                }
                composable(Routes.ROLEPLAY) { RoleplayScreen(nav) }
                composable(Routes.FEEDBACK, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                    FeedbackScreen(nav, it.arguments?.getLong("id") ?: 0)
                }
                composable(Routes.VOCABULARY) { VocabularyScreen(nav) }
                composable(Routes.PRONUNCIATION) { PronunciationScreen(nav) }
                composable(Routes.LISTENING) { ListeningScreen(nav) }
                composable(Routes.DAILY_TEST, arguments = listOf(navArgument("day") { type = NavType.IntType })) {
                    DailyTestScreen(nav, it.arguments?.getInt("day") ?: 1)
                }
                composable(Routes.PREMIUM) { PremiumScreen(nav) }
                composable(Routes.DOWNLOADS) { DownloadsScreen(nav) }
                composable(Routes.BONUS) { BonusPracticeScreen(nav) }
                composable(Routes.GRAMMAR) { GrammarLibraryScreen(nav) }
                composable(Routes.AI_MODEL) { AiModelScreen(nav) }
            }
        }
    }
}

fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
