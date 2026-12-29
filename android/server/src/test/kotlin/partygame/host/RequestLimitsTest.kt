package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.server.RequestLimits
import partygame.server.checkJsonDepth

class RequestLimitsTest {
    @Test fun limitsEachPeerAndExpiresWindows() {
        var now = 0L
        val limits = RequestLimits(2, 1000, { now }, 2)
        assertTrue(limits.allow("first"))
        assertTrue(limits.allow("first"))
        assertFalse(limits.allow("first"))
        assertTrue(limits.allow("second"))
        assertFalse(limits.allow("third"))
        assertFalse(limits.allow("first"))
        now = 1000
        assertTrue(limits.allow("third"))
        assertTrue(limits.allow("first"))
    }

    @Test fun concurrentRequestsCannotExceedLimit() {
        val limits = RequestLimits(5, 1000, { 0L })
        val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
        try {
            val tasks = List(100) { java.util.concurrent.Callable { limits.allow("peer") } }
            assertEquals(5, pool.invokeAll(tasks).count { it.get() })
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun depthLimitIgnoresQuotedBracesAndEscapes() {
        checkJsonDepth("""{"value":"[{\"}","items":[1]}""", 2)
        assertThrows(IllegalArgumentException::class.java) {
            checkJsonDepth("[".repeat(17) + "]".repeat(17))
        }
        assertThrows(IllegalArgumentException::class.java) {
            checkJsonDepth("""{"value":""")
        }
    }
}
