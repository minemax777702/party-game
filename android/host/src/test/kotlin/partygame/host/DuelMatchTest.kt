package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class DuelMatchTest {
    private val players = linkedMapOf("a" to "Анна", "b" to "Борис")

    @Test fun secretAuctionBudgetAndTie() {
        val game = PartyMatch({ 0L }, Random(9))
        game.start(PartyMode.AUCTION, players)
        val id = game.view()!!.gameId
        assertTrue(runCatching { game.bid("a", id, 1, 501) }.isFailure)
        game.bid("a", id, 1, 90)
        assertTrue(game.view()!!.results.isEmpty())
        assertEquals(500, game.view()!!.budgets["a"])
        assertEquals(500, game.view()!!.scores["a"])
        assertTrue(game.view()!!.accounts.getValue("a").purchases.isEmpty())
        game.bid("b", id, 1, 80)
        assertEquals(500, game.view()!!.budgets["b"])
        val account = game.view()!!.accounts.getValue("a")
        assertEquals(90, account.purchases.single().price)
        assertEquals(account.purchases.single().value, account.assets)
        assertEquals(410 + account.assets, account.balance)
        assertEquals(account.balance, account.cash)
        assertEquals(account.balance, game.view()!!.budgets["a"])
        assertEquals(account.balance, game.view()!!.scores["a"])
        game.next()
        game.bid("a", id, 2, account.balance)
        game.bid("b", id, 2, 0)
        val nextAccount = game.view()!!.accounts.getValue("a")
        assertEquals(nextAccount.purchases.last().value, nextAccount.balance)
        assertEquals(500, game.view()!!.budgets["b"])
        val restored = PartyMatch({ 0L })
        restored.restore(game.checkpoint()!!)
        assertEquals(nextAccount, restored.view()!!.accounts.getValue("a"))
    }

    @Test fun territoryEnforcesTurnAndAdjacency() {
        val game = PartyMatch({ 0L }, Random(2))
        game.start(PartyMode.TERRITORY, players)
        val id = game.view()!!.gameId
        assertEquals(listOf(1,6), game.view()!!.legalCells)
        assertTrue(runCatching { game.claim("b", id, 1, 34) }.isFailure)
        assertTrue(runCatching { game.claim("a", id, 1, 20) }.isFailure)
        game.claim("a", id, 1, 1)
        assertEquals("a", game.view()!!.board[1])
        assertEquals(2, game.view()!!.scores["a"])
        assertEquals("b", game.view()!!.turn)
        var iterations = 0
        while (game.view()!!.stage == PartyStage.CLAIM && iterations++ < 36) {
            val view = game.view()!!
            game.claim(view.turn!!, id, view.round, view.legalCells.first())
        }
        assertEquals(PartyStage.RESULTS, game.view()!!.stage)
        assertEquals(game.view()!!.board.count { it != null }, game.view()!!.scores.values.sum())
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
        assertEquals(word.length * 10, game.view()!!.scores["a"])
    }

    @Test fun opponentsReviewUnknownWordsAndCannotReviewOwn() {
        val game = PartyMatch({ 0L }, Random(4))
        game.start(PartyMode.WORD_DUEL, players)
        val view = game.view()!!
        val puzzle = DuelContent.words.single { it.first == view.letters }
        val candidates = puzzle.first.lowercase().toList().let { letters ->
            letters.indices.flatMap { a -> letters.indices.filter { it != a }.flatMap { b ->
                letters.indices.filter { it != a && it != b }.map { c -> "${letters[a]}${letters[b]}${letters[c]}" }
            } }
        }.distinct().filter { it !in puzzle.second }
        val first = candidates[0]
        val second = candidates[1]
        game.word("a", view.gameId, 1, first)
        game.word("a", view.gameId, 1, second)
        assertTrue(game.privateView("a")!!.words.isEmpty())
        assertTrue(game.privateView("b")!!.reviewWords.isEmpty())
        game.doneWords("a", view.gameId, 1)
        game.doneWords("b", view.gameId, 1)
        assertEquals(PartyStage.WORD_REVIEW, game.view()!!.stage)
        assertTrue(runCatching { game.reviewWord("a", view.gameId, 1, first, true) }.isFailure)
        game.reviewWord("b", view.gameId, 1, first, true)
        assertTrue(runCatching { game.reviewWord("b", view.gameId, 1, first, true) }.isFailure)
        game.reviewWord("b", view.gameId, 1, second, false)
        assertEquals(PartyStage.REVEAL, game.view()!!.stage)
        assertEquals(30, game.view()!!.scores["a"])
        assertEquals(listOf(first), game.privateView("a")!!.words)
    }

    @Test fun colorScoresInkNotMeaning() {
        var now = 0L
        val game = PartyMatch({ now }, Random(7))
        game.start(PartyMode.COLOR_TRAP, players)
        val view = game.view()!!
        assertTrue(view.choices.none { it.truth })
        val correct = DuelContent.inks.indexOf(view.ink).toString()
        val wrong = DuelContent.colors.indexOf(view.colorWord).toString()
        assertNotEquals(correct, wrong)
        now += 1000
        game.color("a", view.gameId, 1, correct)
        game.color("b", view.gameId, 1, wrong)
        assertEquals(143, game.view()!!.scores["a"])
        assertEquals(0, game.view()!!.scores["b"])
        assertTrue(game.view()!!.choices.single { it.truth }.id == correct)
    }

    @Test fun duelsRejectMoreThanTwoPlayers() {
        for (mode in listOf(PartyMode.AUCTION, PartyMode.TERRITORY, PartyMode.WORD_DUEL, PartyMode.COLOR_TRAP)) {
            assertTrue(runCatching { PartyMatch({ 0L }).start(mode, players + ("c" to "Саша")) }.isFailure)
        }
    }

    @Test fun timedDuelsComplete() {
        for (mode in listOf(PartyMode.AUCTION, PartyMode.WORD_DUEL, PartyMode.COLOR_TRAP)) {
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
