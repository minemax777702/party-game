package partygame.server

import android.util.AtomicFile
import partygame.game.QuizCheckpoint
import partygame.game.PartyCheckpoint
import partygame.game.PartyMode
import partygame.lobby.LobbyPhase
import partygame.lobby.LobbyCheckpoint
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal data class RoomCheckpoint(val roomCode: String, val lobby: LobbyCheckpoint, val quiz: QuizCheckpoint,
    val musicEnabled: Boolean, val musicVolume: Int, val recordedGame: String) : Serializable

internal data class StoredRoom(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?) : Serializable

internal data class StoredRoomV2(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?, val wordSeconds: Int) : Serializable

internal data class StoredRoomV3(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?,
    val wordSeconds: Int, val bots: Set<String>, val autoHost: Boolean) : Serializable

internal data class StoredRoomV4(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?, val wordSeconds: Int, val bots: Set<String>, val autoHost: Boolean, val fleetSeconds: Int, val fleetDifficulty: Int) : Serializable

internal data class StoredRoomV5(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?, val wordSeconds: Int, val fleetSeconds: Int) : Serializable

internal object RoomStorage {
    // Older serialized classes are retained only for migration. A room with
    // virtual participants must never resume or record its previous match.
    internal fun migrate(value: Any): StoredRoomV5 {
        var retiredBots = emptySet<String>()
        var automated = false
        val restored = when (value) {
            is StoredRoomV5 -> value
            is StoredRoomV4 -> {
                retiredBots = value.bots; automated = value.autoHost
                StoredRoomV5(value.base,value.mode,value.party,value.wordSeconds,value.fleetSeconds)
            }
            is StoredRoomV3 -> {
                retiredBots = value.bots; automated = value.autoHost
                StoredRoomV5(value.base,value.mode,value.party,value.wordSeconds,30)
            }
            is StoredRoomV2 -> StoredRoomV5(value.base,value.mode,value.party,value.wordSeconds,30)
            is StoredRoom -> StoredRoomV5(value.base,value.mode,value.party,45,30)
            is RoomCheckpoint -> StoredRoomV5(value,"QUIZ",null,45,30)
            else -> error("Unknown checkpoint")
        }
        val supported = restored.mode == "QUIZ" || PartyMode.supported.any { it.name == restored.mode }
        if (supported && retiredBots.isEmpty() && !automated) return restored
        val lobby = restored.base.lobby.copy(phase = LobbyPhase.WAITING,
            members = restored.base.lobby.members.filterNot { it.player.id in retiredBots && !it.player.isHost })
        val quiz = restored.base.quiz.copy(phase = partygame.game.QuizPhase.LOBBY, index = -1,
            remaining = 0, selected = emptyList(), stats = emptyMap(), answers = emptyMap())
        return restored.copy(base = restored.base.copy(lobby = lobby, quiz = quiz), mode = if (supported) restored.mode else "QUIZ", party = null)
    }

    fun read(file: File): StoredRoomV5? = runCatching {
        ObjectInputStream(AtomicFile(file).openRead()).use { migrate(it.readObject()) }
    }.getOrNull()

    fun write(file: File, checkpoint: StoredRoomV5) {
        val buffer = ByteArrayOutputStream()
        ObjectOutputStream(buffer).use { it.writeObject(checkpoint) }
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(buffer.toByteArray())
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
    }

    fun delete(file: File) = AtomicFile(file).delete()
}
