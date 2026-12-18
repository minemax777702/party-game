package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class DuelMatchTest {
    private val players = linkedMapOf("a" to "Анна", "b" to "Борис")

    @Test fun retiredAuctionCannotStart() {
        assertFalse(PartyMode.AUCTION in PartyMode.supported)
        assertTrue(runCatching { PartyMatch({ 0L }).start(PartyMode.AUCTION, players) }.isFailure)
    }

    @Test fun wordsRejectUnknownAndDuplicate() {
        val game = PartyMatch({ 0L }, Random(4))
        game.configureWordSeconds(120)
        game.start(PartyMode.WORD_DUEL, players)
        assertEquals(120000L, game.view()!!.remaining)
        assertTrue(game.view()!!.letters!!.length >= 10)
        val id = game.view()!!.gameId
        val puzzle = DuelContent.words.single { it.first == game.view()!!.letters }
        val word = puzzle.second.first()
        game.word("a", id, 1, word)
        assertTrue(runCatching { game.word("a", id, 1, word) }.isFailure)
        assertTrue(runCatching { game.word("b", id, 1, "абракадабра") }.isFailure)
        assertTrue(game.view()!!.choices.isEmpty())
        assertEquals(listOf(word), game.privateView("a")!!.words)
        assertTrue(game.privateView("b")!!.words.isEmpty())
        game.doneWords("a", id, 1)
        game.doneWords("b", id, 1)
        game.confirmWords("a", id, 1, emptyList())
        game.confirmWords("b", id, 1, emptyList())
        assertEquals(word.length * 10, game.view()!!.scores["a"])
    }

    @Test fun opponentsConfirmListsAndLearnOnlyAgreedWords() {
        val learned = mutableSetOf<String>()
        val game = PartyMatch({ 0L }, Random(4), { it in learned }, { learned.addAll(it) })
        game.start(PartyMode.WORD_DUEL, players)
        val view = game.view()!!
        val puzzle = DuelContent.words.single { it.first == view.letters }
        val candidates = puzzle.first.lowercase().replace('ё','е').toList().let { letters ->
            letters.indices.flatMap { a -> letters.indices.filter { it != a }.flatMap { b ->
                letters.indices.filter { it != a && it != b }.map { c -> "${letters[a]}${letters[b]}${letters[c]}" }
            } }
        }.distinct().filter { it !in puzzle.second }
        val first = candidates[0]
        val second = candidates[1]
        game.word("a", view.gameId, 1, first)
        game.word("a", view.gameId, 1, second)
        assertEquals(listOf(first, second), game.privateView("a")!!.words)
        assertTrue(game.privateView("b")!!.reviewWords.isEmpty())
        game.doneWords("a", view.gameId, 1)
        game.doneWords("b", view.gameId, 1)
        assertEquals(PartyStage.WORD_REVIEW, game.view()!!.stage)
        assertTrue(runCatching { game.confirmWords("a", view.gameId, 1, listOf(first)) }.isFailure)
        game.confirmWords("a", view.gameId, 1, emptyList())
        assertTrue(learned.isEmpty())
        assertTrue(runCatching { game.confirmWords("a", view.gameId, 1, emptyList()) }.isFailure)
        game.confirmWords("b", view.gameId, 1, listOf(second))
        assertEquals(PartyStage.REVEAL, game.view()!!.stage)
        assertEquals(30, game.view()!!.scores["a"])
        assertEquals(listOf(first), game.privateView("a")!!.words)
        assertEquals(setOf(first), learned)
    }

    @Test fun reviewTimeoutDoesNotLearnUnconfirmedWords() {
        var now = 0L
        val learned = mutableSetOf<String>()
        val game = PartyMatch({ now }, Random(4), { it in learned }, { learned.addAll(it) })
        game.start(PartyMode.WORD_DUEL, players)
        val view = game.view()!!
        val word = DuelContent.words.single { it.first == view.letters }.second.first()
        game.word("a", view.gameId, 1, word)
        game.doneWords("a", view.gameId, 1)
        game.doneWords("b", view.gameId, 1)
        now += 60_001
        game.tick()
        assertEquals(PartyStage.REVEAL, game.view()!!.stage)
        assertTrue(learned.isEmpty())
        assertEquals(word.length * 10, game.view()!!.scores["a"])
    }

    @Test fun duelsRejectMoreThanTwoPlayers() {
        for (mode in listOf(PartyMode.WORD_DUEL, PartyMode.BATTLESHIP)) {
            assertTrue(runCatching { PartyMatch({ 0L }).start(mode, players + ("c" to "Саша")) }.isFailure)
        }
    }

    @Test fun timedDuelsComplete() {
        for (mode in listOf(PartyMode.WORD_DUEL)) {
            var now = 0L
            val game = PartyMatch({ now }, Random(8))
            game.start(mode, players)
            repeat(mode.rounds) {
                now += 100_000
                game.tick()
                assertEquals(PartyStage.REVEAL, game.view()!!.stage)
                game.next()
            }
            assertEquals(PartyStage.RESULTS, game.view()!!.stage)
        }
    }
}
