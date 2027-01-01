package partygame.lobby

import java.security.SecureRandom
import java.util.UUID

enum class LobbyPhase { WAITING, PLAYING }

data class Player(val id: String, val name: String, val isHost: Boolean, val connected: Boolean, val avatar: Int = 0) : java.io.Serializable
data class LobbySnapshot(val phase: LobbyPhase, val players: List<Player>, val revision: Long)
data class PlayerSession(val playerId: String, val token: String) : java.io.Serializable

data class LobbyMemberCheckpoint(val player: Player, val session: PlayerSession) : java.io.Serializable
data class LobbyCheckpoint(val phase: LobbyPhase, val locked: Boolean, val members: List<LobbyMemberCheckpoint>) : java.io.Serializable

class Lobby(hostName: String, private val capacity: Int = 8, saved: LobbyCheckpoint? = null) {
    private data class Member(var player: Player, val token: String)

    private val random = SecureRandom()
    private val members = linkedMapOf<String, Member>()
    private var phase = LobbyPhase.WAITING
    private var revision = 0L
    private val avatarCount = maxOf(8, capacity)
    var locked = false
        private set

    val hostSession: PlayerSession

    init {
        require(capacity in 2..32)
        if (saved == null) {
            hostSession = addMember(validateName(hostName), true)
        } else {
            require(saved.members.size in 1..capacity && saved.members.count { it.player.isHost } == 1)
            val retained = mutableSetOf<Int>()
            val uniqueAvatars = saved.members.associate { entry ->
                val avatar = entry.player.avatar
                entry.player.id to (if (avatar in 0 until avatarCount && retained.add(avatar)) avatar else null)
            }
            saved.members.forEach { entry ->
                require(entry.player.id == entry.session.playerId)
                val avatar = uniqueAvatars[entry.player.id] ?: (0 until avatarCount).first { it !in retained }.also { retained.add(it) }
                members[entry.player.id] = Member(entry.player.copy(connected = entry.player.isHost, avatar = avatar), entry.session.token)
            }
            hostSession = saved.members.single { it.player.isHost }.session
            phase = saved.phase
            locked = saved.locked
        }
    }

    @Synchronized
    fun join(name: String, avatar: Int = 0): PlayerSession {
        check(phase == LobbyPhase.WAITING && !locked) { "Подключение закрыто" }
        check(members.size < capacity) { "Lobby is full" }
        val normalized = validateName(name)
        require(members.values.none { it.player.name.equals(normalized, ignoreCase = true) }) {
            "Name already taken"
        }
        return addMember(normalized, false, avatar)
    }

    @Synchronized
    fun reconnect(session: PlayerSession): LobbySnapshot {
        val member = authenticate(session)
        if (!member.player.connected) {
            member.player = member.player.copy(connected = true)
            revision++
        }
        return snapshot()
    }

    @Synchronized
    fun disconnect(session: PlayerSession): LobbySnapshot {
        val member = authenticate(session)
        if (member.player.connected) {
            member.player = member.player.copy(connected = false)
            revision++
        }
        return snapshot()
    }

    @Synchronized
    fun leave(session: PlayerSession): LobbySnapshot {
        val member = authenticate(session)
        check(!member.player.isHost) { "Host cannot leave its own lobby" }
        check(phase == LobbyPhase.WAITING) { "Cannot leave during a game" }
        members.remove(session.playerId)
        revision++
        return snapshot()
    }

    @Synchronized
    fun start(session: PlayerSession): LobbySnapshot {
        check(authenticate(session).player.isHost) { "Host permission required" }
        check(phase == LobbyPhase.WAITING) { "Game already started" }
        check(members.values.count { it.player.connected } >= 2) { "At least two connected players required" }
        phase = LobbyPhase.PLAYING
        revision++
        return snapshot()
    }

    @Synchronized
    fun finish(session: PlayerSession): LobbySnapshot {
        check(authenticate(session).player.isHost) { "Host permission required" }
        check(phase == LobbyPhase.PLAYING) { "Game not started" }
        phase = LobbyPhase.WAITING
        revision++
        return snapshot()
    }

    @Synchronized
    fun checkpoint(): LobbyCheckpoint = LobbyCheckpoint(phase, locked, members.values.map { LobbyMemberCheckpoint(it.player, PlayerSession(it.player.id, it.token)) })

    @Synchronized
    fun setLocked(session: PlayerSession, value: Boolean) {
        check(authenticate(session).player.isHost)
        locked = value
        revision++
    }

    @Synchronized
    fun kick(session: PlayerSession, id: String) {
        check(authenticate(session).player.isHost && phase == LobbyPhase.WAITING)
        check(id != hostSession.playerId)
        members.remove(id)
        revision++
    }

    @Synchronized
    fun snapshot(): LobbySnapshot = LobbySnapshot(phase, members.values.map { it.player }, revision)

    private fun authenticate(session: PlayerSession): Member {
        val member = members[session.playerId]
        require(member != null && member.token == session.token) { "Invalid session" }
        return member
    }

    private fun addMember(name: String, isHost: Boolean, avatar: Int = 0): PlayerSession {
        val id = UUID.randomUUID().toString()
        val token = ByteArray(32).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val occupied = members.values.mapTo(mutableSetOf()) { it.player.avatar }
        val assigned = if (avatar in 0 until avatarCount && avatar !in occupied) avatar
            else (0 until avatarCount).first { it !in occupied }
        members[id] = Member(Player(id, name, isHost, true, assigned), token)
        revision++
        return PlayerSession(id, token)
    }

    private fun validateName(name: String): String {
        val normalized = name.trim()
        require(normalized.length in 1..24 && normalized.none { it.isISOControl() }) { "Invalid name" }
        return normalized
    }
}
