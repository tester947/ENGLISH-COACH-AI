package com.englishcoach.ai.ai

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs a small LLM fully on the phone with Google's LiteRT-LM runtime.
 * One engine is kept loaded while the app is in use; one generation runs at a time.
 */
class OnDeviceLlm(private val context: Context) {
    private val tag = "OnDeviceLlm"
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedPath: String? = null

    val isLoaded get() = engine != null

    suspend fun load(modelFile: File) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (engine != null && loadedPath == modelFile.absolutePath) return@withLock
            closeLocked()
            val config = EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                maxNumTokens = 2048,
                cacheDir = context.cacheDir.absolutePath,
            )
            val e = Engine(config)
            e.initialize() // can take several seconds
            engine = e
            loadedPath = modelFile.absolutePath
            Log.i(tag, "Loaded ${modelFile.name}")
        }
    }

    /** history: pairs of (isLearner, text), oldest first. */
    suspend fun generate(system: String, history: List<Pair<Boolean, String>>, message: String): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val e = engine ?: throw IllegalStateException("Model not loaded")
            val conversation = e.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(system),
                    initialMessages = history.map { (learner, text) -> if (learner) Message.user(text) else Message.model(text) },
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.3, seed = 0),
                )
            )
            conversation.use { conv ->
                val reply = conv.sendMessage(message)
                reply.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
            }
        }
    }

    suspend fun close() = mutex.withLock { closeLocked() }

    private fun closeLocked() {
        runCatching { engine?.close() }
        engine = null
        loadedPath = null
    }
}
