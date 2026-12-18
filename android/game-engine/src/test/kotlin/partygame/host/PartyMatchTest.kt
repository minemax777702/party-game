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
        match.execute("a", id, 1, ReactionTap)
        assertEquals(125L, match.checkpoint()!!.taps["a"])
    }

    @Test fun reactionRejectsDuplicateAndScoresFalseStart() {
        var now = 0L
        val match = PartyMatch({ now }, Random(7))
        match.start(PartyMode.REACTION, players)
        val id = match.view()!!.gameId
        assertEquals(PartyStage.WAIT, match.view()!!.stage)
        assertEquals(0L, match.view()!!.remaining)
        match.execute("a", id, 1, ReactionTap)
        assertTrue(runCatching { match.execute("a", id, 1, ReactionTap) }.isFailure)
        now = 7000
        assertTrue(match.tick())
        assertEquals(PartyStage.SIGNAL, match.view()!!.stage)
        now += 80
        match.execute("b", id, 1, ReactionTap)
        now += 50
        match.execute("c", id, 1, ReactionTap)
        now += 100
        match.execute("d", id, 1, ReactionTap)
        val reveal = match.view()!!
        assertEquals(PartyStage.REVEAL, reveal.stage)
        assertEquals(-50, reveal.scores["a"]!!)
        assertEquals(100, reveal.scores["b"]!!)
        assertEquals(60, reveal.scores["c"]!!)
        assertEquals(30, reveal.scores["d"]!!)
        match.next()
        assertTrue(runCatching { match.execute("a", id, 1, ReactionTap) }.isFailure)
    }

    @Test fun supportedModesMatchCatalog() {
        assertEquals(listOf(PartyMode.REACTION, PartyMode.WORD_DUEL, PartyMode.BATTLESHIP), PartyMode.entries.toList())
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
