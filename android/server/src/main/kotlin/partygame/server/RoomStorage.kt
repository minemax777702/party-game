package partygame.server

import android.util.AtomicFile
import partygame.game.QuizCheckpoint
import partygame.lobby.LobbyCheckpoint
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal data class RoomCheckpoint(val roomCode: String, val lobby: LobbyCheckpoint, val quiz: QuizCheckpoint,
    val musicEnabled: Boolean, val musicVolume: Int, val recordedGame: String) : Serializable

internal object RoomStorage {
    fun read(file: File): RoomCheckpoint? = runCatching {
        ObjectInputStream(AtomicFile(file).openRead()).use { it.readObject() as RoomCheckpoint }
    }.getOrNull()

    fun write(file: File, checkpoint: RoomCheckpoint) {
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
