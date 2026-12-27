package io.github.kezlab.studytimer

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import io.github.kezlab.inappmcp.InAppMcp
import io.github.kezlab.inappmcp.registerSnapshotParticipant
import java.io.IOException

internal class McpApplication : Application(), HttpInterceptor, Application.ActivityLifecycleCallbacks {
    @Volatile private var active: MainActivity? = null
    private lateinit var network: StudyNetwork

    override fun onCreate() {
        super.onCreate()
        check(BuildConfig.DEBUG && BuildConfig.STUDY_API_ORIGIN.isEmpty())
        registerActivityLifecycleCallbacks(this)
        val checkpoints = GuestCheckpoints(
            DeviceStore(getSharedPreferences("study", MODE_PRIVATE), LOOPBACK), ::foreground,
        )
        val server = InAppMcp.create {
            serverName = "study-timer"
            serverVersion = BuildConfig.VERSION_NAME
            requireInstanceId = true
            rejectOriginHeader = true
            logStartupBanner = false
            maxSnapshots = 3
            maxSnapshotBytes = 1_048_576
            executionGuard = { if (active == null) "Resume Study Timer first" else null }
            registerStudyTools(::foreground)
            registerGuestTools(checkpoints)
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

    private fun foreground() = checkNotNull(active) { "Resume Study Timer first" }
        .viewModelStore.requireStudyModel()

    override fun onActivityResumed(activity: Activity) { active = activity as? MainActivity }
    override fun onActivityPaused(activity: Activity) { if (active === activity) active = null }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
