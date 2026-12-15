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

internal object RoomStorage {
    fun read(file: File): StoredRoomV4? = runCatching {
        val restored = when (val value = ObjectInputStream(AtomicFile(file).openRead()).use { it.readObject() }) {
            is StoredRoomV4 -> value
            is StoredRoomV3 -> StoredRoomV4(value.base,value.mode,value.party,value.wordSeconds,value.bots,value.autoHost,30,1)
            is StoredRoomV2 -> StoredRoomV4(value.base, value.mode, value.party, value.wordSeconds, emptySet(), false,30,1)
            is StoredRoom -> StoredRoomV4(value.base, value.mode, value.party, 45, emptySet(), false,30,1)
            is RoomCheckpoint -> StoredRoomV4(value, "QUIZ", null, 45, emptySet(), false,30,1)
            else -> error("Unknown checkpoint")
        }
        if (restored.mode == "QUIZ" || PartyMode.supported.any { it.name == restored.mode }) restored
        else restored.copy(base = restored.base.copy(lobby = restored.base.lobby.copy(phase = LobbyPhase.WAITING)), mode = "QUIZ", party = null)
    }.getOrNull()

    fun write(file: File, checkpoint: StoredRoomV4) {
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
