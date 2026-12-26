package io.github.kezlab.studytimer

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.delay
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("study", MODE_PRIVATE) }
    private val model by viewModels<TimerViewModel> {
        viewModelFactory {
            initializer { TimerViewModel(StudyStore(prefs), { SessionApi().upload(it) }) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val timer by model.timer.collectAsStateWithLifecycle()
            val sync by model.sync.collectAsStateWithLifecycle()
            val entries by model.entries.collectAsStateWithLifecycle()
            var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
            var resumed by remember { mutableStateOf(false) }
            LifecycleResumeEffect(Unit) {
                resumed = true
                model.foreground()
                onPauseOrDispose { resumed = false }
            }

            val view = LocalView.current
            val running = timer.phase is TimerPhase.Running
            DisposableEffect(view, running) {
                view.keepScreenOn = running
                onDispose { view.keepScreenOn = false }
            }
            CompletionSound(timer.phase, resumed && sound)

            // Refresh display only. The Afsm invocation owns the actual deadline.
            var today by remember { mutableStateOf(LocalDate.now()) }
            val remaining by produceState(timer.remainingAt(SystemClock.elapsedRealtime()), timer, resumed) {
                do {
                    today = LocalDate.now()
                    value = timer.remainingAt(SystemClock.elapsedRealtime())
                    if (!resumed) break
                    delay(if (running && value > 0) (value - 1) % 1_000 + 1 else 30_000)
                } while (true)
            }

            TimerTheme(timer.data.mode) {
                TimerScreen(
                    timer, remaining, today, entries, sync, sound,
                    onSound = {
                        sound = !sound
                        prefs.edit { putBoolean("sound", sound) }
                    },
                    onConfigure = model::configure,
                    onStart = model::start,
                    onPause = model::pause,
                    onReset = model::reset,
                    onRetry = model::retry,
                )
            }
        }
    }
}

@Composable
private fun CompletionSound(phase: TimerPhase, enabled: Boolean) {
    var previous by remember { mutableStateOf(phase) }
    LaunchedEffect(phase) {
        val ended = previous is TimerPhase.Running && phase == TimerPhase.Finished
        previous = phase
        if (ended && enabled) {
            val tone = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, 55)
            } catch (_: RuntimeException) {
                return@LaunchedEffect // An unavailable audio device must not stop the timer.
            }
            try {
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                delay(400)
            } finally {
                tone.release()
            }
        }
    }
}
