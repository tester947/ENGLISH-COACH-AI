package com.englishcoach.ai.ui.vocabulary

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.navigation.Routes
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.lesson.WordCard
import kotlinx.coroutines.launch

/** Screen 10 – vocabulary with known/learning tracking, favourites and a review schedule. */
@Composable
fun VocabularyScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val statuses by c.learning.vocabStatus.collectAsStateWithLifecycle(emptyList())
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    val filters = listOf("All", "Due for review", "Learning", "Known", "Favourites")

    val words = remember(premium) {
        Categories.all.filter { AccessPolicy.canUseCategory(it, premium) }
            .flatMap { cat -> cat.vocabulary.filter { AccessPolicy.canUseLevel(it.level, premium) }.map { cat.slug to it } }
            .distinctBy { it.second.word }
    }
    val now = System.currentTimeMillis()
    val shown = words.filter { (_, w) ->
        val st = statuses.firstOrNull { it.word == w.word }
        val matches = query.isBlank() || w.word.contains(query, true) || w.definition.contains(query, true)
        matches && when (filter) {
            "Due for review" -> st != null && st.nextReviewAt <= now
            "Learning" -> st?.status == "learning"
            "Known" -> st?.status == "known"
            "Favourites" -> st?.favourite == true
            else -> true
        }
    }

    Column {
        AppTopBar("Vocabulary", onBack = { nav.popBackStack() })
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Search words") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
        LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("${statuses.count { it.status == "known" }} known · ${statuses.count { it.status == "learning" }} learning · ${words.size} available",
                    style = MaterialTheme.typography.labelMedium)
                if (!premium) TextButton(onClick = { nav.navigate(Routes.PREMIUM) }) { Text("Unlock all categories and levels with Premium") }
            }
            if (shown.isEmpty()) item { EmptyState(Icons.Default.Translate, "No words here yet", "Mark words as known or learning in your lessons.") }
            items(shown, key = { it.second.word }) { (slug, w) ->
                val st = statuses.firstOrNull { it.word == w.word }
                WordCard(w, st?.status, st?.favourite == true,
                    onListen = {
                        val f = c.packs.audioFileFor(slug, w.word)
                        if (f != null) c.speech.playFile(f) else c.speech.speak("${w.word}. ${w.example}")
                    },
                    onKnown = { scope.launch { c.learning.setWordStatus(w.word, "known") } },
                    onLearning = { scope.launch { c.learning.setWordStatus(w.word, "learning") } },
                    onFavourite = { scope.launch { c.learning.toggleFavourite(w.word) } })
            }
        }
    }
}
