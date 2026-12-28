package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class PartyMatchTest {
    private val players = linkedMapOf("a" to "Анна", "b" to "Борис", "c" to "Саша", "d" to "Дима")

    @Test fun reactionUsesScheduledSignalInsteadOfSchedulerArrival() {
        var now = 0L
        val match = PartyMatch(ReactionLifecycle, { now }, Random(7))
        match.start(players)
        val signal = match.view()!!.publicState.data["signalAt"] as Long
        now = signal + 125
        assertTrue(match.tick())
        assertEquals(signal, match.view()!!.publicState.data["signalAt"] as Long)
        assertEquals(4875L, match.view()!!.remaining)
        val id = match.view()!!.gameId
        match.execute("a", id, 1, ReactionTap)
        assertEquals(125L, match.checkpoint()!!.state.taps["a"])
    }

    @Test fun reactionRejectsDuplicateAndScoresFalseStart() {
        var now = 0L
        val match = PartyMatch(ReactionLifecycle, { now }, Random(7))
        match.start(players)
        val id = match.view()!!.gameId
        assertEquals("WAIT", match.view()!!.publicState.stage)
        assertEquals(0L, match.view()!!.remaining)
        match.execute("a", id, 1, ReactionTap)
        assertTrue(runCatching { match.execute("a", id, 1, ReactionTap) }.isFailure)
        now = 7000
        assertTrue(match.tick())
        assertEquals("SIGNAL", match.view()!!.publicState.stage)
        now += 80
        match.execute("b", id, 1, ReactionTap)
        now += 50
        match.execute("c", id, 1, ReactionTap)
        now += 100
        match.execute("d", id, 1, ReactionTap)
        val reveal = match.view()!!
        assertEquals("REVEAL", reveal.publicState.stage)
        assertEquals(-50, reveal.scores["a"]!!)
        assertEquals(100, reveal.scores["b"]!!)
        assertEquals(60, reveal.scores["c"]!!)
        assertEquals(30, reveal.scores["d"]!!)
        match.next()
        assertTrue(runCatching { match.execute("a", id, 1, ReactionTap) }.isFailure)
    }

    @Test fun allModesCompleteAndReset() {
        run {
            var now = 0L
            val match = PartyMatch(ReactionLifecycle, { now }, Random(15))
            match.start(players)
            repeat(requireNotNull(match.descriptor.rounds)) {
                repeat(3) { now += 150_000; match.tick() }
                assertEquals("REVEAL", match.view()!!.publicState.stage)
                match.next()
            }
            assertEquals("RESULTS", match.view()!!.publicState.stage)
            match.reset()
            assertNull(match.view())
        }
    }
}
