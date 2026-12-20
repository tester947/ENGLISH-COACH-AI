package com.englishcoach.ai.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.BuildConfig
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.onboarding.PRIVACY_TEXT
import com.englishcoach.ai.ui.onboarding.TERMS_TEXT
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

/** Screen 18 – profile and settings. */
@Composable
fun ProfileScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val plan by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val privacyRequired by c.ads.privacyOptionsRequired.collectAsStateWithLifecycle()
    var editName by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val s = settings ?: return

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Icons.Default.Person, size = 52)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.displayName.ifBlank { "Learner" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Level: ${Level.fromSlug(s.level).title}" + if (premium) " · Premium" else " · Free", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { editName = true }) { Icon(Icons.Default.Edit, "Edit name") }
            }
            plan?.let {
                Spacer(Modifier.height(6.dp))
                Text("Current plan: ${Categories.bySlug(it.category).title} · ${Level.fromSlug(it.level).title} · ${it.durationDays} days",
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        Header("AI tutor")
        SectionCard(onClick = { nav.navigate(Routes.AI_MODEL) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Icons.Default.Memory, if (ai.mode == TutorMode.MODEL) Success else Warning)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ai.mode == TutorMode.MODEL) "On-device AI: ${ai.model?.title}" else "Basic coach (no AI model yet)", fontWeight = FontWeight.SemiBold)
                    Text("Runs on this phone. No internet or server needed.", style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }

        Header("Voice & display")
        SectionCard {
            Text("Speech speed: ${"%.1f".format(s.speechRate)}x")
            Slider(s.speechRate, { v -> scope.launch { c.settings.setSpeechRate(v) } }, valueRange = 0.5f..1.5f, steps = 9)
            Text("Text size: ${(s.textScale * 100).toInt()}%")
            Slider(s.textScale, { v -> scope.launch { c.settings.setTextScale(v) } }, valueRange = 0.85f..1.4f, steps = 10)
            OutlinedButton(onClick = { c.speech.speak("Hello! This is how your lessons will sound.") }) { Text("Test voice") }
        }

        Header("Subscription")
        Row2(Icons.Default.WorkspacePremium, if (premium) "Premium active" else "Go Premium", if (premium) "Manage, restore or cancel" else "₹33/month · no ads") {
            nav.navigate(Routes.PREMIUM)
        }
        if (premium) Row2(Icons.Default.OpenInNew, "Manage in Google Play", "Cancel or change payment method") {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.billing.manageSubscriptionUrl())))
        }

        Header("Learning")
        Row2(Icons.Default.Download, "Offline downloads", "Audio packs and storage") { nav.navigate(Routes.DOWNLOADS) }
        Row2(Icons.Default.Category, "Change category or plan", "Pick a new category, level or duration") { nav.navigate(Routes.LEARN) }

        Header("Privacy")
        if (privacyRequired && activity != null) Row2(Icons.Default.PrivacyTip, "Ad privacy choices", "Change your ad consent") { c.ads.showPrivacyOptions(activity) }
        Row2(Icons.Default.Policy, "Privacy policy", "How your data is handled") { dialog = "Privacy" to PRIVACY_TEXT }
        Row2(Icons.Default.Description, "Terms", "Subscription and usage terms") { dialog = "Terms" to TERMS_TEXT }
        Row2(Icons.Default.IosShare, "Export my data", "Share your progress as JSON") {
            scope.launch {
                val json = exportJson(c)
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"; putExtra(Intent.EXTRA_TEXT, json); putExtra(Intent.EXTRA_SUBJECT, "English Coach AI data export")
                }, "Export data"))
            }
        }
        Row2(Icons.Default.DeleteForever, "Delete my data", "Progress, transcripts and mistakes") { confirmDelete = true }

        Text("English Coach AI v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (editName) {
        var name by remember { mutableStateOf(s.displayName) }
        AlertDialog(onDismissRequest = { editName = false }, title = { Text("Your name") },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton({ scope.launch { c.settings.setName(name.trim()) }; editName = false }) { Text("Save") } },
            dismissButton = { TextButton({ editName = false }) { Text("Cancel") } })
    }
    dialog?.let { (t, b) ->
        AlertDialog(onDismissRequest = { dialog = null }, title = { Text(t) }, text = { Text(b) }, confirmButton = { TextButton({ dialog = null }) { Text("OK") } })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all learning data?") },
            text = { Text("This permanently deletes your progress, saved transcripts, mistakes and downloads on this phone. Your Premium subscription is not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        Categories.all.forEach { c.packs.delete(it.slug) }
                        c.learning.deleteAllLearningData()
                        c.settings.clearAll()
                    }
                }) { Text("Delete", color = ErrorRed) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private suspend fun exportJson(c: com.englishcoach.ai.AppContainer): String {
    val s = c.settings.current()
    val progress = c.learning.allProgress.first()
    val mistakes = c.learning.mistakes.first()
    val assessments = c.learning.assessments.first()
    val vocab = c.learning.vocabStatus.first()
    val obj = buildJsonObject {
        put("app", "English Coach AI"); put("exportedAt", System.currentTimeMillis())
        put("profile", buildJsonObject { put("name", s.displayName); put("level", s.level); put("category", s.category) })
        put("lessons", JsonArray(progress.map { p -> buildJsonObject {
            put("lessonId", p.lessonId); put("day", p.day); put("activitiesDone", p.doneCount); put("testScore", p.testScore); put("testMax", p.testMax)
            p.completedAt?.let { put("completedAt", it) }
        } }))
        put("mistakes", JsonArray(mistakes.map { m -> buildJsonObject {
            put("original", m.originalText); put("correction", m.correction); put("explanation", m.explanation); put("tag", m.tag); put("repeatCount", m.repeatCount)
        } }))
        put("assessments", JsonArray(assessments.map { a -> buildJsonObject {
            put("type", a.type); put("skill", a.skill); put("score", a.score); put("max", a.maxScore); put("at", a.createdAt)
        } }))
        put("vocabulary", JsonArray(vocab.map { v -> buildJsonObject { put("word", v.word); put("status", v.status); put("favourite", v.favourite) } }))
    }
    return prettyJson.encodeToString(JsonObject.serializer(), obj)
}

@Composable
private fun Header(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Row2(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = BrightBlue)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

private val prettyJson = Json { prettyPrint = true }
