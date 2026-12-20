package com.englishcoach.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.englishcoach.ai.ai.AiStatus
import com.englishcoach.ai.ai.LoadState
import com.englishcoach.ai.ai.TutorMode
import com.englishcoach.ai.domain.model.QuizQuestion
import com.englishcoach.ai.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background),
    )
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    if (onClick != null) {
        Card(onClick = onClick, modifier = m, shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
            Column(Modifier.padding(16.dp), content = content)
        }
    } else {
        Card(modifier = m, shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun StatusChip(text: String, color: Color, icon: ImageVector) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Shows that lessons and the AI tutor both work offline, and what AI mode is active. */
@Composable
fun ConnectionStatusRow(ai: AiStatus, internet: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatusChip("Offline lessons ready", Success, Icons.Default.OfflinePin)
        when {
            ai.mode == TutorMode.MODEL && ai.load == LoadState.LOADING -> StatusChip("AI tutor loading…", Warning, Icons.Default.Sync)
            ai.mode == TutorMode.MODEL -> StatusChip("On-device AI ready", Success, Icons.Default.Memory)
            else -> StatusChip("Basic coach (no AI model)", Warning, Icons.Default.Memory)
        }
    }
    if (!internet) {
        Spacer(Modifier.height(6.dp))
        StatusChip("No internet – ads and purchases paused", Warning, Icons.Default.CloudOff)
    }
}

@Composable
fun LockBadge() {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(PremiumGold.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Lock, "Premium", tint = Color(0xFF8A6500), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Premium", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A6500), fontWeight = FontWeight.Bold)
    }
}

@Composable
fun IconCircle(icon: ImageVector, tint: Color = BrightBlue, size: Int = 44) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.55).dp))
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) {
        if (icon != null) { Icon(icon, null); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconCircle(icon, size = 64)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A multiple-choice question card. [selected] is the chosen index or null;
 * after answering it shows the correct answer and explanation.
 */
@Composable
fun QuizCard(
    question: QuizQuestion,
    selected: Int?,
    onSelect: (Int) -> Unit,
    onPlayAudio: ((String) -> Unit)? = null,
) {
    SectionCard {
        if (question.audioText != null && onPlayAudio != null) {
            OutlinedButton(onClick = { onPlayAudio(question.audioText) }) {
                Icon(Icons.Default.VolumeUp, null); Spacer(Modifier.width(6.dp)); Text("Play audio")
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(question.prompt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        question.options.forEachIndexed { i, option ->
            val answered = selected != null
            val isCorrect = i == question.answerIndex
            val bg = when {
                answered && isCorrect -> Success.copy(alpha = 0.15f)
                answered && i == selected -> ErrorRed.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                    .clickable(enabled = !answered) { onSelect(i) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(option, Modifier.weight(1f))
                if (answered && isCorrect) Icon(Icons.Default.CheckCircle, "Correct", tint = Success)
                if (answered && i == selected && !isCorrect) Icon(Icons.Default.Cancel, "Incorrect", tint = ErrorRed)
            }
        }
        if (selected != null && question.explanation.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(question.explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun categoryIcon(slug: String): ImageVector = when (slug) {
    "job" -> Icons.Default.Work
    "office" -> Icons.Default.BusinessCenter
    "student" -> Icons.Default.School
    "food" -> Icons.Default.Restaurant
    "travel" -> Icons.Default.Flight
    "daily-life" -> Icons.Default.Home
    "healthcare" -> Icons.Default.LocalHospital
    "business" -> Icons.Default.TrendingUp
    "public-speaking" -> Icons.Default.RecordVoiceOver
    "kids" -> Icons.Default.ChildCare
    "support" -> Icons.Default.SupportAgent
    else -> Icons.Default.MenuBook
}
