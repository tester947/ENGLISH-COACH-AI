package com.englishcoach.ai.ui.aimodel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.ai.LoadState
import com.englishcoach.ai.ai.ModelState
import com.englishcoach.ai.ai.ModelStatus
import com.englishcoach.ai.ai.OnDeviceModel
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

/** Set up the offline AI tutor: download a small model that runs on this phone. */
@Composable
fun AiModelScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statuses by c.models.statuses.collectAsStateWithLifecycle()
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val selectedId by c.settings.aiModelId.collectAsStateWithLifecycle("")
    var wifiOnly by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf<OnDeviceModel?>(null) }
    val ram = c.models.deviceRamGb
    val recommended = remember { c.models.recommended() }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun startDownload(m: OnDeviceModel) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        c.models.download(m, wifiOnly)
        scope.launch { c.settings.setAiModel(m.id) }
    }

    Column {
        AppTopBar("Offline AI tutor", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconCircle(Icons.Default.Memory, if (ai.mode == TutorMode.MODEL) Success else Warning)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    ai.mode == TutorMode.MODEL && ai.load == LoadState.LOADING -> "Starting ${ai.model?.title}…"
                                    ai.mode == TutorMode.MODEL -> "Using ${ai.model?.title}"
                                    else -> "Using the basic coach"
                                }, fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "The AI runs fully on this phone. After the one-time download it works without internet, and there is no server cost.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    ai.loadError?.let { Spacer(Modifier.height(6.dp)); Text(it, color = ErrorRed, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "This phone: about $ram GB RAM · ${Formatter.formatShortFileSize(context, c.models.freeBytes())} free",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Download on Wi-Fi only", fontWeight = FontWeight.SemiBold)
                            Text("Models are 1.6 to 2.5 GB", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(wifiOnly, { wifiOnly = it })
                    }
                }
            }
            items(statuses, key = { it.model.id }) { st ->
                ModelCard(
                    st = st,
                    recommended = st.model == recommended,
                    tooBig = ram in 1 until st.model.minRamGb,
                    selected = st.model.id == selectedId || (selectedId.isBlank() && ai.model == st.model),
                    onDownload = { startDownload(st.model) },
                    onCancel = { c.models.cancel(st.model) },
                    onDelete = { confirmDelete = st.model },
                    onSelect = { scope.launch { c.settings.setAiModel(st.model.id) } },
                )
            }
            item {
                SectionCard {
                    Text("Speech recognition", fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            !ai.speechAvailable -> "No speech recognition on this phone. You can still type your answers."
                            ai.speechOnDevice -> "Uses this phone's built-in offline speech recognition."
                            else -> "Uses this phone's speech service. For offline use, download the English (offline) language pack in your phone's voice settings."
                        }, style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Text("Open voice settings") }
                }
            }
            item {
                Text(
                    "Without a model, the basic coach still corrects common grammar mistakes offline. AI minutes per day: free 5, Premium 30.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    confirmDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${m.title}?") },
            text = { Text("This frees ${Formatter.formatShortFileSize(context, m.sizeBytes)}. You can download it again later.") },
            confirmButton = { TextButton({ c.models.delete(m); confirmDelete = null }) { Text("Delete", color = ErrorRed) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ModelCard(
    st: ModelStatus,
    recommended: Boolean,
    tooBig: Boolean,
    selected: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onSelect: () -> Unit,
) {
    val context = LocalContext.current
    val m = st.model
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.title, fontWeight = FontWeight.SemiBold)
                Text("${m.description} · ${Formatter.formatShortFileSize(context, m.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (recommended) StatusChip("Recommended for this phone", Success, Icons.Default.ThumbUp)
            if (tooBig) StatusChip("May be slow on this phone", Warning, Icons.Default.Warning)
            if (selected && st.state == ModelState.READY) StatusChip("In use", BrightBlue, Icons.Default.CheckCircle)
        }
        Spacer(Modifier.height(6.dp))
        when (st.state) {
            ModelState.READY -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!selected) Button(onClick = onSelect) { Text("Use this model") }
                OutlinedButton(onClick = onDelete) { Text("Delete") }
            }
            ModelState.DOWNLOADING, ModelState.VERIFYING, ModelState.QUEUED -> {
                Text(
                    when (st.state) {
                        ModelState.QUEUED -> "Waiting for network…"
                        ModelState.VERIFYING -> "Checking file…"
                        else -> "Downloading ${Formatter.formatShortFileSize(context, st.downloadedBytes)} of ${Formatter.formatShortFileSize(context, m.sizeBytes)}"
                    }, style = MaterialTheme.typography.bodySmall,
                )
                if (st.state == ModelState.DOWNLOADING) LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
            ModelState.FAILED -> {
                Text(st.error ?: "Download failed", color = ErrorRed, style = MaterialTheme.typography.bodySmall)
                Button(onClick = onDownload) { Text("Retry") }
            }
            ModelState.NOT_DOWNLOADED -> Button(onClick = onDownload) {
                Text(if (st.downloadedBytes > 0) "Resume download" else "Download")
            }
        }
    }
}
