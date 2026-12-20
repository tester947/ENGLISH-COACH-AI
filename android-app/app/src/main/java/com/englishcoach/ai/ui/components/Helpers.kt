package com.englishcoach.ai.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.englishcoach.ai.AppContainer
import kotlinx.coroutines.flow.first

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Called when a whole daily lesson has just been completed – a natural transition.
 * Free users with internet may see a paced interstitial; [then] always runs.
 */
suspend fun showLessonCompleteAd(c: AppContainer, activity: Activity?, then: () -> Unit) {
    val premium = c.billing.isPremium.value
    val online = c.connection.internet.value
    if (premium || !online || activity == null || !c.ads.hasInterstitial()) { then(); return }
    val now = System.currentTimeMillis()
    if (c.settings.shouldShowInterstitial(now)) {
        c.settings.markInterstitialShown(now)
        c.ads.showInterstitial(activity, then)
    } else then()
}

suspend fun AppContainer.isPremiumNow(): Boolean = billing.entitlement.first().isPremium
