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

    @Test fun bluffHidesTruthAndAuthorsUntilReveal() {
        val match = PartyMatch({ 0L }, Random(11))
        match.start(PartyMode.BLUFF, players)
        val id = match.view()!!.gameId
        players.keys.forEachIndexed { index, player -> match.write(player, id, 1, "Вариант номер $index") }
        val voting = match.view()!!
        assertEquals(PartyStage.VOTE, voting.stage)
        assertTrue(voting.choices.all { it.owner == null && !it.truth })
        val original = match.checkpoint()!!.choices
        val correct = original.single { it.truth }
        val own = match.privateView("a")!!.ownChoice!!
        assertTrue(runCatching { match.vote("a", id, 1, own) }.isFailure)
        match.vote("a", id, 1, correct.id)
        val lie = original.single { it.owner == "a" }
        match.vote("b", id, 1, lie.id)
        match.vote("c", id, 1, correct.id)
        match.vote("d", id, 1, correct.id)
        val reveal = match.view()!!
        assertEquals(PartyStage.REVEAL, reveal.stage)
        assertEquals(150, reveal.scores["a"]!!)
        assertEquals(3, reveal.voteCounts[correct.id]!!)
        assertTrue(reveal.choices.any { it.truth })
    }

    @Test fun funnyCountsVotesAndCanRestore() {
        var now = 0L
        val match = PartyMatch({ now }, Random(4))
        match.start(PartyMode.FUNNY, players)
        val id = match.view()!!.gameId
        players.keys.forEachIndexed { index, player -> match.write(player, id, 1, "Шутка $index") }
        val own = match.privateView("a")!!.ownChoice!!
        val other = match.privateView("b")!!.ownChoice!!
        match.vote("a", id, 1, other)
        match.vote("b", id, 1, own)
        val saved = match.checkpoint()!!
        now += 100_000
        val restored = PartyMatch({ now })
        restored.restore(saved)
        assertTrue(restored.view()!!.paused)
        assertEquals(other, restored.privateView("a")!!.selected)
        restored.resume()
        restored.vote("c", id, 1, own)
        restored.vote("d", id, 1, own)
        assertEquals(300, restored.view()!!.scores["a"]!!)
        assertEquals(100, restored.view()!!.scores["b"]!!)
    }

    @Test fun spySecretAndVoting() {
        val match = PartyMatch({ 0L }, Random(8))
        match.start(PartyMode.SPY, players)
        val id = match.view()!!.gameId
        val spy = players.keys.single { match.privateView(it)!!.role == "spy" }
        assertNull(match.privateView(spy)!!.location)
        assertNotNull(match.privateView(players.keys.first { it != spy })!!.location)
        assertNull(match.privateView("unknown"))
        assertTrue(match.view()!!.summary.isEmpty())
        match.skip()
        players.keys.forEach { player ->
            match.vote(player, id, 1, if (player == spy) players.keys.first { it != spy } else spy)
        }
        assertEquals(PartyStage.REVEAL, match.view()!!.stage)
        assertTrue(match.view()!!.summary.startsWith("Шпион раскрыт"))
        assertEquals(0, match.view()!!.scores[spy]!!)
        assertTrue(match.privateView(spy)!!.role == null)
    }

    @Test fun allModesCompleteAndReset() {
        for (mode in listOf(PartyMode.REACTION, PartyMode.BLUFF, PartyMode.FUNNY, PartyMode.SPY)) {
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
