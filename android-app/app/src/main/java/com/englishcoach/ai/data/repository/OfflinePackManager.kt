package com.englishcoach.ai.data.repository

import android.content.Context
import com.englishcoach.ai.audio.Speech
import com.englishcoach.ai.data.local.AppDatabase
import com.englishcoach.ai.data.local.DownloadEntity
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Offline course packages (screen 17). Lesson text ships inside the app, so lessons
 * always open offline; a package adds pre-rendered audio for the category's
 * vocabulary and listening dialogues so audio plays instantly without any network.
 */
class OfflinePackManager(context: Context, private val db: AppDatabase, private val speech: Speech) {

    private val root = File(context.filesDir, "packs").apply { mkdirs() }
    val downloads = db.downloads().all()

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    fun packDir(slug: String) = File(root, slug)

    fun audioFileFor(slug: String, text: String): File? =
        File(packDir(slug), fileName(text)).takeIf { it.exists() && it.length() > 0 }

    private fun fileName(text: String) = "a" + Integer.toHexString(text.hashCode()) + ".wav"

    private fun texts(c: Category): List<String> =
        c.vocabulary.flatMap { listOf(it.word, it.example) } +
            c.dialogues.flatMap { d -> d.lines.map { it.text } }

    suspend fun download(category: Category): Boolean {
        val dir = packDir(category.slug).apply { mkdirs() }
        val items = texts(category)
        db.downloads().upsert(DownloadEntity(category.slug, "downloading", 0, 0, PACK_VERSION, dir.absolutePath, System.currentTimeMillis()))
        var ok = 0
        items.forEachIndexed { i, text ->
            val f = File(dir, fileName(text))
            if (f.exists() && f.length() > 0 || speech.synthesizeToFile(text, f)) ok++
            _progress.value = _progress.value + (category.slug to (i + 1f) / items.size)
        }
        _progress.value = _progress.value - category.slug
        val size = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val success = ok == items.size
        db.downloads().upsert(DownloadEntity(category.slug, if (success) "ready" else "failed", size, ok, PACK_VERSION, dir.absolutePath, System.currentTimeMillis()))
        return success
    }

    suspend fun delete(slug: String) {
        packDir(slug).deleteRecursively()
        db.downloads().delete(slug)
    }

    fun totalBytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun freeBytes(): Long = root.usableSpace

    fun categoryOf(slug: String) = Categories.bySlug(slug)

    companion object { const val PACK_VERSION = 1 }
}
