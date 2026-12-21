package io.github.kezlab.studytimer

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Entry(val session: Session, val synced: Boolean = false)

@Serializable
data class Notebook(
    val plan: Plan = Plan(),
    val phase: TimerPhase = TimerPhase.Ready,
    val entries: List<Entry> = emptyList(),
)

interface Store {
    fun load(): Notebook
    fun save(notebook: Notebook)
}

// This sample writes a compact snapshot on transitions, never on timer ticks.
class StudyStore(private val prefs: SharedPreferences) : Store {
    override fun load(): Notebook =
        prefs.getString("notebook", null)?.let { Json.decodeFromString<Notebook>(it) } ?: Notebook()

    override fun save(notebook: Notebook) {
        prefs.edit { putString("notebook", Json.encodeToString(notebook)) }
    }
}
