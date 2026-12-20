package com.englishcoach.ai.ui.progress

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.data.local.AssessmentEntity
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Screen 15 – rendered entirely from local data, works without the PC. */
@Composable
fun ProgressScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val streak by c.learning.streak().collectAsStateWithLifecycle(0)
    val activity by c.learning.activityLog.collectAsStateWithLifecycle(emptyList())
    val assessments by c.learning.assessments.collectAsStateWithLifecycle(emptyList())
    val mistakes by c.learning.mistakes.collectAsStateWithLifecycle(emptyList())
    val vocab by c.learning.vocabStatus.collectAsStateWithLifecycle(emptyList())
    val allProgress by c.learning.allProgress.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Progress", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Modifier.weight(1f), "$streak", "Day streak", Icons.Default.LocalFireDepartment, Color(0xFFFF7A00))
            Tile(Modifier.weight(1f), "${allProgress.count { it.isComplete }}", "Lessons done", Icons.Default.TaskAlt, Success)
            Tile(Modifier.weight(1f), "${vocab.count { it.status == "known" }}", "Words known", Icons.Default.Translate, BrightBlue)
        }

        SectionCard {
            Text("Last 7 days", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
            val max = (days.maxOfOrNull { d -> activity.firstOrNull { it.date == d.toString() }?.activities ?: 0 } ?: 0).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                days.forEach { d ->
                    val n = activity.firstOrNull { it.date == d.toString() }?.activities ?: 0
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { contentDescription = "$n activities on ${d.dayOfWeek}" }) {
                        Box(Modifier.width(22.dp).height((80f * n / max).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(6.dp))
                            .background(if (n > 0) BrightBlue else MaterialTheme.colorScheme.surfaceVariant))
                        Spacer(Modifier.height(4.dp))
                        Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(2), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        SectionCard {
            Text("Skill trends (practice estimates)", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            SkillRow("Tests (grammar & vocabulary)", assessments.filter { it.type in listOf("daily", "final", "bonus", "revision") })
            SkillRow("Listening", assessments.filter { it.skill == "listening" })
            SkillRow("Speaking / pronunciation", assessments.filter { it.skill == "speaking" })
            assessments.firstOrNull { it.type == "placement" }?.let {
                Text("Placement check: ${it.score}/${it.maxScore}", style = MaterialTheme.typography.bodySmall)
            }
            assessments.firstOrNull { it.type == "final" }?.let {
                Text("Final assessment: ${it.score}/${it.maxScore}", style = MaterialTheme.typography.bodySmall, color = Success)
            }
        }

        SectionCard {
            Text("Category progress", fontWeight = FontWeight.Bold)
            val byPlan = allProgress.groupBy { it.planKey }
            if (byPlan.isEmpty()) Text("Start a plan to see progress.", style = MaterialTheme.typography.bodySmall)
            byPlan.forEach { (key, list) ->
                val slug = Categories.all.firstOrNull { key.startsWith(it.slug + "-") }?.slug
                val title = slug?.let { Categories.bySlug(it).title } ?: key
                val levelLabel = key.removePrefix("$slug-").substringBeforeLast("-").replaceFirstChar { it.uppercase() }
                val done = list.count { it.isComplete }
                Spacer(Modifier.height(8.dp))
                Text("$title · $levelLabel · ${list.size} days", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { done / list.size.toFloat() }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                Text("$done/${list.size} complete", style = MaterialTheme.typography.labelSmall)
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mistake history", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (mistakes.isNotEmpty()) TextButton(onClick = { nav.navigate(Routes.BONUS) }) { Text("Revise") }
            }
            if (mistakes.isEmpty()) Text("No mistakes saved yet. Corrections from the AI tutor and tests appear here.", style = MaterialTheme.typography.bodySmall)
            val tags = mistakes.groupingBy { it.tag }.eachCount().entries.sortedByDescending { it.value }.take(4)
            if (tags.isNotEmpty()) Text("Most common: " + tags.joinToString { "${it.key} (${it.value})" }, style = MaterialTheme.typography.bodySmall)
            mistakes.take(8).forEach { m ->
                Spacer(Modifier.height(6.dp))
                Card(onClick = { nav.navigate(Routes.feedback(m.id)) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text(m.originalText, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                        Text(m.correction, fontWeight = FontWeight.SemiBold)
                        if (m.resolved) Text("Resolved", style = MaterialTheme.typography.labelSmall, color = Success)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillRow(label: String, items: List<AssessmentEntity>) {
    val recent = items.take(5)
    val avg = if (recent.isEmpty()) null else recent.map { if (it.maxScore == 0) 0f else it.score.toFloat() / it.maxScore }.average()
    Column(Modifier.padding(vertical = 4.dp)) {
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(avg?.let { "${(it * 100).toInt()}%" } ?: "–", fontWeight = FontWeight.SemiBold) }
        LinearProgressIndicator(progress = { (avg ?: 0.0).toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Success)
    }
}

@Composable
private fun Tile(modifier: Modifier, value: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    SectionCard(modifier) {
        Icon(icon, null, tint = tint)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
