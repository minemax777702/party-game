package partygame.server

import android.util.AtomicFile
import java.io.BufferedOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal object RoomStorage {
    private const val FORMAT_VERSION = 1
    private data class Envelope(val version: Int, val record: RoomRecord) : Serializable {
        private companion object { const val serialVersionUID = 1L }
    }
    private fun backup(file: File) = File(file.parentFile, file.name + ".previous")

    private fun readRecord(file: File): RoomRecord? = runCatching {
        ObjectInputStream(AtomicFile(file).openRead()).use {
            when (val value = it.readObject()) {
                is RoomRecord -> value
                is Envelope -> value.record.takeIf { value.version == FORMAT_VERSION }
                else -> null
            }
        }
    }.getOrNull()

    @Synchronized
    fun read(file: File): RoomRecord? = readRecord(file) ?: readRecord(backup(file))

    @Synchronized
    fun write(file: File, checkpoint: Serializable) {
        require(checkpoint is RoomRecord) { "Неизвестный формат комнаты" }
        val previous = readRecord(file)
        if (previous != null) writeAtomic(backup(file), Envelope(FORMAT_VERSION, previous))
        writeAtomic(file, Envelope(FORMAT_VERSION, checkpoint))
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
