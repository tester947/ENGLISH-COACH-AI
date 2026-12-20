package com.englishcoach.ai.ui.levels

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*

@Composable
fun LevelScreen(nav: NavHostController, categorySlug: String) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val cat = Categories.bySlug(categorySlug)
    val suggested = Level.fromSlug(settings?.level)

    Column {
        AppTopBar(cat.title, onBack = { nav.popBackStack() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose your level", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Level.entries.forEach { level ->
                val allowed = AccessPolicy.canUseLevel(level, premium)
                SectionCard(onClick = { nav.navigate(if (allowed) Routes.plan(cat.slug, level.slug) else Routes.PREMIUM) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(when (level) {
                            Level.BEGINNER -> Icons.Default.Spa
                            Level.INTERMEDIATE -> Icons.Default.Forum
                            Level.ADVANCED -> Icons.Default.EmojiEvents
                        })
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(level.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (level == suggested) StatusChip("Suggested", BrightBlue, Icons.Default.Star)
                                if (!allowed) { Spacer(Modifier.width(6.dp)); LockBadge() }
                            }
                            Text(level.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
