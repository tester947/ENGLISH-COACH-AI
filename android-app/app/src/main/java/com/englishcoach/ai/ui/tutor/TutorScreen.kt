package com.englishcoach.ai.ui.tutor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.englishcoach.ai.ai.LoadState
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

/** Screens 08 (AI speaking tutor) and 13 (roleplay). No ads are shown here. */
@Composable
fun TutorScreen(nav: NavHostController, mode: String, scenarioId: String, lessonDay: Int?) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan by c.learning.activePlan.collectAsStateWithLifecycle(null)
    val scenario = remember(scenarioId) { Categories.all.flatMap { it.roleplays }.firstOrNull { it.id == scenarioId } }
    val lessonId = plan?.let { p -> lessonDay?.let { c.learning.lessonFor(p, it).id } }
    val vm: TutorViewModel = viewModel(key = "tutor-$mode-$scenarioId-$lessonDay") {
        TutorViewModel(c, mode, scenario, lessonId)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val ai by c.tutor.status.collectAsStateWithLifecycle()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    var showHints by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val connected = true

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.clearError().also { }
    }
    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(state.items.size) { if (state.items.isNotEmpty()) listState.animateScrollToItem(state.items.size - 1) }
    DisposableEffect(Unit) { onDispose { vm.stopAudio() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        AppTopBar(scenario?.title ?: "AI Tutor", onBack = { nav.popBackStack() }, actions = {
            if (scenario != null) IconButton(onClick = { showHints = !showHints }) { Icon(Icons.Default.Lightbulb, "Hints") }
            if (mode != "tutor" || scenario != null) TextButton(onClick = {
                vm.finish()
                if (mode == "lesson" && lessonId != null && plan != null) scope.launch {
                    c.learning.markActivity(c.learning.lessonFor(plan!!, lessonDay!!), com.englishcoach.ai.domain.model.Activity.SPEAKING)
                }
            }) { Text("Finish") }
        })

        if (ai.mode != TutorMode.MODEL || ai.load == LoadState.ERROR) {
            Surface(color = Warning.copy(alpha = 0.12f)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Memory, null, tint = Warning)
                    Spacer(Modifier.width(8.dp))
                    Text(ai.loadError ?: "Basic coach: checks common mistakes. Download the free AI model for full conversations.",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { nav.navigate(Routes.AI_MODEL) }) { Text("Set up") }
                }
            }
        } else if (ai.load == LoadState.LOADING) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Loading the AI tutor on your phone (first time can take ~10 s)…",
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
        }
        Text("AI time left today: ${ai.secondsRemaining / 60} min ${ai.secondsRemaining % 60} s",
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (scenario == null && mode == "tutor") TopicPicker(vm, premium)

        if (showHints && scenario != null) {
            SectionCard(Modifier.padding(horizontal = 16.dp)) {
                Text("You: ${scenario.learnerRole} · Tutor: ${scenario.tutorRole}", fontWeight = FontWeight.SemiBold)
                scenario.hints.forEach { Text("💡 $it", style = MaterialTheme.typography.bodySmall) }
            }
        }

        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.items, key = { it.id }) { item ->
                if (item.fromLearner) LearnerBubble(item, onOpenFeedback = { id -> nav.navigate(Routes.feedback(id)) })
                else TutorBubble(item.text, onReplay = { vm.replay(item.text) })
            }
            if (state.busy) item { Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text(state.busyLabel)
            } }
            if (state.finished) item {
                SectionCard {
                    Text("Session finished", fontWeight = FontWeight.Bold)
                    val corrections = state.items.count { it.mistakeId != null }
                    val turns = state.items.count { it.fromLearner }
                    Text("You spoke $turns time${if (turns == 1) "" else "s"}. $corrections correction${if (corrections == 1) "" else "s"} saved for revision.")
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Done") { nav.popBackStack() }
                }
            }
        }

        state.error?.let { err ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(err, color = MaterialTheme.colorScheme.onErrorContainer)
                    if (state.limitReached && !premium) TextButton(onClick = { nav.navigate(Routes.PREMIUM) }) {
                        Text("Get ${AccessPolicy.PREMIUM_AI_MINUTES} AI minutes a day with Premium")
                    }
                }
            }
        }

        // Input area: hold-to-talk mic + text box.
        Surface(shadowElevation = 6.dp) {
            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.recording) {
                    Text("Listening… %.0fs".format(state.elapsedMs / 1000f), color = ErrorRed, fontWeight = FontWeight.SemiBold)
                    if (state.partial.isNotBlank()) Text("“${state.partial}”", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.take(1500) }, modifier = Modifier.weight(1f),
                        placeholder = { Text("Type in English…") }, maxLines = 3, enabled = connected && !state.busy && !state.finished,
                    )
                    Spacer(Modifier.width(8.dp))
                    if (text.isNotBlank()) {
                        FilledIconButton(onClick = { vm.sendText(text); text = "" }, enabled = connected && !state.busy) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Send")
                        }
                    } else {
                        MicButton(
                            recording = state.recording, level = state.level,
                            enabled = ai.speechAvailable && !state.busy && !state.finished,
                            onToggle = {
                                if (!hasMic()) permission.launch(Manifest.permission.RECORD_AUDIO)
                                else if (state.recording) vm.stopRecording() else vm.startRecording()
                            },
                        )
                    }
                }
                Text(if (!ai.speechAvailable) "Speech recognition isn't available on this phone – type instead"
                    else if (state.recording) "Tap to stop and send" else "Tap the mic and speak – it stops when you pause",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TopicPicker(vm: TutorViewModel, premium: Boolean) {
    var cat by remember { mutableStateOf(vm.category) }
    var level by remember { mutableStateOf(vm.level) }
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            AssistChip(onClick = { expanded = true }, label = { Text(Categories.bySlug(cat).title) }, leadingIcon = { Icon(categoryIcon(cat), null) })
            DropdownMenu(expanded, { expanded = false }) {
                Categories.all.forEach { item ->
                    val allowed = AccessPolicy.canUseCategory(item, premium)
                    DropdownMenuItem(text = { Text(item.title + if (allowed) "" else "  🔒") }, enabled = allowed, onClick = {
                        cat = item.slug; expanded = false; vm.setTopic(cat, level)
                    })
                }
            }
        }
        Level.entries.forEach { l ->
            val allowed = AccessPolicy.canUseLevel(l, premium)
            FilterChip(selected = level == l, enabled = allowed, onClick = { level = l; vm.setTopic(cat, level) }, label = { Text(l.title.take(5)) })
        }
    }
}

@Composable
private fun MicButton(recording: Boolean, level: Float, enabled: Boolean, onToggle: () -> Unit) {
    val scale = if (recording) 1f + level.coerceIn(0f, 1f) * 0.4f else 1f
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
        if (recording) Box(Modifier.size(64.dp).scale(scale).clip(CircleShape).background(ErrorRed.copy(alpha = 0.2f)))
        FilledIconButton(
            onClick = onToggle, enabled = enabled, modifier = Modifier.size(56.dp).semantics { contentDescription = if (recording) "Stop recording" else "Start recording" },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (recording) ErrorRed else BrightBlue),
        ) { Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null, tint = Color.White) }
    }
}

@Composable
private fun TutorBubble(text: String, onReplay: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        IconCircle(Icons.Default.SmartToy, size = 36)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.clip(RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)).background(Color.White).padding(12.dp).weight(1f, fill = false)) {
            Text(text)
            TextButton(onClick = onReplay, contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Default.VolumeUp, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Replay")
            }
        }
    }
}

@Composable
private fun LearnerBubble(item: ChatItem, onOpenFeedback: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(Modifier.clip(RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp)) {
            Text(item.text)
        }
        val r = item.response
        if (r != null && !r.isCorrect && !r.correction.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Card(onClick = { item.mistakeId?.let(onOpenFeedback) }, colors = CardDefaults.cardColors(containerColor = Warning.copy(alpha = 0.12f))) {
                Column(Modifier.padding(12.dp)) {
                    Text("Better: ${r.correction}", fontWeight = FontWeight.SemiBold)
                    r.explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (item.mistakeId != null) Text("Tap for details and practice", style = MaterialTheme.typography.labelSmall, color = BrightBlue)
                }
            }
        } else if (r != null && r.isCorrect) {
            Spacer(Modifier.height(4.dp))
            StatusChip("Great sentence!", Success, Icons.Default.Check)
        }
    }
}
