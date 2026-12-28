package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class DuelMatchTest {
    private val players = linkedMapOf("a" to "Анна", "b" to "Борис")

    @Test fun wordsRejectUnknownAndDuplicate() {
        val game = PartyMatch(WordDuelLifecycle(), { 0L }, Random(4))
        game.configure(WordDuelSettings(120))
        game.start(players)
        assertEquals(120000L, game.view()!!.remaining)
        assertTrue((game.view()!!.publicState.data["letters"] as String).length >= 10)
        val id = game.view()!!.gameId
        val puzzle = DuelContent.words.single { it.first == game.view()!!.publicState.data["letters"] }
        val word = puzzle.second.first()
        game.execute("a", id, 1, SubmitWord(word))
        assertTrue(runCatching { game.execute("a", id, 1, SubmitWord(word)) }.isFailure)
        assertTrue(runCatching { game.execute("b", id, 1, SubmitWord("абракадабра")) }.isFailure)
        assertTrue((game.view()!!.publicState.data["choices"] as List<*>).isEmpty())
        assertEquals(listOf(word), game.privateView("a")!!["words"])
        assertTrue((game.privateView("b")!!["words"] as List<*>).isEmpty())
        game.execute("a", id, 1, FinishWords)
        game.execute("b", id, 1, FinishWords)
        game.execute("a", id, 1, ConfirmWords(emptyList()))
        game.execute("b", id, 1, ConfirmWords(emptyList()))
        assertEquals(word.length * 10, game.view()!!.scores["a"])
    }

    @Test fun opponentsConfirmListsAndLearnOnlyAgreedWords() {
        val learned = mutableSetOf<String>()
        val game = PartyMatch(WordDuelLifecycle({ it in learned }, { learned.addAll(it) }), { 0L }, Random(4))
        game.start(players)
        val view = game.view()!!
        val puzzle = DuelContent.words.single { it.first == view.publicState.data["letters"] }
        val candidates = puzzle.first.lowercase().replace('ё','е').toList().let { letters ->
            letters.indices.flatMap { a -> letters.indices.filter { it != a }.flatMap { b ->
                letters.indices.filter { it != a && it != b }.map { c -> "${letters[a]}${letters[b]}${letters[c]}" }
            } }
        }.distinct().filter { it !in puzzle.second }
        val first = candidates[0]
        val second = candidates[1]
        game.execute("a", view.gameId, 1, SubmitWord(first))
        game.execute("a", view.gameId, 1, SubmitWord(second))
        assertEquals(listOf(first, second), game.privateView("a")!!["words"])
        assertTrue((game.privateView("b")!!["reviewWords"] as List<*>).isEmpty())
        game.execute("a", view.gameId, 1, FinishWords)
        game.execute("b", view.gameId, 1, FinishWords)
        assertEquals("WORD_REVIEW", game.view()!!.publicState.stage)
        assertTrue(runCatching { game.execute("a", view.gameId, 1, ConfirmWords(listOf(first))) }.isFailure)
        game.execute("a", view.gameId, 1, ConfirmWords(emptyList()))
        assertTrue(learned.isEmpty())
        assertTrue(runCatching { game.execute("a", view.gameId, 1, ConfirmWords(emptyList())) }.isFailure)
        game.execute("b", view.gameId, 1, ConfirmWords(listOf(second)))
        assertEquals("REVEAL", game.view()!!.publicState.stage)
        assertEquals(30, game.view()!!.scores["a"])
        assertEquals(listOf(first), game.privateView("a")!!["words"])
        assertEquals(setOf(first), learned)
    }

    @Test fun reviewTimeoutDoesNotLearnUnconfirmedWords() {
        var now = 0L
        val learned = mutableSetOf<String>()
        val game = PartyMatch(WordDuelLifecycle({ it in learned }, { learned.addAll(it) }), { now }, Random(4))
        game.start(players)
        val view = game.view()!!
        val word = DuelContent.words.single { it.first == view.publicState.data["letters"] }.second.first()
        game.execute("a", view.gameId, 1, SubmitWord(word))
        game.execute("a", view.gameId, 1, FinishWords)
        game.execute("b", view.gameId, 1, FinishWords)
        now += 60_001
        game.tick()
        assertEquals("REVEAL", game.view()!!.publicState.stage)
        assertTrue(learned.isEmpty())
        assertEquals(word.length * 10, game.view()!!.scores["a"])
    }

    @Test fun duelsRejectMoreThanTwoPlayers() {
        run {
            assertTrue(runCatching { PartyMatch(WordDuelLifecycle(), { 0L }).start(players + ("c" to "Саша")) }.isFailure)
        }
    }

    @Test fun timedDuelsComplete() {
        run {
            var now = 0L
            val game = PartyMatch(WordDuelLifecycle(), { now }, Random(8))
            game.start(players)
            repeat(requireNotNull(game.descriptor.rounds)) {
                now += 100_000
                game.tick()
                assertEquals("REVEAL", game.view()!!.publicState.stage)
                game.next()
            }
            assertEquals("RESULTS", game.view()!!.publicState.stage)
        }
    }
}
