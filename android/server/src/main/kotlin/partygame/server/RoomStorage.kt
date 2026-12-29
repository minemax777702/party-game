package partygame.server

import android.util.AtomicFile
import java.io.BufferedOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal object RoomStorage {
    private fun backup(file: File) = File(file.parentFile, file.name + ".previous")

    private fun readRecord(file: File): RoomRecord? = runCatching {
        ObjectInputStream(AtomicFile(file).openRead()).use { it.readObject() as? RoomRecord }
    }.getOrNull()

    @Synchronized
    fun read(file: File): RoomRecord? = readRecord(file) ?: readRecord(backup(file))

    @Synchronized
    fun write(file: File, checkpoint: Serializable) {
        val previous = readRecord(file)
        if (previous != null) writeAtomic(backup(file), previous)
        writeAtomic(file, checkpoint)
    }

    private fun writeAtomic(file: File, checkpoint: Serializable) {
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            val nonClosingOutput = object : FilterOutputStream(output) {
                override fun write(bytes: ByteArray, offset: Int, length: Int) {
                    out.write(bytes, offset, length)
                }

                override fun close() {
                    flush()
                }
            }
            ObjectOutputStream(BufferedOutputStream(nonClosingOutput)).use {
                it.writeObject(checkpoint)
            }
            atomic.finishWrite(output)
        } catch (error: Throwable) {
            atomic.failWrite(output)
            throw error
        }
    }

    @Synchronized
    fun delete(file: File) {
        AtomicFile(file).delete()
        AtomicFile(backup(file)).delete()
    }
}
