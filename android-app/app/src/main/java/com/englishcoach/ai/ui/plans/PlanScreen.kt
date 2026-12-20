package com.englishcoach.ai.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.content.PlanGenerator
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.domain.model.PlanDuration
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.navigation.navigateTab
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun PlanScreen(nav: NavHostController, categorySlug: String, levelSlug: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val active by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val cat = Categories.bySlug(categorySlug)
    val level = Level.fromSlug(levelSlug)
    var selected by remember { mutableStateOf(PlanDuration.D30) }
    val key = PlanGenerator.planKey(cat.slug, level, selected)
    val isActive = active?.planKey == key
    val progress by remember(key, isActive) { if (isActive) c.learning.progressFor(key) else flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())

    Column {
        AppTopBar("${cat.title} · ${level.title}", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlanDuration.entries.forEach { d ->
                        val allowed = AccessPolicy.canUseDuration(d, premium)
                        val sel = selected == d
                        Card(
                            onClick = { selected = d }, modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = if (sel) MaterialTheme.colorScheme.primaryContainer else Color.White),
                            border = if (sel) CardDefaults.outlinedCardBorder() else null,
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(d.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("20 min a day", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                                if (!allowed) LockBadge()
                                else if (!premium) Text("Free preview: days 1–${AccessPolicy.FREE_PLAN_PREVIEW_DAYS}", style = MaterialTheme.typography.labelSmall, color = Warning)
                            }
                        }
                    }
                }
            }
            item {
                SectionCard {
                    Text("Curriculum", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    PlanGenerator.themes(selected).forEach { t ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(if (t.range.first == t.range.last) "Day ${t.range.first}" else "Days ${t.range.first}–${t.range.last}",
                                Modifier.width(96.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(t.title, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Each day: vocabulary 3 min · grammar 4 min · listening 3 min · AI speaking 7 min · daily test 3 min",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                val allowed = AccessPolicy.canUseDuration(selected, premium)
                if (isActive) {
                    StatusChip("This is your active plan", Success, Icons.Default.CheckCircle)
                } else {
                    PrimaryButton(if (allowed) "Start ${selected.title}" else "Unlock with Premium",
                        icon = if (allowed) Icons.Default.PlayArrow else Icons.Default.Lock) {
                        if (!allowed) nav.navigate(Routes.PREMIUM)
                        else scope.launch {
                            c.settings.setCategory(cat.slug)
                            c.learning.startPlan(cat.slug, level, selected)
                            nav.navigateTab(Routes.HOME)
                        }
                    }
                }
            }
            if (isActive) {
                items(progress, key = { it.lessonId }) { p ->
                    val open = AccessPolicy.canOpenDay(p.day, premium)
                    val theme = PlanGenerator.themeFor(selected, p.day)
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.navigate(if (open) Routes.lesson(p.day) else Routes.PREMIUM) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(if (p.isComplete) Success else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (p.isComplete) Icon(Icons.Default.Check, "Completed", tint = Color.White)
                            else Text("${p.day}", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Day ${p.day}", fontWeight = FontWeight.SemiBold)
                            Text(theme.title, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!open) Icon(Icons.Default.Lock, "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Text("${p.doneCount}/5", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
