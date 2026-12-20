package com.englishcoach.ai

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.graphics.Canvas
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.englishcoach.ai.data.local.ActivityLogEntity
import com.englishcoach.ai.domain.model.Activity
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.domain.model.PlanDuration
import com.englishcoach.ai.navigation.AppNav
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.onboarding.WelcomeScreen
import com.englishcoach.ai.ui.plans.PlanScreen
import com.englishcoach.ai.ui.premium.PremiumScreen
import com.englishcoach.ai.ui.pronunciation.PronunciationScreen
import com.englishcoach.ai.ui.theme.EnglishCoachTheme
import com.englishcoach.ai.ui.tutor.TutorScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Robolectric skips androidx.startup, so start WorkManager by hand before building the app's container. */
open class StoreScreenshotsApp : android.app.Application() {
    open val withModel = true
    lateinit var container: AppContainer
    override fun onCreate() {
        super.onCreate()
        runCatching { androidx.work.WorkManager.initialize(this, androidx.work.Configuration.Builder().build()) }
        // Show the app online (Robolectric's default network is not "validated").
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        if (withModel) {
            // An empty file of the right size makes the downloaded-model state show (it is never loaded here).
            val m = com.englishcoach.ai.ai.ModelCatalog.QWEN_1_5B
            com.englishcoach.ai.ai.ModelManager.fileFor(this, m).apply { parentFile?.mkdirs() }
                .let { java.io.RandomAccessFile(it, "rw").use { f -> f.setLength(m.sizeBytes) } }
        }
        container = AppContainer(this)
    }
}

/** The tutor screen shows the built-in coach, because the on-device model can't run on the JVM. */
class StoreScreenshotsBasicApp : StoreScreenshotsApp() { override val withModel = false }

/**
 * Renders the real app screens, with sample learner data, as 1080×1920 PNGs for the
 * Play Store listing. Skipped unless run with -PstoreScreens=true (see play-store/README.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = StoreScreenshotsApp::class, qualifiers = "w411dp-h731dp-420dpi")
abstract class StoreScreenshotsBase {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected val app get() = ApplicationProvider.getApplicationContext<StoreScreenshotsApp>()
    protected val c get() = app.container

    @Before
    fun seed() {
        assumeTrue(System.getProperty("storeScreens") == "true")
        runBlocking {
            c.settings.setOnboarded("Priya", Level.BEGINNER.slug)
            c.settings.setCategory("job")
            if (app.withModel) c.settings.setAiModel(com.englishcoach.ai.ai.ModelCatalog.QWEN_1_5B.id)
            c.learning.startPlan("job", Level.BEGINNER, PlanDuration.entries.first { it.days == 30 })
            val plan = c.learning.activePlan.first { it != null }!!
            for (day in 1..5) Activity.entries.forEach { c.learning.markActivity(c.learning.lessonFor(plan, day), it, 4, 5) }
            c.learning.markActivity(c.learning.lessonFor(plan, 6), Activity.VOCABULARY)
            c.learning.markActivity(c.learning.lessonFor(plan, 6), Activity.GRAMMAR)
            for (i in 1..6) c.db.activity().upsert(ActivityLogEntity(LocalDate.now().minusDays(i.toLong()).toString(), 5, 1))
            listOf("resume", "interview", "salary", "deadline", "manager", "experience", "skills", "colleague", "schedule", "promotion", "meeting", "client")
                .forEach { c.learning.setWordStatus(it, "known") }
            c.learning.saveMistake("I am agree with you", "I agree with you", "'Agree' is a verb, so we don't use 'am' before it.", "I completely agree with you.", listOf("grammar"))
            c.learning.saveMistake("I am working here since 2021", "I have been working here since 2021", "Use the present perfect continuous with 'since'.", "I've been working here since 2021.", listOf("tense"))
            c.learning.saveMistake("He don't know", "He doesn't know", "Use 'doesn't' with he/she/it.", "He doesn't know.", listOf("grammar"))
        }
    }

    protected fun content(block: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalContainer provides c) { EnglishCoachTheme { block() } }
    }

    /** One screen in its own nav graph (no bottom bar). */
    protected fun screen(block: @Composable (NavHostController) -> Unit) = content {
        val nav = rememberNavController()
        NavHost(nav, startDestination = "s") { composable("s") { block(nav) } }
    }

    protected fun save(name: String) {
        rule.waitForIdle()
        Thread.sleep(300)
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        val dir = File(System.getProperty("storeScreensDir") ?: "build/store-screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun tab(label: String) {
        content { AppNav(startOnboarding = false) }
        rule.waitForIdle()
        if (label != "Home") rule.onAllNodesWithText(label).onLast().performClick()
    }

}

class StoreScreenshotsTest : StoreScreenshotsBase() {
    @Test fun s01_home() { tab("Home"); save("01_home") }

    @Test fun s03_learn() { tab("Learn"); save("03_categories") }

    @Test fun s04_plan() { screen { PlanScreen(it, "job", "beginner") }; save("04_plan") }

    @Test fun s05_progress() { tab("Progress"); save("05_progress") }

    @Test fun s06_pronunciation() { screen { PronunciationScreen(it) }; save("06_pronunciation") }

    @Test fun s07_premium() { screen { PremiumScreen(it) }; save("07_premium") }

    @Test fun s08_welcome() { content { WelcomeScreen(onStart = {}) }; save("08_welcome") }
}

@Config(sdk = [35], application = StoreScreenshotsBasicApp::class, qualifiers = "w411dp-h731dp-420dpi")
class StoreScreenshotsTutorTest : StoreScreenshotsBase() {
    @Test fun tutor() {
        screen { TutorScreen(it, mode = "tutor", scenarioId = "", lessonDay = null) }
        rule.waitForIdle()
        listOf("Yesterday I go to an interview for a sales job.", "I am agree that my communication skills need practice.").forEach { line ->
            rule.onNode(hasSetTextAction()).performTextInput(line)
            rule.onNodeWithContentDescription("Send").performClick()
            rule.waitUntil(10_000) { rule.onAllNodes(hasSetTextAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
        }
        save("02_ai_tutor")
    }

}
