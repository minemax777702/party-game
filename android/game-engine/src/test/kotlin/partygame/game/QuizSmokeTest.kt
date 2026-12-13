package partygame.game

fun main() {
    var now = 0L
    val game = Quiz(sampleQuestions().take(2), { now }, 1000)
    check(runCatching { game.start(setOf("a")) }.isFailure)
    game.start(setOf("a", "b"))
    check(game.view().correct == null)
    game.answer("a", 1, 1)
    check(runCatching { game.answer("a", 1, 1) }.isFailure)
    check(game.view().phase == QuizPhase.QUESTION)
    game.answer("b", 1, 0)
    check(game.view().phase == QuizPhase.REVEAL)
    check(game.view().scores == mapOf("a" to 100, "b" to 0))
    game.next()
    check(runCatching { game.answer("a", 1, 2) }.isFailure)
    now = 1000
    check(game.view().phase == QuizPhase.REVEAL)
    check(runCatching { game.answer("a", 2, 2) }.isFailure)
    game.next()
    check(game.view().phase == QuizPhase.RESULTS)
    game.reset()
    check(game.view().phase == QuizPhase.LOBBY)
    println("Quiz smoke test passed")
}
