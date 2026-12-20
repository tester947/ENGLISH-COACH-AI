package com.englishcoach.ai.ai

import android.app.ActivityManager
import android.content.Context
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import java.io.File

enum class ModelState { NOT_DOWNLOADED, QUEUED, DOWNLOADING, VERIFYING, READY, FAILED }

data class ModelStatus(
    val model: OnDeviceModel,
    val state: ModelState,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0,
    val error: String? = null,
)

/** Downloads, verifies and stores on-device models (runs in WorkManager so it survives the app closing). */
class ModelManager(private val context: Context, scope: CoroutineScope) {

    private val dir = modelsDir(context)
    private val wm = WorkManager.getInstance(context)

    fun fileFor(m: OnDeviceModel) = fileFor(context, m)
    fun partFileFor(m: OnDeviceModel) = partFileFor(context, m)
    fun isReady(m: OnDeviceModel) = isReady(context, m)

    val deviceRamGb: Int by lazy {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        Math.round(info.totalMem / 1_073_741_824.0).toInt()
    }

    fun recommended(): OnDeviceModel = if (deviceRamGb >= 8) ModelCatalog.GEMMA4_E2B else ModelCatalog.QWEN_1_5B

    private val refreshTick = MutableStateFlow(0)

    val statuses: StateFlow<List<ModelStatus>> = combine(
        wm.getWorkInfosByTagFlow(TAG), refreshTick,
    ) { infos, _ ->
        ModelCatalog.all.map { m ->
            val info = infos.filter { it.tags.contains("model:${m.id}") }.maxByOrNull { it.runAttemptCount }
                ?.takeIf { !it.state.isFinished || it.state == WorkInfo.State.FAILED }
            when {
                isReady(m) -> ModelStatus(m, ModelState.READY, 1f, m.sizeBytes)
                info == null -> ModelStatus(m, ModelState.NOT_DOWNLOADED, downloadedBytes = partFileFor(m).length())
                info.state == WorkInfo.State.FAILED ->
                    ModelStatus(m, ModelState.FAILED, error = info.outputData.getString(ModelDownloadWorker.KEY_ERROR) ?: "Download failed")
                info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                    ModelStatus(m, ModelState.QUEUED, downloadedBytes = partFileFor(m).length())
                else -> {
                    val done = info.progress.getLong(ModelDownloadWorker.KEY_BYTES, partFileFor(m).length())
                    val verifying = info.progress.getBoolean(ModelDownloadWorker.KEY_VERIFYING, false)
                    ModelStatus(m, if (verifying) ModelState.VERIFYING else ModelState.DOWNLOADING, done.toFloat() / m.sizeBytes, done)
                }
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, ModelCatalog.all.map { ModelStatus(it, if (isReady(it)) ModelState.READY else ModelState.NOT_DOWNLOADED) })

    fun download(m: OnDeviceModel, wifiOnly: Boolean) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL to m.id))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
            .addTag(TAG).addTag("model:${m.id}")
            .build()
        wm.enqueueUniqueWork("model-${m.id}", ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(m: OnDeviceModel) { wm.cancelUniqueWork("model-${m.id}") }

    fun delete(m: OnDeviceModel) {
        cancel(m)
        fileFor(m).delete(); partFileFor(m).delete()
        wm.pruneWork()
        refreshTick.value++
    }

    fun refresh() { refreshTick.value++ }

    fun freeBytes(): Long = dir.usableSpace

    companion object {
        const val TAG = "model-download"
        fun modelsDir(c: Context) = File(c.filesDir, "models").apply { mkdirs() }
        fun fileFor(c: Context, m: OnDeviceModel) = File(modelsDir(c), m.fileName)
        fun partFileFor(c: Context, m: OnDeviceModel) = File(modelsDir(c), m.fileName + ".part")
        fun isReady(c: Context, m: OnDeviceModel) = fileFor(c, m).let { it.exists() && it.length() == m.sizeBytes }
    }
}
