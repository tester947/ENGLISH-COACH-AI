package com.englishcoach.ai.ai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Resumable model download (HTTP Range) with SHA-256 verification and a progress notification. */
class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val model = ModelCatalog.byId(inputData.getString(KEY_MODEL)) ?: return@withContext Result.failure()
        val app = applicationContext
        val target = ModelManager.fileFor(app, model)
        val part = ModelManager.partFileFor(app, model)
        if (ModelManager.isReady(app, model)) return@withContext Result.success()
        if (ModelManager.modelsDir(app).usableSpace < model.sizeBytes - part.length() + 200L * 1024 * 1024) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Not enough free storage. Free up ${model.sizeBytes / 1_000_000 + 200} MB and try again."))
        }
        runCatching { setForeground(foregroundInfo(model, 0)) }

        try {
            var have = part.length().coerceAtMost(model.sizeBytes)
            if (have < model.sizeBytes) {
                val req = Request.Builder().url(model.url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 200 && have > 0) { have = 0; part.delete() } // server ignored Range
                    if (resp.code !in listOf(200, 206)) throw IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IOException("Empty response")
                    FileOutputStream(part, have > 0).use { out ->
                        val buf = ByteArray(256 * 1024)
                        val input = body.byteStream()
                        var lastReport = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            have += n
                            if (have - lastReport > 8L * 1024 * 1024) {
                                lastReport = have
                                setProgress(workDataOf(KEY_BYTES to have))
                                runCatching { setForeground(foregroundInfo(model, (have * 100 / model.sizeBytes).toInt())) }
                            }
                        }
                    }
                }
            }
            if (part.length() != model.sizeBytes) throw IOException("Incomplete download")
            setProgress(workDataOf(KEY_BYTES to have, KEY_VERIFYING to true))
            if (sha256(part) != model.sha256) {
                part.delete()
                return@withContext Result.failure(workDataOf(KEY_ERROR to "Downloaded file was corrupted. Please try again."))
            }
            if (!part.renameTo(target)) throw IOException("Could not save model")
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 5) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to "Download failed: ${e.message}"))
        }
    }

    private fun sha256(file: java.io.File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1024 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun foregroundInfo(model: OnDeviceModel, percent: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "AI model download", NotificationManager.IMPORTANCE_LOW))
        }
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${model.title}")
            .setContentText("$percent% · the AI tutor will work offline when finished")
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIF_ID, n)
    }

    companion object {
        const val KEY_MODEL = "model"
        const val KEY_BYTES = "bytes"
        const val KEY_VERIFYING = "verifying"
        const val KEY_ERROR = "error"
        private const val CHANNEL = "model_download"
        private const val NOTIF_ID = 4201
    }
}
