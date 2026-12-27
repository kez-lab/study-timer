package io.github.kezlab.studytimer

import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kezlab.inappmcp.InAppMcpConfig
import io.github.kezlab.inappmcp.ToolResult

// Use the same store and default key as MainActivity’s viewModels delegate. Only the UI may create the model.
// The server turns lookup failures into tool errors, leaving the registration available for a retry.
private val lookupOnly = viewModelFactory {
    initializer<StudyModel> { error("Study screen is not ready") }
}

internal fun ViewModelStore.requireStudyModel(): StudyModel =
    ViewModelProvider.create(this, lookupOnly)[StudyModel::class]

internal fun InAppMcpConfig.registerStudyTools(
    currentModel: () -> StudyModel,
    elapsed: () -> Long = SystemClock::elapsedRealtime,
) {
    tool("study_status", "Read aggregate timer, sync, activity and guest checkpoint status.", readOnly = true) {
        ToolResult.json(onMain { currentModel().state.value.summary(elapsed()) })
    }
}

internal fun InAppMcpConfig.registerGuestTools(checkpoints: GuestCheckpoints) {
    tool("study_fixture", "Prepare a fixed local history on an empty, idle guest. Snapshot first.",
        schema = { string("scenario", required = true, enumValues = listOf("shop", "midnight")) },
    ) { args ->
        checkpoints.seed(args.requireString("scenario"))
        ToolResult.json(mapOf("seeded" to true))
    }
}

internal fun StudyState.summary(elapsed: Long): Map<String, Any> {
    val clock = timer.timer.value
    val sync = timer.sync.value
    val entries = timer.entries.value
    val days = timeline(entries, timer.rests.value)
    val balance = if (profile == null) wallet.withGuestTime(entries) else wallet
    return mapOf(
        "signedIn" to (profile != null),
        "phase" to when (clock.phase) {
            TimerPhase.Ready -> "ready"
            is TimerPhase.Running -> "running"
            is TimerPhase.Paused -> "paused"
            TimerPhase.Finished -> "finished"
        },
        "mode" to clock.data.mode.name.lowercase(),
        "remainingMs" to clock.remainingAt(elapsed),
        "activity" to clock.presence(elapsed).activity,
        "sync" to when (sync.phase) {
            SyncPhase.Idle -> "idle"
            SyncPhase.Sending -> "sending"
            SyncPhase.Offline -> "offline"
        },
        "pending" to sync.data.size,
        "completed" to entries.size,
        "fixtureRows" to entries.count { it.session.id.startsWith("fixture-") },
        "recentDays" to days.toSortedMap().values.toList().takeLast(2).map {
            mapOf("focusMs" to it.focusMs, "restMs" to it.restMs, "count" to it.count)
        },
        "points" to balance.points,
        "companions" to balance.owned.size,
        "equipped" to Buddy.named(balance.equipped).id,
        "canCheckpoint" to (blockedReason() == null),
    )
}
