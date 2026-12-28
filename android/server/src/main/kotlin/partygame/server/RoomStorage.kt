package partygame.server

import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal object RoomStorage {
    fun read(file: File): RoomRecord? = runCatching {
        ObjectInputStream(AtomicFile(file).openRead()).use { it.readObject() as? RoomRecord }
    }.getOrNull()

    fun write(file: File, checkpoint: Serializable) {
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
