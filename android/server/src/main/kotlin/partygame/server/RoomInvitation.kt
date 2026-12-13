package partygame.server

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

internal object RoomInvitation {
    fun url(address: String, roomCode: String): String {
        require(roomCode.matches(Regex("[0-9]{4}")))
        return "http://$address:8080/play?code=$roomCode"
    }

    fun matrix(address: String, roomCode: String): BitMatrix =
        QRCodeWriter().encode(
            url(address, roomCode), BarcodeFormat.QR_CODE, 560, 560,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4)
        )
}
