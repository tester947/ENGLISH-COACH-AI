package com.englishcoach.ai.ui.roleplay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*

@Composable
fun RoleplayScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    Column {
        AppTopBar("Roleplay", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Categories.all.forEach { cat ->
                item(key = cat.slug) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(categoryIcon(cat.slug), size = 32)
                        Spacer(Modifier.width(8.dp))
                        Text(cat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                items(cat.roleplays, key = { it.id }) { r ->
                    val allowed = AccessPolicy.canUseCategory(cat, premium) && AccessPolicy.canUseLevel(r.level, premium)
                    SectionCard(onClick = { nav.navigate(if (allowed) Routes.tutor("roleplay", r.id) else Routes.PREMIUM) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.title, fontWeight = FontWeight.SemiBold)
                                Text("${r.level.title} · You are the ${r.learnerRole.lowercase()}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (!allowed) LockBadge()
                        }
                    }
                }
            }
        }
    }
}
