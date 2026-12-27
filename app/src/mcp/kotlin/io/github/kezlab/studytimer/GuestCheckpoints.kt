package io.github.kezlab.studytimer

import io.github.kezlab.inappmcp.McpSnapshotParticipant
import io.github.kezlab.inappmcp.McpSnapshotPayload
import io.github.kezlab.inappmcp.SnapshotBudgetExceededException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

// These are completed local examples. Mark them settled so Afsm never uploads a fixture.
internal fun sampleNotebook(scenario: String, nowMs: Long, zone: ZoneId): Notebook {
    fun id() = "fixture-" + UUID.randomUUID()
    fun settled(row: Session) = Entry(row, synced = true)
    return when (scenario) {
        "shop" -> Notebook(entries = listOf(settled(Session(id(), nowMs, 300))))
        "midnight" -> {
            // Yesterday's midnight works even if the device is just past midnight today.
            val midnight = Instant.ofEpochMilli(nowMs).atZone(zone)
                .toLocalDate().minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val spans = listOf(
                Span(midnight - 120_000, midnight + 60_000),
                Span(midnight + 120_000, midnight + 240_000),
            )
            Notebook(
                entries = listOf(settled(Session(id(), spans.last().endMs, 300, spans))),
                rests = listOf(Session(id(), midnight + 300_000, 60)),
            )
        }
        else -> error("Choose shop or midnight")
    }
}

internal fun StudyState.blockedReason(): String? = when {
    profile != null -> "Sign out first"
    busy -> "Account operation in progress"
    timer.timer.value.phase.let { it is TimerPhase.Running || it is TimerPhase.Paused } -> "Timer active"
    timer.sync.value.phase != SyncPhase.Idle || timer.entries.value.any { !it.synced } -> "Upload pending"
    else -> null
}

// Only the guest notebook and wallet cross this boundary. No preferences file, auth or other owner.
internal class GuestCheckpoints(
    private val storage: AccountStore,
    private val foreground: () -> StudyModel,
) : McpSnapshotParticipant {
    override val namespace = "state"
    override val targetName = "guest"
    private data class Save(val book: Notebook, val wallet: Wallet)

    private fun guest() = foreground().also { app ->
        app.state.value.blockedReason()?.let { error(it) }
    }

    override fun restoreGuardError() = onMain { foreground().state.value.blockedReason() }

    override fun capture(maxBytes: Long) = onMain {
        guest()
        val save = Save(storage.notebook(null).load(), storage.wallet(null))
        val size = Json.encodeToString(save.book).toByteArray().size.toLong() +
            Json.encodeToString(save.wallet).toByteArray().size
        if (size > maxBytes) throw SnapshotBudgetExceededException("Guest history exceeds checkpoint limit")
        McpSnapshotPayload(save, itemCount = 2, approximateBytes = size)
    }

    override fun restore(payload: Any?) = onMain {
        val app = guest() // Recheck on the main thread immediately before the writes.
        replace(app, payload as Save)
    }

    fun seed(scenario: String) = onMain {
        val app = guest()
        val state = app.state.value
        check(state.timer.entries.value.isEmpty() && state.timer.rests.value.isEmpty() &&
            state.wallet == Wallet()) { "Restore an empty guest checkpoint first" }
        replace(app, Save(sampleNotebook(scenario, System.currentTimeMillis(), ZoneId.systemDefault()), Wallet()))
    }

    private fun replace(app: StudyModel, save: Save) {
        storage.notebook(null).save(save.book)
        storage.saveWallet(null, save.wallet)
        app.reopenNotebook()
    }
}

// MCP tool handlers run on the server pool. All model reads and mutations are serialized with UI input.
internal fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main.immediate) { block() }
