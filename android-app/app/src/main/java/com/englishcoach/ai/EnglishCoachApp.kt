package com.englishcoach.ai

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.room.Room
import com.englishcoach.ai.ads.AdsManager
import com.englishcoach.ai.audio.Speech
import com.englishcoach.ai.billing.BillingManager
import com.englishcoach.ai.data.local.AppDatabase
import com.englishcoach.ai.data.prefs.SettingsStore
import com.englishcoach.ai.ai.ModelManager
import com.englishcoach.ai.ai.TutorEngine
import com.englishcoach.ai.data.repository.ConnectionMonitor
import com.englishcoach.ai.data.repository.LearningRepository
import com.englishcoach.ai.data.repository.OfflinePackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Simple manual dependency container. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val db = Room.databaseBuilder(app, AppDatabase::class.java, "english_coach.db").build()
    val settings = SettingsStore(app)
    val learning = LearningRepository(db)
    val connection = ConnectionMonitor(app)
    val billing = BillingManager(app, settings, scope)
    val models = ModelManager(app, scope)
    val tutor = TutorEngine(app, settings, models, billing, scope)
    val ads = AdsManager(app, scope)
    val speech = Speech(app)
    val packs = OfflinePackManager(app, db, speech)
}

class EnglishCoachApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.billing.connect()
        container.scope.launch { container.settings.settings.collectLatest { container.speech.rate = it.speechRate } }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.models.refresh()
                // Refresh subscription status whenever the app comes back (e.g. connectivity returned).
                container.scope.launch { container.billing.refresh() }
            }
            override fun onStop(owner: LifecycleOwner) {
                container.speech.stop()
                container.tutor.speech.cancel()
                // Free the model's memory while the app is in the background.
                container.scope.launch { container.tutor.release() }
            }
        })
        // Re-check Play when internet returns.
        container.scope.launch {
            container.connection.internet.collectLatest { online -> if (online) container.billing.refresh() }
        }
    }
}
