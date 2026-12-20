package com.englishcoach.ai.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.englishcoach.ai.domain.content.PlanGenerator
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.domain.model.PlanDuration
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

const val PRIVACY_TEXT = """English Coach AI keeps your learning data on your phone. The AI tutor, speech recognition and voice run on your phone; no cloud AI service is used and your speech is not sent to us. The optional AI model is downloaded once from Hugging Face. Speech recognition uses your phone's built-in Android service.

Google AdMob (free tier) and Google Play Billing (Premium) need internet and are provided by Google under their own privacy policies. Ads are personalised only if you consent.

You can export or delete your data at any time in Profile → Privacy."""

const val TERMS_TEXT = """Premium is an auto-renewing monthly subscription billed through Google Play at the price shown on the Premium screen (target ₹33/month). It renews every month until you cancel in Google Play → Subscriptions. Cancelling stops future renewals; Premium stays active until the end of the paid period.

Scores shown in the app are practice estimates, not official CEFR or exam results. AI feedback can be wrong; use it as guidance."""

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    var dialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DeepBlue, BrightBlue))).padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.RecordVoiceOver, null, tint = BrightBlue, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("English Coach AI", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Speak English with confidence – for jobs, office, travel and everyday life.",
            color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(32.dp))
        listOf(
            Icons.Default.Category to "12 real-life categories",
            Icons.Default.CalendarMonth to "Structured 30-day and 45-day plans",
            Icons.Default.Mic to "Private AI tutor that runs on your phone",
            Icons.Default.OfflinePin to "Lessons work offline",
        ).forEach { (icon, text) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Color.White)
                Spacer(Modifier.width(12.dp))
                Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(40.dp))
        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepBlue),
            shape = RoundedCornerShape(16.dp),
        ) { Text("Start Learning", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        Spacer(Modifier.height(16.dp))
        Row {
            TextButton(onClick = { dialog = "Privacy" to PRIVACY_TEXT }) { Text("Privacy", color = Color.White) }
            TextButton(onClick = { dialog = "Terms" to TERMS_TEXT }) { Text("Terms", color = Color.White) }
        }
    }
    dialog?.let { (title, body) ->
        AlertDialog(onDismissRequest = { dialog = null }, confirmButton = { TextButton({ dialog = null }) { Text("OK") } },
            title = { Text(title) }, text = { Text(body) })
    }
}

@Composable
fun AssessmentScreen(onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val questions = PlanGenerator.placementTest
    var name by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(-1) } // -1 = name, 0..n-1 questions, n = result
    val answers = remember { mutableStateMapOf<Int, Int>() }
    var chosenLevel by remember { mutableStateOf<Level?>(null) }

    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp))
        when {
            step == -1 -> {
                Text("Let's find your level", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("A short check of grammar, vocabulary and listening (about 3 minutes).", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(24.dp))
                PrimaryButton("Begin assessment") { step = 0 }
                TextButton(onClick = {
                    scope.launch { finish(c, name, Level.BEGINNER, premium, null); onDone() }
                }, modifier = Modifier.fillMaxWidth()) { Text("Skip – start as Beginner") }
            }
            step < questions.size -> {
                val (_, question) = questions[step]
                LinearProgressIndicator(progress = { (step + 1f) / questions.size }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Question ${step + 1} of ${questions.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                QuizCard(question, answers[step], onSelect = { answers[step] = it }, onPlayAudio = { c.speech.speak(it) })
                Spacer(Modifier.height(16.dp))
                PrimaryButton(if (step == questions.size - 1) "See my result" else "Next", enabled = answers[step] != null) {
                    c.speech.stop(); step++
                }
            }
            else -> {
                val correct = questions.indices.groupBy { questions[it].first }
                    .mapValues { (_, idx) -> idx.count { answers[it] == questions[it].second.answerIndex } }
                val recommended = PlanGenerator.recommendLevel(correct)
                val level = chosenLevel ?: recommended
                val total = correct.values.sum()
                Text("Your result", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("$total of ${questions.size} correct (practice estimate, not an official score).", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                SectionCard {
                    Text("Suggested level", style = MaterialTheme.typography.labelLarge)
                    Text(recommended.title, style = MaterialTheme.typography.headlineSmall, color = BrightBlue, fontWeight = FontWeight.Bold)
                    Text(recommended.description)
                }
                Spacer(Modifier.height(16.dp))
                Text("You can change it:", fontWeight = FontWeight.SemiBold)
                Level.entries.forEach { l ->
                    val allowed = AccessPolicy.canUseLevel(l, premium)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = level == l, onClick = { chosenLevel = l })
                        Text(l.title, Modifier.weight(1f))
                        if (!allowed) LockBadge()
                    }
                }
                if (!AccessPolicy.canUseLevel(level, premium)) {
                    Text("${level.title} plans need Premium. We'll save your level and start you on Beginner for now.",
                        style = MaterialTheme.typography.bodySmall, color = Warning)
                }
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Start my plan") {
                    scope.launch { finish(c, name, level, premium, total to questions.size); onDone() }
                }
            }
        }
    }
}

private suspend fun finish(c: com.englishcoach.ai.AppContainer, name: String, level: Level, premium: Boolean, score: Pair<Int, Int>?) {
    if (score != null) c.learning.recordAssessment("placement", "mixed", score.first, score.second)
    val planLevel = if (AccessPolicy.canUseLevel(level, premium)) level else Level.BEGINNER
    c.settings.setCategory("daily-life")
    c.learning.startPlan("daily-life", planLevel, PlanDuration.D30)
    c.settings.setOnboarded(name.ifBlank { "Learner" }, level.slug)
}
