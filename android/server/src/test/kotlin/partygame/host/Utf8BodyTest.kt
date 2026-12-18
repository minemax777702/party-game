package partygame.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import partygame.server.readUtf8Body

class Utf8BodyTest {
    @Test fun preservesCyrillicAndEmoji() {
        val text = """{"name":"Алексей Ёжик 😀"}"""
        val bytes = text.toByteArray(Charsets.UTF_8)
        assertEquals(text, readUtf8Body(bytes.inputStream(), bytes.size))
    }

    @Test fun rejectsMalformedUtf8() {
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            readUtf8Body(byteArrayOf(0xc3.toByte(), 0x28).inputStream(), 2)
        }
    }
}
