package com.englishcoach.ai.ui.feedback

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

/** Screen 09 – correction feedback with Listen and Try Again. */
@Composable
fun FeedbackScreen(nav: NavHostController, id: Long) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val mistake by c.learning.observeMistake(id).collectAsStateWithLifecycle(null)
    var attempt by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Boolean?>(null) }
    val m = mistake

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Correction", onBack = { nav.popBackStack() })
        if (m == null) { EmptyState(Icons.Default.Check, "Not found", "This correction was deleted."); return@Column }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Block("You said", m.originalText, ErrorRed)
            Block("Corrected", m.correction, Success)
            if (m.explanation.isNotBlank()) Block("Why", m.explanation, DeepBlue)
            if (m.naturalAlternative.isNotBlank()) Block("Natural alternative", m.naturalAlternative, BrightBlue)
            Text("Seen ${m.repeatCount} time${if (m.repeatCount == 1) "" else "s"} · tag: ${m.tag}", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { c.speech.speak(m.correction) }) { Icon(Icons.Default.VolumeUp, null); Spacer(Modifier.width(6.dp)); Text("Listen") }
                OutlinedButton(onClick = { c.speech.speak(m.correction, slow = true) }) { Text("Slow") }
            }
            SectionCard {
                Text("Try again", fontWeight = FontWeight.Bold)
                Text("Type the corrected sentence from memory.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(attempt, { attempt = it; result = null }, Modifier.fillMaxWidth(), placeholder = { Text("Your sentence") })
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Check", enabled = attempt.isNotBlank()) {
                    val ok = normalize(attempt) == normalize(m.correction) ||
                        (m.naturalAlternative.isNotBlank() && normalize(attempt) == normalize(m.naturalAlternative))
                    result = ok
                    scope.launch { c.learning.reviewMistake(m, ok) }
                }
                result?.let {
                    Spacer(Modifier.height(6.dp))
                    StatusChip(if (it) "Correct! Revision scheduled later." else "Not quite – listen and try again.",
                        if (it) Success else Warning, if (it) Icons.Default.CheckCircle else Icons.Default.Replay)
                }
            }
        }
    }
}

private fun normalize(s: String) = s.lowercase().replace(Regex("[^a-z0-9' ]"), "").replace(Regex("\\s+"), " ").trim()

@Composable
private fun Block(label: String, text: String, color: Color) {
    SectionCard {
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
