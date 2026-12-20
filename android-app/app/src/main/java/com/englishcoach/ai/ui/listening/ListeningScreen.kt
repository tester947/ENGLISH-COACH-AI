package com.englishcoach.ai.ui.listening

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.englishcoach.ai.domain.model.ListeningItem
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.lesson.ListeningSection

/** Screen 12 – listening practice (fully offline, on-device voice). */
@Composable
fun ListeningScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<ListeningItem?>(null) }
    var done by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(open?.title ?: "Listening practice", onBack = { c.speech.stop(); if (open != null) { open = null; done = false } else nav.popBackStack() })
        val item = open
        if (item != null) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ListeningSection(item, done) { done = true }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Categories.all.forEach { cat ->
                    items(cat.dialogues, key = { it.id }) { d ->
                        val allowed = AccessPolicy.canUseCategory(cat, premium) && AccessPolicy.canUseLevel(d.level, premium)
                        SectionCard(onClick = { if (allowed) open = d else nav.navigate(Routes.PREMIUM) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconCircle(categoryIcon(cat.slug), size = 36)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(d.title, fontWeight = FontWeight.SemiBold)
                                    Text("${cat.title} · ${d.level.title}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (!allowed) LockBadge()
                            }
                        }
                    }
                }
            }
        }
    }
}
