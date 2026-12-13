package partygame.server

import android.util.AtomicFile
import partygame.game.QuizCheckpoint
import partygame.game.PartyCheckpoint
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

internal object RoomStorage {
    fun read(file: File): StoredRoomV3? = runCatching {
        when (val value = ObjectInputStream(AtomicFile(file).openRead()).use { it.readObject() }) {
            is StoredRoomV3 -> value
            is StoredRoomV2 -> StoredRoomV3(value.base, value.mode, value.party, value.wordSeconds, emptySet(), false)
            is StoredRoom -> StoredRoomV3(value.base, value.mode, value.party, 45, emptySet(), false)
            is RoomCheckpoint -> StoredRoomV3(value, "QUIZ", null, 45, emptySet(), false)
            else -> error("Unknown checkpoint")
        }
    }.getOrNull()

    fun write(file: File, checkpoint: StoredRoomV3) {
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
