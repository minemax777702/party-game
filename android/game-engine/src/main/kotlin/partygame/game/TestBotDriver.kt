package partygame.game

import kotlin.random.Random

/** Drives the real game engines; never fabricates scores or public snapshots. */
class TestBotDriver(
    private val clock: () -> Long,
    private val random: Random = Random.Default
) {
    private var scope = ""
    private val due = mutableMapOf<String, Long>()
    private val wordGoals = mutableMapOf<String, Int>()

    fun reset() {
        scope = ""
        due.clear()
        wordGoals.clear()
    }

    private fun enter(key: String) {
        if (scope != key) {
            reset()
            scope = key
        }
    }

    private fun ready(id: String, delay: Long): Boolean {
        val now = clock()
        val at = due.getOrPut(id) { now + delay }
        if (now < at) return false
        due.remove(id)
        return true
    }

    fun step(quiz: Quiz, party: PartyMatch, actors: Set<String>, automatic: Boolean): Boolean {
        if (actors.isEmpty()) { reset(); return false }
        val view = party.view()
        if (view == null) {
            val game = quiz.view()
            if (game.paused) { reset(); return false }
            enter("quiz:${game.gameId}:${game.round}:${game.phase}")
            if (game.phase == QuizPhase.REVEAL && automatic && ready("next", 2300)) {
                quiz.next()
                return true
            }
            if (game.phase != QuizPhase.QUESTION) return false
            val player = actors.firstOrNull {
                it in game.stats && it !in game.answered && ready(it, random.nextLong(800, 2300))
            } ?: return false
            val question = quiz.checkpoint().selected[game.round - 1]
            val answer = if (random.nextInt(100) < 70) question.correct else
                question.options.indices.filter { it != question.correct }.random(random)
            quiz.answer(player, game.round, answer, game.gameId)
            return true
        }

        if (view.paused) { reset(); return false }
        enter("party:${view.gameId}:${view.round}:${view.stage}")
        if (view.stage == PartyStage.REVEAL && automatic && ready("next", 2300)) {
            party.next()
            return true
        }
        val available = actors.filter { it in view.scores && it !in view.submitted }
        if (view.stage == PartyStage.FLEET_SETUP) {
            val player = available.firstOrNull { ready(it,1000) } ?: return false
            party.randomizeFleet(player,view.gameId,view.round)
            party.readyFleet(player,view.gameId,view.round)
            return true
        }
        if (view.stage == PartyStage.FLEET_FIRE) {
            val player = view.turn ?: return false
            if (player !in actors || !ready(player,550)) return false
            val target = view.scores.keys.single { it != player }
            party.shootFleet(player,view.gameId,view.round,FleetRules.target(view.fleets.getValue(target),party.fleetDifficulty,random))
            return true
        }
        val delay = when (view.stage) {
            PartyStage.SIGNAL -> 300L
            PartyStage.WORDS -> 450L
            PartyStage.WORD_REVIEW -> 1800L
            else -> 1100L
        }
        val supported = setOf(PartyStage.SIGNAL, PartyStage.BID,
            PartyStage.WORDS, PartyStage.WORD_REVIEW)
        if (view.stage !in supported) return false
        val player = available.firstOrNull { ready(it, delay + random.nextLong(0, 400)) } ?: return false
        val match = view.gameId
        val round = view.round
        when (view.stage) {
            PartyStage.SIGNAL -> party.tap(player, match, round)
            PartyStage.BID -> {
                val budget = view.budgets.getValue(player)
                val estimate = view.estimate?.substringBefore('–')?.toIntOrNull() ?: 100
                val bid = (estimate + random.nextInt(-35, 21)).coerceIn(0, budget)
                party.bid(player, match, round, bid)
            }
            PartyStage.WORDS -> {
                val personal = requireNotNull(party.privateView(player))
                val goal = wordGoals.getOrPut(player) { random.nextInt(3, 8) }
                val dictionary = DuelContent.words.first { it.first == view.letters }.second
                val word = if (personal.words.size < goal) dictionary.filter { it !in personal.words && it.length in 3..8 }.randomOrNull(random) else null
                if (word == null) party.doneWords(player, match, round)
                else party.word(player, match, round, word)
            }
            PartyStage.WORD_REVIEW -> {
                val excluded = party.privateView(player)?.reviewWords.orEmpty().filter { !it.known }.map { it.word }
                party.confirmWords(player, match, round, excluded)
            }
            else -> return false
        }
        return true
    }
}
