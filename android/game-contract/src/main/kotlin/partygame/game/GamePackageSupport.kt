package partygame.game

import java.io.File
import java.io.InputStream

/** Optional package capability. The room server only exposes media selected by the active game. */
interface GamePackageSupport {
    fun importPackage(input: InputStream)
    fun media(id: String): GameMedia?
}
data class GameMedia(val file: File, val mime: String)
