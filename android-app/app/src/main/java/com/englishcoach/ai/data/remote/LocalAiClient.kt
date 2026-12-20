package com.englishcoach.ai.data.remote

import android.os.Build
import com.englishcoach.ai.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

class AiException(message: String, val code: Int = 0) : IOException(message)

/**
 * Client for the user's own PC (local AI server) over the private Wi-Fi/LAN.
 * No cloud AI is used. Every AI call carries the paired device token.
 */
class LocalAiClient(private val settings: SettingsStore) {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val jsonType = "application/json".toMediaType()

    private val quick = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    // CPU-only PCs can be slow: allow long reads for AI calls.
    private val slow = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    companion object {
        /** Only private network addresses are allowed (blueprint 3.3: never the public internet). */
        fun isPrivateHost(host: String): Boolean {
            val h = host.lowercase()
            if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home")) return true
            val parts = h.split(".").mapNotNull { it.toIntOrNull() }
            if (parts.size != 4) return false
            return when {
                parts[0] == 10 -> true
                parts[0] == 127 -> true
                parts[0] == 192 && parts[1] == 168 -> true
                parts[0] == 172 && parts[1] in 16..31 -> true
                parts[0] == 169 && parts[1] == 254 -> true
                parts[0] == 100 && parts[1] in 64..127 -> true // CGNAT / Tailscale
                else -> false
            }
        }

        /** Accepts "192.168.1.20", "192.168.1.20:8000" or a full URL. */
        fun normalizeUrl(input: String): String? {
            var s = input.trim().trimEnd('/')
            if (s.isEmpty()) return null
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
            return try {
                val uri = URI(s)
                val host = uri.host ?: return null
                if (!isPrivateHost(host)) return null
                val port = if (uri.port == -1) (if (uri.scheme == "https") 443 else 8000) else uri.port
                "${uri.scheme}://$host:$port"
            } catch (e: Exception) {
                null
            }
        }
    }

    private suspend fun base(): String =
        settings.current().serverUrl.ifBlank { throw AiException("PC not paired. Pair your PC in Profile → Local PC pairing.") }

    private fun authed(builder: Request.Builder): Request.Builder {
        val token = settings.deviceToken ?: throw AiException("PC not paired", 401)
        return builder.header("Authorization", "Bearer $token")
    }

    private inline fun <reified T> execute(client: OkHttpClient, request: Request): T {
        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching { json.decodeFromString<ErrorBody>(body).detail }.getOrNull()
                throw AiException(detail?.ifBlank { null } ?: "PC server error (${resp.code})", resp.code)
            }
            return json.decodeFromString(body)
        }
    }

    suspend fun health(url: String? = null): HealthResponse = withContext(Dispatchers.IO) {
        val b = url ?: base()
        execute(quick, Request.Builder().url("$b/health").get().build())
    }

    suspend fun pair(url: String, code: String): PairConfirmResponse = withContext(Dispatchers.IO) {
        val body = json.encodeToString(
            PairConfirmRequest(code.trim(), settings.deviceId, "${Build.MANUFACTURER} ${Build.MODEL}")
        ).toRequestBody(jsonType)
        execute<PairConfirmResponse>(slow, Request.Builder().url("$url/v1/pair/confirm").post(body).build())
    }

    suspend fun chat(req: ChatRequest): TutorResponse = withContext(Dispatchers.IO) {
        val body = json.encodeToString(req).toRequestBody(jsonType)
        execute(slow, authed(Request.Builder().url("${base()}/v1/ai/chat").post(body)).build())
    }

    suspend fun correct(text: String, level: String): TutorResponse = withContext(Dispatchers.IO) {
        val body = json.encodeToString(mapOf("text" to text, "level" to level)).toRequestBody(jsonType)
        execute(slow, authed(Request.Builder().url("${base()}/v1/ai/correct").post(body)).build())
    }

    suspend fun transcribe(wav: File): TranscribeResponse = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("audio", wav.name, wav.asRequestBody("audio/wav".toMediaType()))
            .build()
        execute(slow, authed(Request.Builder().url("${base()}/v1/ai/transcribe").post(multipart)).build())
    }

    /** Returns WAV bytes generated by Piper on the PC. */
    suspend fun speak(text: String, out: File): File = withContext(Dispatchers.IO) {
        val body = json.encodeToString(SpeakRequest(text)).toRequestBody(jsonType)
        slow.newCall(authed(Request.Builder().url("${base()}/v1/ai/speak").post(body)).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw AiException("Voice unavailable (${resp.code})", resp.code)
            out.outputStream().use { o -> resp.body!!.byteStream().copyTo(o) }
        }
        out
    }

    suspend fun evaluate(req: EvaluateRequest): EvaluateResponse = withContext(Dispatchers.IO) {
        val body = json.encodeToString(req).toRequestBody(jsonType)
        execute(slow, authed(Request.Builder().url("${base()}/v1/ai/evaluate").post(body)).build())
    }

    suspend fun usage(): UsageResponse = withContext(Dispatchers.IO) {
        execute(quick, authed(Request.Builder().url("${base()}/v1/usage").get()).build())
    }

    suspend fun reportEntitlement(req: EntitlementRequest): EntitlementResponse = withContext(Dispatchers.IO) {
        val body = json.encodeToString(req).toRequestBody(jsonType)
        execute(quick, authed(Request.Builder().url("${base()}/v1/entitlement").post(body)).build())
    }

    suspend fun deleteServerData() = withContext(Dispatchers.IO) {
        val req = authed(Request.Builder().url("${base()}/v1/me").delete()).build()
        quick.newCall(req).execute().close()
    }
}
