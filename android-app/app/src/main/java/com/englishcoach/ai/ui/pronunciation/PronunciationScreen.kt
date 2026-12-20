package com.englishcoach.ai.ui.pronunciation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.ai.EvaluateResponse
import com.englishcoach.ai.ai.SpeechToText
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Screen 11 – pronunciation practice with on-device speech recognition. Feedback is an
 * estimate based on recognition alignment (blueprint 8.3): it is not a complete accent measure.
 * Free: basic feedback. Premium: detailed word-level feedback.
 */
@Composable
fun PronunciationScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val phrases = remember(premium, settings?.category) {
        val cats = Categories.all.filter { AccessPolicy.canUseCategory(it, premium) }
        val first = cats.firstOrNull { it.slug == settings?.category }
        (listOfNotNull(first) + cats).distinct().flatMap { cat -> cat.vocabulary.filter { AccessPolicy.canUseLevel(it.level, premium) }.map { it.example } }.distinct()
    }
    var index by remember { mutableIntStateOf(0) }
    val target = phrases.getOrElse(index) { "Hello, how are you?" }
    var recording by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<EvaluateResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    DisposableEffect(Unit) { onDispose { c.tutor.speech.cancel(); c.speech.stop() } }

    fun listen() {
        try { c.tutor.ensureAllowance() } catch (e: Exception) { error = e.message; return }
        c.speech.stop(); result = null; transcript = null; error = null; partial = ""
        recording = true
        c.tutor.speech.start(object : SpeechToText.Listener {
            override fun onPartial(text: String) { partial = text }
            override fun onResult(text: String, seconds: Double) {
                recording = false
                transcript = text
                val r = c.tutor.evaluate(target, text)
                result = r
                scope.launch {
                    c.tutor.chargeSpeech(seconds)
                    c.learning.recordAssessment("pronunciation", "speaking", r.score, 100)
                }
            }
            override fun onError(message: String) { recording = false; error = message }
        })
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Pronunciation", onBack = { nav.popBackStack() })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard {
                Text("Say this", style = MaterialTheme.typography.labelLarge)
                Text(target, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = DeepBlue)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { c.speech.speak(target) }) { Icon(Icons.Default.VolumeUp, null); Spacer(Modifier.width(6.dp)); Text("Reference") }
                    OutlinedButton(onClick = { c.speech.speak(target, slow = true) }) { Text("Slow") }
                }
            }
            if (!ai.speechAvailable) {
                StatusChip("Speech recognition isn't available on this phone", Warning, Icons.Default.MicOff)
                Text("You can still listen to the reference and repeat it aloud.", style = MaterialTheme.typography.bodySmall)
            }
            PrimaryButton(
                if (recording) "Stop" else "Record",
                enabled = ai.speechAvailable, icon = if (recording) Icons.Default.Stop else Icons.Default.Mic,
            ) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.RECORD_AUDIO); return@PrimaryButton
                }
                if (recording) c.tutor.speech.stop() else listen()
            }
            if (recording) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (partial.isNotBlank()) Text("“$partial”")
            }
            error?.let { Text(it, color = ErrorRed) }
            result?.let { r ->
                SectionCard {
                    Text("Estimated clarity: ${r.score}/100", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = if (r.score >= 80) Success else if (r.score >= 50) Warning else ErrorRed)
                    Text("Practice estimate based on how well the words were recognised – not a full accent score.",
                        style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(8.dp))
                    transcript?.let { Text("We heard: \"$it\"", style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(8.dp))
                    if (premium) {
                        FlowWords(r)
                        if (r.feedback.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(r.feedback) }
                    } else {
                        Text(if (r.score >= 80) "Clear! Well done." else "Some words were unclear. Listen again and repeat slowly.")
                        TextButton(onClick = { nav.navigate(Routes.PREMIUM) }) { Text("See word-by-word feedback with Premium") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { index = (index - 1 + phrases.size) % phrases.size; result = null }, enabled = !recording) { Text("Previous") }
                OutlinedButton(onClick = { index = (index + 1) % phrases.size; result = null }, enabled = !recording) { Text("Next phrase") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowWords(r: EvaluateResponse) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        r.words.forEach { w ->
            val color = when (w.status) { "ok" -> Success; "unclear" -> Warning; else -> ErrorRed }
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(w.word, color = color, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
