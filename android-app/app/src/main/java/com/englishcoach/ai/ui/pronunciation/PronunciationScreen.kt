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
import com.englishcoach.ai.audio.WavRecorder
import com.englishcoach.ai.data.remote.EvaluateRequest
import com.englishcoach.ai.data.remote.EvaluateResponse
import com.englishcoach.ai.data.repository.PcState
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
 * Screen 11 – pronunciation practice. Feedback is an estimate based on speech
 * recognition alignment (blueprint 8.3): it is not a complete accent measure.
 * Free: basic feedback. Premium: detailed word-level feedback.
 */
@Composable
fun PronunciationScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val pc by c.connection.pc.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val phrases = remember(premium, settings?.category) {
        val cats = Categories.all.filter { AccessPolicy.canUseCategory(it, premium) }
        val first = cats.firstOrNull { it.slug == settings?.category }
        (listOfNotNull(first) + cats).distinct().flatMap { cat -> cat.vocabulary.filter { AccessPolicy.canUseLevel(it.level, premium) }.map { it.example } }.distinct()
    }
    var index by remember { mutableIntStateOf(0) }
    val target = phrases.getOrElse(index) { "Hello, how are you?" }
    val recorder = remember { WavRecorder() }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<EvaluateResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val connected = pc.state == PcState.CONNECTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val file = remember { File(context.cacheDir, "pron.wav") }

    DisposableEffect(Unit) { onDispose { recorder.cancel(); c.speech.stop() } }

    fun stopAndEvaluate() {
        scope.launch {
            recorder.stop(); recording = false; busy = true; error = null
            try {
                val t = c.ai.transcribe(file)
                c.connection.updateUsageRemaining(t.usageSecondsRemaining)
                transcript = t.text
                result = c.ai.evaluate(EvaluateRequest(target, t.text, settings?.level ?: "beginner"))
                c.learning.recordAssessment("pronunciation", "speaking", result!!.score, 100)
            } catch (e: Exception) {
                error = e.message ?: "Local AI unavailable"
            } finally { busy = false; file.delete() }
        }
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
            if (!connected) {
                StatusChip("Recording feedback needs your PC (Local AI)", Warning, Icons.Default.DesktopAccessDisabled)
                Text("You can still listen to the reference and repeat it aloud.", style = MaterialTheme.typography.bodySmall)
            }
            PrimaryButton(
                if (recording) "Stop (%.1fs)".format(elapsed / 1000f) else "Record",
                enabled = connected && !busy, icon = if (recording) Icons.Default.Stop else Icons.Default.Mic,
            ) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.RECORD_AUDIO); return@PrimaryButton
                }
                if (recording) stopAndEvaluate() else {
                    c.speech.stop(); result = null; transcript = null
                    try {
                        recorder.start(file, scope, maxMs = 15_000, onAutoStop = { stopAndEvaluate() })
                        recording = true
                        scope.launch { while (recorder.isRecording) { elapsed = recorder.elapsedMs; delay(100) } }
                    } catch (e: Exception) { error = e.message }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
