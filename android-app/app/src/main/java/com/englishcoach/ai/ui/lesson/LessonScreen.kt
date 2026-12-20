package com.englishcoach.ai.ui.lesson

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.data.local.LessonProgressEntity
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.domain.model.*
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun LessonScreen(nav: NavHostController, day: Int) {
    val c = LocalContainer.current
    val plan by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val p = plan ?: run {
        Column { AppTopBar("Lesson", onBack = { nav.popBackStack() }); EmptyState(Icons.Default.MenuBook, "No active plan", "Choose a plan in Learn.") }
        return
    }
    val lesson = remember(p.planKey, day) { c.learning.lessonFor(p, day) }
    val progress by c.learning.observeProgress(lesson.id).collectAsStateWithLifecycle(null)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity()

    fun complete(a: Activity) {
        scope.launch {
            val finished = c.learning.markActivity(lesson, a)
            if (finished) showLessonCompleteAd(c, activity) {}
            if (tab < 4) tab++
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Day $day · ${lesson.theme}", onBack = { c.speech.stop(); nav.popBackStack() })
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            Activity.entries.forEachIndexed { i, a ->
                Tab(selected = tab == i, onClick = { c.speech.stop(); tab = i }, text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (progress.isDone(a)) { Icon(Icons.Default.CheckCircle, "Done", tint = Success, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                        Text("${a.title} · ${a.minutes}m")
                    }
                })
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (Activity.entries[tab]) {
                Activity.VOCABULARY -> VocabularySection(lesson, progress.isDone(Activity.VOCABULARY)) { complete(Activity.VOCABULARY) }
                Activity.GRAMMAR -> GrammarSection(lesson.grammar, progress.isDone(Activity.GRAMMAR)) { complete(Activity.GRAMMAR) }
                Activity.LISTENING -> ListeningSection(lesson.listening, progress.isDone(Activity.LISTENING)) { complete(Activity.LISTENING) }
                Activity.SPEAKING -> SpeakingSection(nav, lesson, progress.isDone(Activity.SPEAKING)) { complete(Activity.SPEAKING) }
                Activity.TEST -> TestSection(nav, lesson, progress)
            }
        }
    }
}

private fun LessonProgressEntity?.isDone(a: Activity) = when (a) {
    Activity.VOCABULARY -> this?.vocabularyDone
    Activity.GRAMMAR -> this?.grammarDone
    Activity.LISTENING -> this?.listeningDone
    Activity.SPEAKING -> this?.speakingDone
    Activity.TEST -> this?.testDone
} == true

@Composable
private fun DoneButton(done: Boolean, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    if (done) StatusChip("Completed", Success, Icons.Default.CheckCircle)
    else PrimaryButton(label, enabled = enabled, icon = Icons.Default.Check, onClick = onClick)
}

@Composable
private fun VocabularySection(lesson: DailyLesson, done: Boolean, onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val statuses by c.learning.vocabStatus.collectAsStateWithLifecycle(emptyList())
    Text("5 useful words", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    lesson.vocabulary.forEach { w ->
        val st = statuses.firstOrNull { it.word == w.word }
        WordCard(w, st?.status, st?.favourite == true,
            onListen = { c.speech.speak("${w.word}. ${w.example}") },
            onKnown = { scope.launch { c.learning.setWordStatus(w.word, "known") } },
            onLearning = { scope.launch { c.learning.setWordStatus(w.word, "learning") } },
            onFavourite = { scope.launch { c.learning.toggleFavourite(w.word) } })
    }
    DoneButton(done, "I've learned these words", onClick = onDone)
}

@Composable
fun WordCard(
    w: VocabWord, status: String?, favourite: Boolean,
    onListen: () -> Unit, onKnown: () -> Unit, onLearning: () -> Unit, onFavourite: () -> Unit,
) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.word, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DeepBlue)
                Text(w.phonetic, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onListen) { Icon(Icons.Default.VolumeUp, "Listen to ${w.word}", tint = BrightBlue) }
            IconButton(onClick = onFavourite) {
                Icon(if (favourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (favourite) "Remove favourite" else "Save as favourite", tint = ErrorRed)
            }
        }
        Text(w.definition)
        Spacer(Modifier.height(4.dp))
        Text("\"${w.example}\"", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = status == "learning", onClick = onLearning, label = { Text("Still learning") })
            FilterChip(selected = status == "known", onClick = onKnown, label = { Text("I know it") })
        }
    }
}

@Composable
fun GrammarSection(rule: GrammarRule, done: Boolean, onDone: () -> Unit) {
    val c = LocalContainer.current
    val answers = remember(rule.id) { mutableStateMapOf<Int, Int>() }
    Text(rule.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    SectionCard {
        Text(rule.rule)
        Spacer(Modifier.height(8.dp))
        rule.examples.forEach { ex ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("• $ex", Modifier.weight(1f))
                IconButton(onClick = { c.speech.speak(ex) }) { Icon(Icons.Default.VolumeUp, "Listen", tint = BrightBlue) }
            }
        }
    }
    Text("Practice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    rule.exercises.forEachIndexed { i, q -> QuizCard(q, answers[i], { answers[i] = it }) }
    DoneButton(done, "Finish grammar", enabled = answers.size == rule.exercises.size, onClick = onDone)
}

@Composable
fun ListeningSection(item: ListeningItem, done: Boolean, onDone: () -> Unit) {
    val c = LocalContainer.current
    val speaking by c.speech.speaking.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showTranscript by remember(item.id) { mutableStateOf(false) }
    val answers = remember(item.id) { mutableStateMapOf<Int, Int>() }
    Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (speaking) c.speech.stop() else c.speech.speakDialogue(item.lines.map { it.speaker to it.text }) }) {
                Icon(if (speaking) Icons.Default.Stop else Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (speaking) "Stop" else "Play conversation")
            }
            OutlinedButton(onClick = { showTranscript = !showTranscript }) { Text(if (showTranscript) "Hide transcript" else "Show transcript") }
        }
        if (showTranscript) {
            Spacer(Modifier.height(8.dp))
            item.lines.forEach { Text("${it.speaker}: ${it.text}", modifier = Modifier.padding(vertical = 2.dp)) }
        }
    }
    item.questions.forEachIndexed { i, q -> QuizCard(q, answers[i], { answers[i] = it }) }
    DoneButton(done, "Finish listening", enabled = answers.size == item.questions.size) {
        val score = item.questions.indices.count { answers[it] == item.questions[it].answerIndex }
        onDone()
        scope.launch { c.learning.recordAssessment("listening", "listening", score, item.questions.size, null) }
    }
}

@Composable
private fun SpeakingSection(nav: NavHostController, lesson: DailyLesson, done: Boolean, onDone: () -> Unit) {
    val c = LocalContainer.current
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    Text("AI speaking", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    SectionCard {
        Text("Speaking task", style = MaterialTheme.typography.labelLarge)
        Text(lesson.speakingTask, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Text("Roleplay: ${lesson.roleplay.title}", style = MaterialTheme.typography.labelLarge)
        Text("You are the ${lesson.roleplay.learnerRole.lowercase()}. The tutor is the ${lesson.roleplay.tutorRole.lowercase()}.")
        Spacer(Modifier.height(6.dp))
        lesson.roleplay.hints.forEach { Text("💡 $it", style = MaterialTheme.typography.bodySmall) }
    }
    PrimaryButton("Speak with the AI tutor", icon = Icons.Default.Mic) {
        nav.navigate(Routes.tutor("lesson", lesson.roleplay.id, lesson.day.toString()))
    }
    if (ai.mode != TutorMode.MODEL) {
        SectionCard(onClick = { nav.navigate(Routes.AI_MODEL) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Memory, null, tint = Warning)
                Spacer(Modifier.width(8.dp))
                Text("The basic coach will check common mistakes. Download the free AI model for full conversations – tap to set up.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (!done) OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("I practised speaking – mark done") }
    else StatusChip("Completed", Success, Icons.Default.CheckCircle)
}

@Composable
private fun TestSection(nav: NavHostController, lesson: DailyLesson, progress: LessonProgressEntity?) {
    Text(if (lesson.isFinalAssessment) "Final assessment" else "Daily test", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    SectionCard {
        Text("${lesson.test.size} questions: vocabulary, grammar and listening.")
        if (progress?.testDone == true) {
            Spacer(Modifier.height(6.dp))
            Text("Last score: ${progress.testScore}/${progress.testMax}", fontWeight = FontWeight.SemiBold, color = Success)
        }
    }
    PrimaryButton(if (progress?.testDone == true) "Retake test" else "Start test", icon = Icons.Default.Quiz) {
        nav.navigate(Routes.dailyTest(lesson.day))
    }
}

/** Grammar library: free users get Beginner (basic) lessons; Premium gets the full library. */
@Composable
fun GrammarLibraryScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<GrammarRule?>(null) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(open?.title ?: "Grammar library", onBack = { if (open != null) open = null else nav.popBackStack() })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val rule = open
            if (rule != null) {
                GrammarSection(rule, done = false) { open = null }
            } else {
                Level.entries.forEach { level ->
                    Text(level.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    com.englishcoach.ai.domain.content.Grammar.forLevel(level).forEach { r ->
                        val allowed = AccessPolicy.canUseLevel(level, premium)
                        SectionCard(onClick = { if (allowed) open = r else nav.navigate(Routes.PREMIUM) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                if (!allowed) LockBadge()
                            }
                        }
                    }
                }
            }
        }
    }
}
