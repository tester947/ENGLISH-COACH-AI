package com.englishcoach.ai.ui.assessment

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.content.Grammar
import com.englishcoach.ai.domain.content.PlanGenerator
import com.englishcoach.ai.domain.model.Activity
import com.englishcoach.ai.domain.model.QuizQuestion
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

/** Screen 14 – Daily test. No ads are ever shown during a test. */
@Composable
fun DailyTestScreen(nav: NavHostController, day: Int) {
    val c = LocalContainer.current
    val plan by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val p = plan ?: return
    val lesson = remember(p.planKey, day) { c.learning.lessonFor(p, day) }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity()
    var lessonCompleted by remember { mutableStateOf(false) }
    QuizRunner(
        title = if (lesson.isFinalAssessment) "Final assessment" else "Daily test · Day $day",
        questions = lesson.test,
        onBack = { c.speech.stop(); nav.popBackStack() },
        onFinished = { score, answers ->
            scope.launch {
                lesson.test.forEachIndexed { i, q ->
                    if (answers[i] != q.answerIndex && q.explanation.isNotBlank()) {
                        c.learning.saveMistake(
                            original = q.prompt.replace("___", q.options.getOrElse(answers[i] ?: 0) { "" }),
                            correction = q.prompt.replace("___", q.options[q.answerIndex]),
                            explanation = q.explanation, natural = "", tags = listOf("test"),
                        )
                    }
                }
                lessonCompleted = c.learning.markActivity(lesson, Activity.TEST, score, lesson.test.size)
            }
        },
        onClose = {
            // Interstitial only at the natural transition after a whole lesson is completed.
            if (lessonCompleted) scope.launch { showLessonCompleteAd(c, activity) { nav.popBackStack() } }
            else nav.popBackStack()
        },
    )
}

@Composable
fun QuizRunner(
    title: String,
    questions: List<QuizQuestion>,
    onBack: () -> Unit,
    onFinished: (score: Int, answers: Map<Int, Int>) -> Unit,
    onClose: () -> Unit,
) {
    val c = LocalContainer.current
    var index by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateMapOf<Int, Int>() }
    var finished by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(title, onBack = onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (questions.isEmpty()) {
                EmptyState(Icons.Default.Quiz, "Nothing to practise", "Come back after a few lessons.")
                return@Column
            }
            if (!finished) {
                LinearProgressIndicator(progress = { (index + 1f) / questions.size }, modifier = Modifier.fillMaxWidth())
                Text("Question ${index + 1} of ${questions.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                QuizCard(questions[index], answers[index], { answers[index] = it }, onPlayAudio = { c.speech.speak(it) })
                PrimaryButton(if (index == questions.size - 1) "Finish" else "Next", enabled = answers[index] != null) {
                    c.speech.stop()
                    if (index == questions.size - 1) {
                        finished = true
                        onFinished(questions.indices.count { answers[it] == questions[it].answerIndex }, answers.toMap())
                    } else index++
                }
            } else {
                val score = questions.indices.count { answers[it] == questions[it].answerIndex }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    IconCircle(if (score * 2 >= questions.size) Icons.Default.EmojiEvents else Icons.Default.TrendingUp,
                        if (score * 2 >= questions.size) Success else Warning, 80)
                    Spacer(Modifier.height(12.dp))
                    Text("$score / ${questions.size}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(when {
                        score == questions.size -> "Perfect! Excellent work."
                        score * 2 >= questions.size -> "Good job! Review the mistakes below."
                        else -> "Keep going – your mistakes are saved for revision."
                    })
                    Text("Practice estimate, not an official score.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                questions.forEachIndexed { i, q ->
                    if (answers[i] != q.answerIndex) QuizCard(q, answers[i], {})
                }
                PrimaryButton("Done", onClick = onClose)
            }
        }
    }
}

/**
 * Mistake revision (free) and optional extra practice. Free users can unlock the
 * extra practice set for today by choosing to watch a rewarded ad (blueprint 13.2).
 */
@Composable
fun BonusPracticeScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val internet by c.connection.internet.collectAsStateWithLifecycle()
    val rewardedReady by c.ads.rewardedReady.collectAsStateWithLifecycle()
    val bonusDate by c.settings.bonusDate.collectAsStateWithLifecycle("")
    val mistakes by c.learning.mistakes.collectAsStateWithLifecycle(emptyList())
    val today = LocalDate.now().toString()
    val unlocked = premium || bonusDate == today
    var mode by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    when (mode) {
        "revision" -> {
            val due = remember { mistakes.filter { !it.resolved }.take(10) }
            val qs = remember(due) {
                due.map { m ->
                    val opts = listOf(m.correction, m.originalText).distinct().shuffled(Random(m.id))
                    QuizQuestion("Which sentence is correct?", opts, opts.indexOf(m.correction), m.explanation)
                }.filter { it.options.size > 1 }
            }
            QuizRunner("Mistake revision", qs, onBack = { mode = null },
                onFinished = { _, answers ->
                    scope.launch { due.forEachIndexed { i, m -> if (i < qs.size) c.learning.reviewMistake(m, answers[i] == qs[i].answerIndex) } }
                    scope.launch { c.learning.recordAssessment("revision", "grammar", qs.indices.count { answers[it] == qs[it].answerIndex }, qs.size) }
                },
                onClose = { mode = null })
            return
        }
        "bonus" -> {
            val qs = remember { bonusQuestions() }
            QuizRunner("Extra practice", qs, onBack = { mode = null },
                onFinished = { score, _ -> scope.launch { c.learning.recordAssessment("bonus", "mixed", score, qs.size) } },
                onClose = { mode = null })
            return
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Revision & extra practice", onBack = { nav.popBackStack() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard {
                Text("Mistake revision", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${mistakes.count { !it.resolved }} saved corrections to practise.")
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Start revision", enabled = mistakes.any { !it.resolved && it.originalText != it.correction }) { mode = "revision" }
            }
            SectionCard {
                Text("Extra practice set", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("10 bonus questions from all categories and levels.")
                Spacer(Modifier.height(8.dp))
                if (unlocked) {
                    PrimaryButton("Start extra practice", icon = Icons.Default.PlayArrow) { mode = "bonus" }
                } else {
                    Text("Reward: watch one short ad to unlock today's extra practice set.", fontWeight = FontWeight.SemiBold, color = DeepBlue)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        if (!internet) "Needs internet" else if (!rewardedReady) "Loading ad…" else "Watch ad to unlock",
                        enabled = internet && rewardedReady && activity != null, icon = Icons.Default.OndemandVideo,
                    ) {
                        c.ads.showRewarded(activity!!, onReward = {
                            scope.launch { c.settings.setBonusDate(today) }
                        }, onClosed = { earned ->
                            message = if (earned) "Unlocked! Enjoy your extra practice." else "Watch the whole ad to get the reward."
                        })
                    }
                    TextButton(onClick = { nav.navigate(com.englishcoach.ai.navigation.Routes.PREMIUM) }) { Text("Or go Premium for unlimited practice, no ads") }
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private fun bonusQuestions(): List<QuizQuestion> {
    val rnd = Random(System.currentTimeMillis())
    val words = Categories.all.flatMap { it.vocabulary }
    val grammar = Grammar.all.flatMap { it.exercises }.shuffled(rnd).take(5)
    val vocab = words.shuffled(rnd).take(5).map { PlanGenerator.vocabQuestion(it, words, rnd) }
    return (grammar + vocab).shuffled(rnd)
}
