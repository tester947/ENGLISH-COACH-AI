package com.englishcoach.ai.ui.tutor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.data.repository.PcState
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun TutorHubScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val pc by c.connection.pc.collectAsStateWithLifecycle()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val mistakes by c.learning.mistakes.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("AI Tutor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Icons.Default.Computer, if (pc.state == PcState.CONNECTED) Success else Warning)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(when (pc.state) {
                        PcState.CONNECTED -> "Local AI connected"
                        PcState.CHECKING -> "Checking your PC…"
                        PcState.UNAVAILABLE -> "PC not reachable"
                        PcState.NOT_PAIRED -> "PC not paired"
                    }, fontWeight = FontWeight.SemiBold)
                    Text(pc.usage?.let { "${it.secondsRemaining / 60} of ${it.secondsLimit / 60} AI minutes left today" }
                        ?: "Free: ${AccessPolicy.FREE_AI_MINUTES} min/day · Premium: ${AccessPolicy.PREMIUM_AI_MINUTES} min/day",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (pc.state == PcState.NOT_PAIRED) TextButton({ nav.navigate(Routes.PROFILE) }) { Text("Pair") }
                else if (pc.state == PcState.UNAVAILABLE) TextButton({ scope.launch { c.connection.refreshPc() } }) { Text("Retry") }
            }
            pc.health?.models?.let { m ->
                Spacer(Modifier.height(6.dp))
                Text("Models · LLM: ${m["llm"] ?: "?"} · Speech-to-text: ${m["asr"] ?: "?"} · Voice: ${m["tts"] ?: "?"}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HubItem(Icons.Default.Forum, "Open conversation", "Talk freely; get one correction and a follow-up question each turn.") { nav.navigate(Routes.tutor()) }
        HubItem(Icons.Default.TheaterComedy, "Roleplay", "Practise real situations from your categories.") { nav.navigate(Routes.ROLEPLAY) }
        HubItem(Icons.Default.GraphicEq, "Pronunciation practice", "Repeat phrases and get estimated word-level feedback.") { nav.navigate(Routes.PRONUNCIATION) }
        HubItem(Icons.Default.Headphones, "Listening practice", "Short conversations with comprehension questions (offline).") { nav.navigate(Routes.LISTENING) }

        if (mistakes.isNotEmpty()) {
            Text("Recent corrections", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            mistakes.take(5).forEach { m ->
                SectionCard(onClick = { nav.navigate(Routes.feedback(m.id)) }) {
                    Text(m.originalText, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                    Text(m.correction, fontWeight = FontWeight.SemiBold, color = Success)
                }
            }
        }
        if (!premium) TextButton(onClick = { nav.navigate(Routes.PREMIUM) }) { Text("Need more AI time? Premium gives ${AccessPolicy.PREMIUM_AI_MINUTES} min/day") }
    }
}

@Composable
private fun HubItem(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
