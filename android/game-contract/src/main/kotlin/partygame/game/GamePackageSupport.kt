package partygame.game

import java.io.File
import java.io.InputStream

/** Optional package capability. The room server only exposes media selected by the active game. */
object GamePackageLimits {
    const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
    const val MAX_ENTRY_BYTES = 256L * 1024 * 1024
    const val MAX_EXPANDED_BYTES = 1024L * 1024 * 1024
    const val DISK_RESERVE_BYTES = 64L * 1024 * 1024
}

interface GamePackageSupport {
    fun importPackage(input: InputStream)
    fun media(id: String): GameMedia?
}
data class GameMedia(val file: File, val mime: String)
