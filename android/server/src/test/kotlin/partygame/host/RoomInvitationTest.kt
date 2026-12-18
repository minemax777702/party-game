package partygame.host

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Test
import partygame.server.RoomInvitation

class RoomInvitationTest {
    @Test
    fun qrEncodesRoomCodeAndLocalAddress() {
        val matrix = RoomInvitation.matrix("192.168.1.105", "4827")
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels)))
        assertEquals("http://192.168.1.105:8080/play?code=4827", QRCodeReader().decode(bitmap).text)
    }
}
