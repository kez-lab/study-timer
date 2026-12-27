package io.github.kezlab.studytimer

import kotlinx.serialization.Serializable

@Serializable
data class Profile(val id: String, val nickname: String, val code: String)

@Serializable
class Access(val token: String, val profile: Profile)

@Serializable
data class Member(
    val id: String, val nickname: String, val character: String,
    val state: String, val todayMs: Long, val weekMs: Long,
)

@Serializable
data class Peer(val id: String, val nickname: String)

@Serializable
data class Dashboard(
    val profile: Profile, val members: List<Member>, val incoming: List<Peer>,
    val outgoing: List<Peer>, val wallet: Wallet,
)

data class Position(val rank: Int, val member: Member, val timeMs: Long)

fun standings(members: List<Member>, weekly: Boolean): List<Position> {
    fun duration(member: Member) = if (weekly) member.weekMs else member.todayMs
    val sorted = members.sortedWith(compareByDescending<Member> { duration(it) }
        .thenBy { it.nickname }.thenBy { it.id })
    var rank = 0
    return sorted.mapIndexed { index, member ->
        if (index == 0 || duration(member) != duration(sorted[index - 1])) rank = index + 1
        Position(rank, member, duration(member))
    }
}

data class Presence(val activity: String, val remainingMs: Long)

fun TimerState.presence(elapsed: Long): Presence {
    val remaining = (phase as? TimerPhase.Running)?.run?.remaining(elapsed) ?: 0
    return when {
        remaining == 0L -> Presence("idle", 0)
        data.mode == Mode.Focus -> Presence("studying", remaining)
        else -> Presence("resting", remaining)
    }
}

enum class Buddy(val id: String, val title: String, val species: String, val price: Int) {
    Bunny("bunny", "모아", "책갈피 토끼", 0),
    Otter("otter", "두리", "강가의 수달", 5),
    Owl("owl", "루미", "밤샘 부엉이", 25),
    Fox("fox", "소담", "숲속 여우", 60);

    companion object {
        fun named(id: String) = entries.firstOrNull { it.id == id } ?: Bunny
    }
}

@Serializable
data class Wallet(
    val points: Long = 0, val earnedSeconds: Long = 0,
    val owned: List<String> = listOf("bunny"), val equipped: String = "bunny",
) {
    fun withGuestTime(entries: List<Entry>): Wallet {
        val seconds = entries.flatMap { it.session.intervals() }.coveredMs() / 1_000
        val spent = Buddy.entries.filter { it.id in owned }.sumOf { it.price }
        return copy(earnedSeconds = seconds, points = (seconds / 60 - spent).coerceAtLeast(0))
    }

    fun localChange(buddy: Buddy, buy: Boolean): Wallet = when {
        !buy && buddy.id in owned -> copy(equipped = buddy.id)
        buy && buddy.id !in owned && points >= buddy.price ->
            copy(points = points - buddy.price, owned = owned + buddy.id)
        else -> this
    }
}
