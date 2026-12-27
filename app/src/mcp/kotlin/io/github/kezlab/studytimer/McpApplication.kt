package io.github.kezlab.studytimer

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import io.github.kezlab.inappmcp.InAppMcp
import io.github.kezlab.inappmcp.ToolResult
import io.github.kezlab.inappmcp.registerSnapshotParticipant
import java.io.IOException

internal class McpApplication : Application(), HttpInterceptor, Application.ActivityLifecycleCallbacks {
    @Volatile private var active: MainActivity? = null
    private lateinit var network: StudyNetwork

    override fun onCreate() {
        super.onCreate()
        check(BuildConfig.DEBUG && BuildConfig.STUDY_API_ORIGIN.isEmpty())
        registerActivityLifecycleCallbacks(this)
        val checkpoints = GuestCheckpoints(DeviceStore(getSharedPreferences("study", MODE_PRIVATE), LOOPBACK)) {
            foreground()
        }
        val server = InAppMcp.create {
            serverName = "study-timer"
            serverVersion = BuildConfig.VERSION_NAME
            requireInstanceId = true
            rejectOriginHeader = true
            logStartupBanner = false
            maxSnapshots = 3
            maxSnapshotBytes = 1_048_576
            executionGuard = { if (active == null) "Resume Study Timer first" else null }
            tool("study_status", "Read aggregate timer, sync, activity and guest checkpoint status.", readOnly = true) {
                ToolResult.json(onMain { foreground().state.value.summary(SystemClock.elapsedRealtime()) })
            }
            tool("study_fixture", "Prepare a fixed local history on an empty, idle guest. Snapshot first.",
                schema = { string("scenario", required = true, enumValues = listOf("shop", "midnight")) },
            ) { args ->
                checkpoints.seed(args.requireString("scenario"))
                ToolResult.json(mapOf("seeded" to true))
            }
        }
        server.registerSnapshotParticipant(checkpoints)
        network = StudyNetwork(server)
        try {
            server.start()
        } catch (_: IOException) {
            Log.w("StudyTimer", "MCP port unavailable. The timer can still run.")
        }
    }

    override suspend fun intercept(method: String, path: String, proceed: () -> HttpReply) =
        network.intercept(method, path, proceed)

    private fun foreground() = checkNotNull(active) { "Resume Study Timer first" }.app

    override fun onActivityResumed(activity: Activity) { active = activity as? MainActivity }
    override fun onActivityPaused(activity: Activity) { if (active === activity) active = null }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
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
