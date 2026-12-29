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
import androidx.compose.runtime.saveable.rememberSaveable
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
    private val app by viewModels<StudyModel> {
        val origin = BuildConfig.STUDY_API_ORIGIN.ifEmpty { LOOPBACK }
        val api = SessionApi(origin, interceptor = application as? HttpInterceptor)
        viewModelFactory { initializer { StudyModel(DeviceStore(prefs, origin), api) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val study by app.state.collectAsStateWithLifecycle()
            var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
            var showBuddy by remember { mutableStateOf(prefs.getBoolean("showBuddy", true)) }
            val initialPage = remember {
                intent?.getStringExtra("initial_page")
                    ?.let { raw -> Page.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } }
                    ?: Page.Timer
            }
            val showRecompBadges = remember {
                intent?.getBooleanExtra("recomp_badges", false) ?: false
            }
            val page = rememberSaveable { mutableStateOf(initialPage) }
            key(study.profile?.id) {
                SessionContent(page, study, app, sound, showBuddy, showRecompBadges,
                    onSound = {
                        sound = !sound
                        prefs.edit { putBoolean("sound", sound) }
                    },
                    onBuddy = { show ->
                        showBuddy = show
                        prefs.edit { putBoolean("showBuddy", show) }
                    })
            }
        }
    }
}

@Composable
private fun SessionContent(
    page: MutableState<Page>, study: StudyState, app: StudyModel, sound: Boolean, showBuddy: Boolean,
    showRecompBadges: Boolean,
    onSound: () -> Unit, onBuddy: (Boolean) -> Unit,
) {
    val model = study.timer
    val timer by model.timer.collectAsStateWithLifecycle()
    val sync by model.sync.collectAsStateWithLifecycle()
    val entries by model.entries.collectAsStateWithLifecycle()
    val rests by model.rests.collectAsStateWithLifecycle()
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(model) {
        resumed = true
        model.foreground()
        app.refresh(history = true)
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(resumed, timer, sync.phase, study.profile?.id) {
        if (resumed && study.profile != null) {
            while (true) {
                app.refresh()
                delay(5_000)
            }
        }
    }

    val view = LocalView.current
    val running = timer.phase is TimerPhase.Running
    DisposableEffect(view, running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    CompletionSound(timer.phase, resumed && sound)
    var zone by remember { mutableStateOf(java.time.ZoneId.systemDefault()) }
    var today by remember { mutableStateOf(LocalDate.now(zone)) }
    val remaining by produceState(timer.remainingAt(SystemClock.elapsedRealtime()), timer, resumed) {
        do {
            zone = java.time.ZoneId.systemDefault()
            today = LocalDate.now(zone)
            value = timer.remainingAt(SystemClock.elapsedRealtime())
            if (!resumed) break
            delay(if (running && value > 0) (value - 1) % 1_000 + 1 else 15_000)
        } while (true)
    }
    val days = remember(entries, rests, zone) { timeline(entries, rests, zone) }
    val wallet = remember(study.wallet, study.profile, entries) {
        if (study.profile == null) study.wallet.withGuestTime(entries) else study.wallet
    }
    TimerTheme(if (page.value == Page.Timer || page.value == Page.Plan) timer.data.mode else Mode.Focus) {
        StudyShell(page, study, app, timer, remaining, sync, days, today, wallet,
            sound, onSound, showBuddy, onBuddy, showRecompBadges)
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
