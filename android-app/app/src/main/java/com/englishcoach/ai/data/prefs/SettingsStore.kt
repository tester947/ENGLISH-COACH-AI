package com.englishcoach.ai.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.englishcoach.ai.domain.model.Entitlement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "settings")

data class UserSettings(
    val onboarded: Boolean = false,
    val displayName: String = "",
    val level: String = "beginner",
    val category: String = "daily-life",
    val serverUrl: String = "",
    val speechRate: Float = 0.9f,
    val tutorVoiceFromPc: Boolean = true,
    val textScale: Float = 1f,
)

class SettingsStore(private val context: Context) {

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val name = stringPreferencesKey("display_name")
        val level = stringPreferencesKey("level")
        val category = stringPreferencesKey("category")
        val serverUrl = stringPreferencesKey("server_url")
        val speechRate = floatPreferencesKey("speech_rate")
        val pcVoice = booleanPreferencesKey("pc_voice")
        val textScale = floatPreferencesKey("text_scale")
        val premium = booleanPreferencesKey("ent_premium")
        val entState = stringPreferencesKey("ent_state")
        val entChecked = longPreferencesKey("ent_checked")
        val lastInterstitial = longPreferencesKey("last_interstitial")
        val lessonsSinceAd = intPreferencesKey("lessons_since_ad")
        val bonusDate = stringPreferencesKey("bonus_date")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            onboarded = p[K.onboarded] ?: false,
            displayName = p[K.name] ?: "",
            level = p[K.level] ?: "beginner",
            category = p[K.category] ?: "daily-life",
            serverUrl = p[K.serverUrl] ?: "",
            speechRate = p[K.speechRate] ?: 0.9f,
            tutorVoiceFromPc = p[K.pcVoice] ?: true,
            textScale = p[K.textScale] ?: 1f,
        )
    }

    val entitlement: Flow<Entitlement> = context.dataStore.data.map { p ->
        Entitlement(p[K.premium] ?: false, p[K.entState] ?: "none", p[K.entChecked] ?: 0L)
    }

    val bonusDate: Flow<String> = context.dataStore.data.map { it[K.bonusDate] ?: "" }

    suspend fun current() = settings.first()

    suspend fun update(block: (MutablePreferences) -> Unit) = context.dataStore.edit(block)

    suspend fun setOnboarded(name: String, level: String) = update {
        it[K.onboarded] = true; it[K.name] = name; it[K.level] = level
    }
    suspend fun setName(name: String) = update { it[K.name] = name }
    suspend fun setLevel(level: String) = update { it[K.level] = level }
    suspend fun setCategory(category: String) = update { it[K.category] = category }
    suspend fun setServerUrl(url: String) = update { it[K.serverUrl] = url }
    suspend fun setSpeechRate(rate: Float) = update { it[K.speechRate] = rate }
    suspend fun setPcVoice(enabled: Boolean) = update { it[K.pcVoice] = enabled }
    suspend fun setTextScale(scale: Float) = update { it[K.textScale] = scale }
    suspend fun setBonusDate(date: String) = update { it[K.bonusDate] = date }

    suspend fun saveEntitlement(e: Entitlement) = update {
        it[K.premium] = e.isPremium; it[K.entState] = e.state; it[K.entChecked] = e.checkedAt
    }

    /** Interstitial pacing: at most one every 3 lessons and 4 minutes. */
    suspend fun shouldShowInterstitial(now: Long): Boolean {
        val p = context.dataStore.data.first()
        val count = (p[K.lessonsSinceAd] ?: 0) + 1
        val last = p[K.lastInterstitial] ?: 0L
        update { it[K.lessonsSinceAd] = count }
        return count >= 2 && now - last > 4 * 60_000
    }

    suspend fun markInterstitialShown(now: Long) = update {
        it[K.lastInterstitial] = now; it[K.lessonsSinceAd] = 0
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
        secure.edit().clear().apply()
    }

    // ---------------- Secure storage (device token) ----------------
    private val secure: SharedPreferences by lazy {
        try {
            EncryptedSharedPreferences.create(
                "secure_prefs",
                MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Keystore problems on some devices: fall back to private prefs.
            context.getSharedPreferences("secure_prefs_fallback", Context.MODE_PRIVATE)
        }
    }

    var deviceToken: String?
        get() = secure.getString("device_token", null)
        set(value) { secure.edit().putString("device_token", value).apply() }

    val deviceId: String
        get() = secure.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            secure.edit().putString("device_id", it).apply()
        }
}
