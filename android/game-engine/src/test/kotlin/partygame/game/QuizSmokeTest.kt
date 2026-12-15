package partygame.game

import kotlin.random.Random

fun main() {
    val bank = QuestionBank.all()
    check(bank.size == 1000)
    check(bank.all { it.options.size == 4 && it.options.distinct().size == 4 })
    var now = 0L
    val game = Quiz(bank, { now }, 1000, Random(42))
    game.configure(GameSettings(rounds = 2, automatic = false))
    game.start(setOf("a", "b"))
    check(game.view().phase == QuizPhase.COUNTDOWN)
    now = 3000
    val first = game.view()
    check(first.phase == QuizPhase.QUESTION && first.correct == null && first.results.isEmpty())
    game.pause()
    now += 5000
    check(game.view().remainingMillis == 1000L)
    game.resume()
    val correct = bank.first { it.text == first.question }.let { first.options.indexOf(it.options[it.correct]) }
    check(runCatching { game.answer("a", 1, correct, "old-game") }.isFailure)
    game.answer("a", 1, correct, first.gameId)
    check(runCatching { game.answer("a", 1, correct, first.gameId) }.isFailure)
    game.answer("b", 1, (correct + 1) % 4, first.gameId)
    check(game.view().phase == QuizPhase.REVEAL && game.view().scores["a"] == 200)
    game.next()
    now += 3000
    check(game.view().phase == QuizPhase.QUESTION)
    now += 1000
    check(game.view().phase == QuizPhase.REVEAL)
    game.next()
    check(game.view().phase == QuizPhase.RESULTS)
    game.reset()
    check(game.view().phase == QuizPhase.LOBBY)
}
