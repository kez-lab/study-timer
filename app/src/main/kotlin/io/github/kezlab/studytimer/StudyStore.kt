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
    val rests: List<Session> = emptyList(),
)

interface Store {
    fun load(): Notebook
    fun save(notebook: Notebook)
}

fun notebookKey(owner: String?) = owner?.let { "notebook.$it" } ?: "notebook"

// This sample writes a compact snapshot on transitions, never on timer ticks.
class StudyStore(private val prefs: SharedPreferences, owner: String? = null) : Store {
    private val key = notebookKey(owner)
    override fun load(): Notebook =
        prefs.getString(key, null)?.let { Json.decodeFromString<Notebook>(it) } ?: Notebook()

    override fun save(notebook: Notebook) {
        prefs.edit { putString(key, Json.encodeToString(notebook)) }
    }
}
