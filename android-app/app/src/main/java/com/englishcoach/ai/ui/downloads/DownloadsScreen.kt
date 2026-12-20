package com.englishcoach.ai.ui.downloads

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

/** Screen 17 – offline downloads and storage. */
@Composable
fun DownloadsScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val downloads by c.packs.downloads.collectAsStateWithLifecycle(emptyList())
    val progress by c.packs.progress.collectAsStateWithLifecycle()
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val used = remember(downloads, refresh) { c.packs.totalBytes() }
    val free = remember(downloads, refresh) { c.packs.freeBytes() }

    Column {
        AppTopBar("Offline downloads", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionCard {
                    Text("Storage", fontWeight = FontWeight.Bold)
                    Text("Audio packs use ${Formatter.formatShortFileSize(context, used)} · ${Formatter.formatShortFileSize(context, free)} free on device")
                    if (free < 200L * 1024 * 1024) StatusChip("Low storage", Warning, Icons.Default.Storage)
                    Spacer(Modifier.height(6.dp))
                    Text("All lesson text, quizzes and your progress are always stored on this phone. Packs add pre-recorded audio for instant offline listening.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SectionCard {
                    Text("AI tutor model", fontWeight = FontWeight.Bold)
                    val m = ai.model
                    Text(if (m != null) "${m.title} is on this phone (${Formatter.formatShortFileSize(context, m.sizeBytes)})"
                        else "Not downloaded. The basic coach works offline until you add one.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { nav.navigate(Routes.AI_MODEL) }) { Text("Manage AI model") }
                }
            }
            items(Categories.all, key = { it.slug }) { cat ->
                val allowed = AccessPolicy.canUseCategory(cat, premium)
                val d = downloads.firstOrNull { it.packageId == cat.slug }
                val p = progress[cat.slug]
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(categoryIcon(cat.slug), size = 36)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cat.title, fontWeight = FontWeight.SemiBold)
                            Text(when {
                                p != null -> "Downloading… ${(p * 100).toInt()}%"
                                d?.status == "ready" -> "Downloaded · ${Formatter.formatShortFileSize(context, d.sizeBytes)}"
                                d?.status == "failed" -> "Incomplete – tap retry"
                                else -> "${cat.vocabulary.size} words · ${cat.dialogues.size} dialogues"
                            }, style = MaterialTheme.typography.bodySmall)
                        }
                        when {
                            !allowed -> TextButton(onClick = { nav.navigate(Routes.PREMIUM) }) { LockBadge() }
                            p != null -> CircularProgressIndicator(progress = { p }, modifier = Modifier.size(28.dp))
                            d?.status == "ready" -> IconButton(onClick = { scope.launch { c.packs.delete(cat.slug); refresh++ } }) {
                                Icon(Icons.Default.Delete, "Delete ${cat.title} package", tint = ErrorRed)
                            }
                            else -> IconButton(onClick = { scope.launch { c.packs.download(cat); refresh++ } }) {
                                Icon(if (d?.status == "failed") Icons.Default.Refresh else Icons.Default.Download, "Download ${cat.title} package", tint = BrightBlue)
                            }
                        }
                    }
                    if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
