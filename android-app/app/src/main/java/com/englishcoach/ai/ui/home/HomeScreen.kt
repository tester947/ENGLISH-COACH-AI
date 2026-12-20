package com.englishcoach.ai.ui.home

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.ads.AdaptiveBanner
import com.englishcoach.ai.data.local.LessonProgressEntity
import com.englishcoach.ai.data.local.PlanEntity
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.flow.flowOf

@Composable
fun HomeScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val plan by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val progress by remember(plan?.planKey) { plan?.let { c.learning.progressFor(it.planKey) } ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    val streak by c.learning.streak().collectAsStateWithLifecycle(0)
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val internet by c.connection.internet.collectAsStateWithLifecycle()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val adsReady by c.ads.sdkReady.collectAsStateWithLifecycle()
    val mistakes by c.learning.mistakes.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hello, ${settings?.displayName?.ifBlank { "Learner" } ?: ""} 👋", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Ready for today's 20 minutes?", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (premium) StatusChip("Premium", Color(0xFF8A6500), Icons.Default.WorkspacePremium)
            }
            ConnectionStatusRow(ai, internet)

            val p = plan
            if (p == null) {
                SectionCard(onClick = { nav.navigate(Routes.LEARN) }) {
                    Text("Choose your learning plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Pick a category, level and a 30 or 45-day plan.")
                }
            } else {
                TodayCard(nav, p, progress)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Modifier.weight(1f), Icons.Default.LocalFireDepartment, "$streak day${if (streak == 1) "" else "s"}", "Streak", Color(0xFFFF7A00))
                val done = progress.count { it.isComplete }
                StatTile(Modifier.weight(1f), Icons.Default.TaskAlt, "$done/${plan?.durationDays ?: 0}", "Days done", Success)
                StatTile(Modifier.weight(1f), Icons.Default.Timer, "${ai.secondsRemaining / 60}m", "AI left today", BrightBlue)
            }

            Text("Practice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickAction(Modifier.weight(1f), Icons.Default.Mic, "AI Tutor") { nav.navigate(Routes.tutor()) }
                QuickAction(Modifier.weight(1f), Icons.Default.TheaterComedy, "Roleplay") { nav.navigate(Routes.ROLEPLAY) }
                QuickAction(Modifier.weight(1f), Icons.Default.Translate, "Words") { nav.navigate(Routes.VOCABULARY) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickAction(Modifier.weight(1f), Icons.Default.Headphones, "Listening") { nav.navigate(Routes.LISTENING) }
                QuickAction(Modifier.weight(1f), Icons.Default.GraphicEq, "Pronounce") { nav.navigate(Routes.PRONUNCIATION) }
                QuickAction(Modifier.weight(1f), Icons.Default.Rule, "Grammar") { nav.navigate(Routes.GRAMMAR) }
            }

            val due = mistakes.count { !it.resolved && it.nextReviewAt <= System.currentTimeMillis() }
            if (due > 0 || mistakes.isNotEmpty()) {
                SectionCard(onClick = { nav.navigate(Routes.BONUS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(Icons.Default.Replay, Warning)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Mistake revision", fontWeight = FontWeight.SemiBold)
                            Text(if (due > 0) "$due mistake${if (due == 1) "" else "s"} ready to review" else "Review your saved corrections",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (ai.model == null) {
                SectionCard(onClick = { nav.navigate(Routes.AI_MODEL) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(Icons.Default.Memory, BrightBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Set up the offline AI tutor", fontWeight = FontWeight.Bold)
                            Text("Download a free AI model once (Wi-Fi). Then the tutor works without internet.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (!premium) {
                SectionCard(onClick = { nav.navigate(Routes.PREMIUM) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(Icons.Default.WorkspacePremium, PremiumGold)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Go Premium", fontWeight = FontWeight.Bold)
                            Text("All 12 categories, every level, 45-day plans, 30 AI minutes a day, no ads.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        // Home banner: free users only, only with internet, never blocks navigation.
        if (!premium && internet && adsReady) AdaptiveBanner()
    }
}

@Composable
private fun TodayCard(nav: NavHostController, plan: PlanEntity, progress: List<LessonProgressEntity>) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val day = c.learning.currentDay(progress, plan)
    val lesson = remember(plan.planKey, day) { c.learning.lessonFor(plan, day) }
    val cat = Categories.bySlug(plan.category)
    val todayProgress = progress.firstOrNull { it.day == day }
    val allDone = progress.isNotEmpty() && progress.all { it.isComplete }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(DeepBlue, BrightBlue))).padding(18.dp)) {
        Column {
            Text("${cat.title} · ${Level.fromSlug(plan.level).title} · ${plan.durationDays}-day plan",
                color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Text(if (allDone) "Plan complete! 🎉" else "Day $day: ${lesson.theme}", color = Color.White,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(lesson.objective, color = Color.White.copy(alpha = 0.9f))
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (todayProgress?.doneCount ?: 0) / 5f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Color.White, trackColor = Color.White.copy(alpha = 0.3f),
            )
            Spacer(Modifier.height(6.dp))
            Text("${todayProgress?.doneCount ?: 0} of 5 activities · about 20 min", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            val locked = !com.englishcoach.ai.domain.model.AccessPolicy.canOpenDay(day, premium)
            Button(
                onClick = { if (locked) nav.navigate(Routes.PREMIUM) else nav.navigate(Routes.lesson(day)) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepBlue),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(if (locked) Icons.Default.Lock else Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(when {
                    locked -> "Unlock day $day with Premium"
                    (todayProgress?.doneCount ?: 0) > 0 -> "Continue"
                    else -> "Start today's lesson"
                }, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, icon: ImageVector, value: String, label: String, tint: Color) {
    SectionCard(modifier) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun QuickAction(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    SectionCard(modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconCircle(icon)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
