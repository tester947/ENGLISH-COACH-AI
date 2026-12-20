package com.englishcoach.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.englishcoach.ai.data.prefs.UserSettings
import com.englishcoach.ai.navigation.AppNav
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.theme.EnglishCoachTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as EnglishCoachApp).container
        // Gather ad consent (UMP) and start the Mobile Ads SDK for free users.
        container.ads.gatherConsent(this, container.billing.isPremium.value)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null as UserSettings?)
            CompositionLocalProvider(LocalContainer provides container) {
                EnglishCoachTheme(textScale = settings?.textScale ?: 1f) {
                    settings?.let { s ->
                        // New nav graph once onboarding finishes.
                        key(s.onboarded) { AppNav(startOnboarding = !s.onboarded) }
                    }
                }
            }
        }
    }
}
