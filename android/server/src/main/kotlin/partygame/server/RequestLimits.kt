package partygame.server

/** Fixed time windows; active clients cannot evict other active rate limits. */
internal class RequestLimits(
    private val maximum: Int,
    private val windowMillis: Long,
    private val clock: () -> Long,
    private val capacity: Int = 512
) {
    private data class Window(val start: Long, var count: Int)
    private val windows = HashMap<String, Window>()

    @Synchronized
    fun allow(key: String): Boolean {
        val now = clock()
        windows.entries.removeAll { now - it.value.start >= windowMillis }
        val existing = windows[key]
        if (existing != null) {
            if (existing.count >= maximum) return false
            existing.count++
            return true
        }
        if (windows.size >= capacity) return false
        windows[key] = Window(now, 1)
        return true
    }
}

internal fun checkJsonDepth(body: String, maximum: Int = 16) {
    var depth = 0
    var quoted = false
    var escaped = false
    for (character in body) {
        if (quoted) {
            when {
                escaped -> escaped = false
                character == '\\' -> escaped = true
                character == '"' -> quoted = false
            }
        } else {
            when (character) {
                '"' -> quoted = true
                '{', '[' -> require(++depth <= maximum) { "Слишком сложный запрос" }
                '}', ']' -> require(--depth >= 0) { "Недопустимый JSON" }
            }
        }
    }
    require(!quoted && depth == 0) { "Недопустимый JSON" }
}
