package com.reevan.reevzhabitz
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.reevan.reevzhabitz.timer.TimerNotifications
import com.reevan.reevzhabitz.ui.ReevzHabitzApp
import com.reevan.reevzhabitz.ui.settings.PreferencesViewModel
import com.reevan.reevzhabitz.ui.theme.ReevzHabitzTheme
import com.reevan.reevzhabitz.ui.theme.isDark
import com.reevan.reevzhabitz.util.TodayClock
import com.reevan.reevzhabitz.util.clockChanges
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** How often to look for changes from other devices while the app is on screen. */
private const val CLOUD_CHECK_MILLIS = 60_000L

class MainActivity : ComponentActivity() {

    // Same instance Settings gets from viewModel(), so a theme change applies immediately.
    private val preferences: PreferencesViewModel by viewModels { PreferencesViewModel.Factory }

    // Goes up each time a timer notification is tapped; the app shell then opens the Timer.
    private var openTimerRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        holdFirstFrameUntilSettingsLoad()
        // Only a fresh launch: a recreated Activity (rotation) still carries the old intent.
        if (savedInstanceState == null && intent.opensTimer()) openTimerRequests++

        // Restarted on every return to the foreground, so "today" is re-read after the phone has
        // slept through midnight, then kept ticking while the app stays on screen. A clock, time
        // zone or date change restarts it too: the midnight delay can't see the wall clock jump.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                clockChanges(this@MainActivity).collectLatest {
                    TodayClock.instance.tickAtMidnight()
                }
            }
        }

        // Cloud sync (if signed in): on coming on screen, then every minute while here, to bring in
        // changes made on another device. Changes made here sync by themselves, just after.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val cloud = (application as ReevzHabitzApplication).cloud
                while (true) {
                    cloud.syncSoon()
                    delay(CLOUD_CHECK_MILLIS)
                }
            }
        }

        setContent {
            val settings by preferences.settings.collectAsStateWithLifecycle()
            val themeMode = settings?.themeMode ?: return@setContent
            val dark = themeMode.isDark

            // enableEdgeToEdge() alone picks status bar icon colours from the *phone's* light/dark
            // setting. Re-applying it with the app theme's darkness keeps them legible when the two
            // disagree.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            ReevzHabitzTheme(themeMode = themeMode) {
                ReevzHabitzApp(openTimerRequests = openTimerRequests)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.opensTimer()) openTimerRequests++
    }

    private fun Intent.opensTimer() = getBooleanExtra(TimerNotifications.EXTRA_OPEN_TIMER, false)

    /**
     * Keeps the system splash screen up until the stored theme has been read — a single-row
     * query, so a few milliseconds — instead of drawing the default theme and then switching.
     */
    private fun holdFirstFrameUntilSettingsLoad() {
        val content: View = findViewById(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (preferences.settings.value == null) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }
}
