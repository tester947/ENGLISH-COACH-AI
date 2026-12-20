package com.englishcoach.ai.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.englishcoach.ai.domain.model.Entitlement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class UserSettings(
    val onboarded: Boolean = false,
    val displayName: String = "",
    val level: String = "beginner",
    val category: String = "daily-life",
    val speechRate: Float = 0.9f,
    val naturalVoice: Boolean = true,
    val textScale: Float = 1f,
)

class SettingsStore(private val context: Context) {

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val name = stringPreferencesKey("display_name")
        val level = stringPreferencesKey("level")
        val category = stringPreferencesKey("category")
        val speechRate = floatPreferencesKey("speech_rate")
        val pcVoice = booleanPreferencesKey("pc_voice")
        val textScale = floatPreferencesKey("text_scale")
        val premium = booleanPreferencesKey("ent_premium")
        val entState = stringPreferencesKey("ent_state")
        val entChecked = longPreferencesKey("ent_checked")
        val lastInterstitial = longPreferencesKey("last_interstitial")
        val lessonsSinceAd = intPreferencesKey("lessons_since_ad")
        val bonusDate = stringPreferencesKey("bonus_date")
        val aiModel = stringPreferencesKey("ai_model")
        val usageDate = stringPreferencesKey("usage_date")
        val usageSeconds = intPreferencesKey("usage_seconds")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            onboarded = p[K.onboarded] ?: false,
            displayName = p[K.name] ?: "",
            level = p[K.level] ?: "beginner",
            category = p[K.category] ?: "daily-life",
            speechRate = p[K.speechRate] ?: 0.9f,
            naturalVoice = p[K.pcVoice] ?: true,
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
    suspend fun setSpeechRate(rate: Float) = update { it[K.speechRate] = rate }
    suspend fun setNaturalVoice(enabled: Boolean) = update { it[K.pcVoice] = enabled }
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
    }

    // ---------------- On-device AI ----------------
    val aiModelId: Flow<String> = context.dataStore.data.map { it[K.aiModel] ?: "" }
    suspend fun setAiModel(id: String) = update { it[K.aiModel] = id }

    /** Seconds of AI speaking practice used today (limit enforced on the device). */
    val usageToday: Flow<Int> = context.dataStore.data.map { p ->
        if (p[K.usageDate] == java.time.LocalDate.now().toString()) p[K.usageSeconds] ?: 0 else 0
    }

    suspend fun addUsage(seconds: Int): Int {
        var total = 0
        update { p ->
            val today = java.time.LocalDate.now().toString()
            val cur = if (p[K.usageDate] == today) p[K.usageSeconds] ?: 0 else 0
            total = cur + seconds
            p[K.usageDate] = today; p[K.usageSeconds] = total
        }
        return total
    }
}
