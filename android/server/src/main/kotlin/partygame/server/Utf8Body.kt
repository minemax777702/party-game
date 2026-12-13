package partygame.server

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

internal fun readUtf8Body(input: InputStream, length: Int): String {
    require(length in 1..8192)
    val bytes = ByteArray(length)
    DataInputStream(input).readFully(bytes)
    return Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
}
