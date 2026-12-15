package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class PartyMatchTest {
    private val players = linkedMapOf("a" to "Анна", "b" to "Борис", "c" to "Саша", "d" to "Дима")

    @Test fun reactionUsesScheduledSignalInsteadOfSchedulerArrival() {
        var now = 0L
        val match = PartyMatch({ now }, Random(7))
        match.start(PartyMode.REACTION, players)
        val signal = match.view()!!.signalAt!!
        now = signal + 125
        assertTrue(match.tick())
        assertEquals(signal, match.view()!!.signalAt)
        assertEquals(4875L, match.view()!!.remaining)
        val id = match.view()!!.gameId
        match.tap("a", id, 1)
        assertEquals(125L, match.checkpoint()!!.taps["a"])
    }

    @Test fun reactionRejectsDuplicateAndScoresFalseStart() {
        var now = 0L
        val match = PartyMatch({ now }, Random(7))
        match.start(PartyMode.REACTION, players)
        val id = match.view()!!.gameId
        assertEquals(PartyStage.WAIT, match.view()!!.stage)
        assertEquals(0L, match.view()!!.remaining)
        match.tap("a", id, 1)
        assertTrue(runCatching { match.tap("a", id, 1) }.isFailure)
        now = 7000
        assertTrue(match.tick())
        assertEquals(PartyStage.SIGNAL, match.view()!!.stage)
        now += 80
        match.tap("b", id, 1)
        now += 50
        match.tap("c", id, 1)
        now += 100
        match.tap("d", id, 1)
        val reveal = match.view()!!
        assertEquals(PartyStage.REVEAL, reveal.stage)
        assertEquals(-50, reveal.scores["a"]!!)
        assertEquals(100, reveal.scores["b"]!!)
        assertEquals(60, reveal.scores["c"]!!)
        assertEquals(30, reveal.scores["d"]!!)
        match.next()
        assertTrue(runCatching { match.tap("a", id, 1) }.isFailure)
    }

    @Test fun retiredModesCannotStart() {
        for (mode in PartyMode.entries.filterNot { it in PartyMode.supported }) {
            assertTrue(runCatching { PartyMatch({ 0L }).start(mode, players) }.isFailure)
        }
    }

    @Test fun allModesCompleteAndReset() {
        for (mode in listOf(PartyMode.REACTION)) {
            var now = 0L
            val match = PartyMatch({ now }, Random(15))
            match.start(mode, players)
            repeat(mode.rounds) {
                repeat(3) { now += 150_000; match.tick() }
                assertEquals(PartyStage.REVEAL, match.view()!!.stage)
                match.next()
            }
            assertEquals(PartyStage.RESULTS, match.view()!!.stage)
            match.reset()
            assertNull(match.view())
        }
    }
}
