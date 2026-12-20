package com.englishcoach.ai.ui.categories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.englishcoach.ai.domain.model.Category
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*

@Composable
fun CategoriesScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Category?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Learn", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Choose a category to build your plan.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { nav.navigate(Routes.GRAMMAR) }, label = { Text("Grammar library") }, leadingIcon = { Icon(Icons.Default.Rule, null) })
                AssistChip(onClick = { nav.navigate(Routes.VOCABULARY) }, label = { Text("Vocabulary") }, leadingIcon = { Icon(Icons.Default.Translate, null) })
            }
        }
        items(Categories.all, key = { it.slug }) { cat ->
            val allowed = AccessPolicy.canUseCategory(cat, premium)
            SectionCard(onClick = { if (allowed) nav.navigate(Routes.level(cat.slug)) else preview = cat }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconCircle(categoryIcon(cat.slug))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (!allowed) LockBadge() else if (!premium) StatusChip("Free", Success, Icons.Default.Check)
                        }
                        Text(cat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { preview = cat }, contentPadding = PaddingValues(0.dp)) { Text("Preview sample lesson") }
                    }
                }
            }
        }
    }

    preview?.let { cat ->
        val allowed = AccessPolicy.canUseCategory(cat, premium)
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(cat.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Scenarios: " + cat.scenarios.joinToString(", "))
                    Text("Sample words", fontWeight = FontWeight.SemiBold)
                    cat.vocabulary.take(3).forEach { Text("• ${it.word} – ${it.definition}", style = MaterialTheme.typography.bodySmall) }
                    Text("Sample roleplay", fontWeight = FontWeight.SemiBold)
                    Text("\"${cat.roleplays.first().opening}\"", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    nav.navigate(if (allowed) Routes.level(cat.slug) else Routes.PREMIUM)
                }) { Text(if (allowed) "Choose level" else "Unlock with Premium") }
            },
            dismissButton = { TextButton({ preview = null }) { Text("Close") } },
        )
    }
}
