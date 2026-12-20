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
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun TutorHubScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val mistakes by c.learning.mistakes.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("AI Tutor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard(onClick = { nav.navigate(Routes.AI_MODEL) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Icons.Default.Memory, if (ai.mode == TutorMode.MODEL) Success else Warning)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ai.mode == TutorMode.MODEL) "On-device AI: ${ai.model?.title}" else "Basic coach (no AI model yet)", fontWeight = FontWeight.SemiBold)
                    Text("${ai.secondsRemaining / 60} of ${ai.secondsLimit / 60} AI minutes left today · works offline",
                        style = MaterialTheme.typography.bodySmall)
                }
                TextButton({ nav.navigate(Routes.AI_MODEL) }) { Text(if (ai.mode == TutorMode.MODEL) "Manage" else "Set up") }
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
