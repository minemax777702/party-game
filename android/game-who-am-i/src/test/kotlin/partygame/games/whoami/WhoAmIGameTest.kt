package partygame.games.whoami

import org.junit.Assert.*
import org.junit.Test
import partygame.game.RegisteredGame
import partygame.game.PartyCommandRequest
import kotlin.random.Random

class WhoAmIGameTest {
    private class Fixture(count: Int = 3, settings: WhoAmISettings = WhoAmISettings()) {
        var time = 0L
        val players = (1..count).associate { "p$it" to "Player $it" }
        val game = WhoAmIGame.create({ time }, Random(42)).apply {
            configure(settings)
            start(players)
        }
        val fields get() = game.presentation().fields
        @Suppress("UNCHECKED_CAST")
        val party get() = fields.getValue("party") as Map<String, Any?>
        val current get() = party.getValue("current") as String
        @Suppress("UNCHECKED_CAST")
        val order get() = party.getValue("order") as List<String>
        @Suppress("UNCHECKED_CAST")
        val places get() = party.getValue("places") as List<String>
        fun command(player: String, action: String, vararg fields: Pair<String, Any?>) {
            val payload = mapOf("revision" to party["revision"]) + fields.toMap()
            game.execute(PartyCommandRequest(player, this.fields.getValue("gameId") as String,
                this.fields.getValue("round") as Int, game.commands.getValue(action)(payload)))
        }
        fun vote(answer: String, guess: Boolean = false) {
            val active = current
            command(active, if (guess) "whoGuess" else "whoQuestion")
            order.filter { it != active }.forEach { command(it, "whoVote", "answer" to answer) }
        }
        @Suppress("UNCHECKED_CAST")
        fun secrets(player: String): Map<String, String> =
            game.privatePresentation(player)!!.getValue("characters") as Map<String, String>
    }

    @Test fun privateCardsNeverContainOwnCharacterAndPublicStateHasNoCards() {
        for (count in 2..8) {
            val fixture = Fixture(count)
            val actual = mutableMapOf<String, String>()
            for (id in fixture.order) {
                val secret = fixture.secrets(id)
                assertFalse(secret.containsKey(id))
                assertEquals(count - 1, secret.size)
                actual.putAll(secret)
            }
            assertEquals(count, actual.values.toSet().size)
            assertFalse(fixture.party.containsKey("characters"))
            assertNull(fixture.game.privatePresentation("spectator"))
        }
    }

    @Test fun soundEventsTrackRepeatedAnswersAndCorrectGuess() {
        val f = Fixture()
        assertEquals(0, f.party["soundSequence"])
        assertNull(f.party["soundEvent"])
        val first = f.current
        repeat(2) { index ->
            f.vote("yes")
            assertEquals("yes", f.party["soundEvent"])
            assertEquals(index + 1, f.party["soundSequence"])
            assertEquals(first, f.current)
        }
        f.vote("unknown")
        assertEquals("unknown", f.party["soundEvent"])
        assertEquals(3, f.party["soundSequence"])
        f.vote("no")
        assertEquals("no", f.party["soundEvent"])
        assertEquals(4, f.party["soundSequence"])
        f.vote("yes", guess = true)
        assertEquals("solved", f.party["soundEvent"])
        assertEquals(5, f.party["soundSequence"])
        f.time += 60_001
        assertTrue(f.game.tick())
        assertEquals("timeout", f.party["soundEvent"])
        assertEquals(6, f.party["soundSequence"])
    }

    @Test fun yesKeepsTurnAndNoPassesTurn() {
        val f = Fixture()
        val first = f.current
        f.vote("yes")
        assertEquals(first, f.current)
        assertEquals(1, f.party["questionsAsked"])
        f.vote("no")
        assertNotEquals(first, f.current)
        assertEquals(0, f.party["questionsAsked"])
    }

    @Test fun fullModeAllowsLastPlayerToGuessAndSolvedPlayersStillVote() {
        for (count in 2..8) {
            val f = Fixture(count)
            val solved = mutableListOf<String>()
            repeat(count) {
                solved.add(f.current)
                f.vote("yes", guess = true)
                assertEquals(solved, f.places)
                if (it < count - 1) {
                    assertEquals("QUESTION", f.fields["phase"])
                    assertFalse(f.current in solved)
                }
            }
            assertEquals("RESULTS", f.fields["phase"])
            assertTrue(f.party.containsKey("characters"))
            assertEquals(1000, f.game.presentation().players.getValue(solved.first())["score"])
        }
    }

    @Test fun quickAndClassicModesFinishAtTheirRespectiveLimits() {
        for ((mode, limit) in listOf("quick" to 1, "classic" to 3)) {
            val f = Fixture(4, WhoAmISettings(finish = mode))
            repeat(limit) { f.vote("yes", guess = true) }
            assertEquals("RESULTS", f.fields["phase"])
            assertEquals(limit, f.places.size)
        }
    }

    @Test fun staleCommandsAndDuplicateVotesRejected() {
        val f = Fixture()
        val current = f.current
        val other = f.order.first { it != current }
        val oldRevision = f.party["revision"]
        assertThrows(IllegalStateException::class.java) { f.command(other, "whoQuestion") }
        f.command(current, "whoQuestion")
        assertThrows(IllegalStateException::class.java) { f.command(current, "whoVote", "answer" to "yes") }
        assertThrows(IllegalStateException::class.java) { f.command(other, "whoVote", "answer" to "yes", "revision" to oldRevision) }
        f.command(other, "whoVote", "answer" to "yes")
        assertThrows(IllegalStateException::class.java) { f.command(other, "whoVote", "answer" to "no") }
    }

    @Test fun tieKeepsTurnAndTimeoutWithoutVotesPasses() {
        val f = Fixture()
        val first = f.current
        val voters = f.order.filter { it != first }
        f.command(first, "whoQuestion")
        f.command(voters[0], "whoVote", "answer" to "yes")
        f.command(voters[1], "whoVote", "answer" to "no")
        assertEquals(first, f.current)
        f.command(first, "whoQuestion")
        f.time += 20_001
        assertTrue(f.game.tick())
        assertNotEquals(first, f.current)
    }

    @Test fun positiveAnswerResetsTimerInBothModes() {
        for (variant in listOf("classic", "chaos")) {
            for (seconds in listOf(30, 60, 90)) {
                val f = Fixture(settings = WhoAmISettings(variant = variant, turnSeconds = seconds))
                val first = f.current
                repeat(2) {
                    f.time += 15_000
                    f.command(first, "whoQuestion")
                    f.time += 10_000
                    f.order.filter { it != first }.forEach { f.command(it, "whoVote", "answer" to "yes") }
                    assertEquals(first, f.current)
                    assertEquals(seconds * 1000L, f.fields["remaining"])
                    assertEquals(it + 1, f.party["questionsAsked"])
                }
                assertEquals(1, (f.party["turnCounts"] as Map<*, *>)[first])
                f.time += seconds * 1000L + 1
                assertTrue(f.game.tick())
                assertNotEquals(first, f.current)
            }
        }
    }

    @Test fun unknownAnswerResumesRemainingTimeAfterVoting() {
        val f = Fixture()
        val first = f.current
        f.time += 15_000
        f.command(first, "whoQuestion")
        f.time += 10_000
        f.order.filter { it != first }.forEach { f.command(it, "whoVote", "answer" to "unknown") }
        assertEquals(first, f.current)
        assertEquals(45_000L, f.fields["remaining"])
        f.time += 45_001
        assertTrue(f.game.tick())
        assertNotEquals(first, f.current)
    }

    @Test fun questionLimitStillPassesTurnAfterPositiveAnswer() {
        val f = Fixture(settings = WhoAmISettings(questions = 3))
        val first = f.current
        repeat(2) {
            f.vote("yes")
            assertEquals(first, f.current)
        }
        f.vote("yes")
        assertNotEquals(first, f.current)
        assertEquals(0, f.party["questionsAsked"])
    }

    @Test fun positiveAnswerDoesNotEnableTimerInUntimedMode() {
        val f = Fixture(settings = WhoAmISettings(turnSeconds = 0))
        val first = f.current
        f.vote("yes")
        assertEquals(first, f.current)
        f.time += 100_000
        assertFalse(f.game.tick())
        assertEquals(first, f.current)
    }

    @Test fun manualAssignmentAndTimeoutFallback() {
        val f = Fixture(2, WhoAmISettings(assignment = "players"))
        val first = f.order.first()
        val target = f.game.privatePresentation(first)!!.getValue("assignTarget") as String
        assertNotEquals(first, target)
        assertFalse(f.game.privatePresentation(first)!!.containsKey("characters"))
        f.command(first, "whoAssign", "card" to "Шрек")
        f.time += 60_001
        assertTrue(f.game.tick())
        assertEquals("Шрек", f.secrets(first)[target])
        assertFalse(f.secrets(target).containsKey(target))
    }

    @Test fun roundScoresAndRecoveryArePreserved() {
        val f = Fixture(2, WhoAmISettings(rounds = 2))
        val first = f.current
        val privateCards = f.secrets(first)
        f.vote("yes", guess = true)
        val restored = WhoAmIGame.create({ f.time }, Random(7))
        restored.restoreState(f.game.saveState())
        assertEquals(f.game.presentation(), restored.presentation())
        assertEquals(privateCards, restored.privatePresentation(first)!!["characters"])
        f.vote("yes", guess = true)
        assertEquals("REVEAL", f.fields["phase"])
        f.game.session.next()
        assertEquals(2, f.fields["round"])
        assertEquals(2, f.fields["total"])
        assertEquals(0, f.places.size)
        f.vote("yes", guess = true)
        f.vote("yes", guess = true)
        assertEquals("RESULTS", f.fields["phase"])
        assertEquals(4000, f.game.presentation().players.values.sumOf { it["score"] as Int })
    }

    @Test fun chaosEconomyAndDuelTimeoutPreserveMainTurn() {
        val f = Fixture(2, WhoAmISettings(variant = "chaos"))
        val first = f.current
        val other = f.order.first { it != first }
        fun coins(player: String) = (f.party["coins"] as Map<*, *>)[player]
        assertEquals(30, coins(first))
        repeat(4) { f.vote("yes") }
        assertEquals(65, coins(first))
        f.vote("no")
        assertEquals(other, f.current)
        val oldCard = f.secrets(other).getValue(first)
        f.command(first, "whoAttack", "ability" to "replace")
        assertEquals(5, coins(first))
        assertEquals("duel", f.party["step"])
        assertThrows(IllegalStateException::class.java) { f.command(first, "whoAttack", "ability" to "replace") }
        assertThrows(IllegalStateException::class.java) { f.command(other, "whoDuelAnswer", "index" to 0, "choice" to 0) }
        f.time += 10_001
        assertTrue(f.game.tick())
        answerDuel(f, other, true)
        f.time += 60_001
        assertTrue(f.game.tick())
        assertEquals("ask", f.party["step"])
        assertEquals(other, f.current)
        assertEquals(oldCard, f.secrets(other)[first])
        assertFalse((f.party["changedCards"] as List<*>).contains(first))
        assertFalse(f.secrets(first).containsKey(first))
        assertEquals(40, coins(other))
    }

    private fun answerDuel(f: Fixture, player: String, correct: Boolean) {
        val duel = f.party.getValue("duel") as Map<*, *>
        val task = (duel["tasks"] as Map<*, *>)[player] as Map<*, *>
        val options = (task["options"] as List<*>).map { it.toString() }
        val answer = when (duel["kind"]) {
            "math" -> {
                val numbers = Regex("\\d+").findAll(task["prompt"].toString()).map { it.value.toInt() }.toList()
                options.indexOf(numbers.sum().toString())
            }
            "odd" -> options.indexOfFirst { value -> options.count { it == value } == 1 }
            else -> options.indices.maxByOrNull { options[it].toInt() }!!
        }
        assertTrue(answer in options.indices)
        val index = (duel["progress"] as Map<*, *>)[player]
        f.command(player, "whoDuelAnswer", "index" to index, "choice" to if (correct) answer else (answer + 1) % options.size)
    }

    @Test fun defensiveAbilitiesResolveTheActualAttack() {
        for (ability in listOf("replace", "steal")) {
            for (defense in listOf("none", "shield", "reflect")) {
                for (winner in listOf("attacker", "defender", "tie")) {
                    val f = Fixture(2, WhoAmISettings(variant = "chaos"))
                    val attacker = f.current
                    repeat(4) { f.vote("yes") }
                    f.vote("no")
                    val defender = f.current
                    repeat(2) { f.vote("yes") }
                    val attackerCard = f.secrets(defender).getValue(attacker)
                    val defenderCard = f.secrets(attacker).getValue(defender)
                    f.command(attacker, "whoAttack", "ability" to ability)
                    assertFalse((f.party["duel"] as Map<*, *>).containsKey("tasks"))
                    assertThrows(IllegalStateException::class.java) { f.command(attacker, "whoDefend", "ability" to defense) }
                    f.command(defender, "whoDefend", "ability" to defense)
                    assertThrows(IllegalStateException::class.java) { f.command(defender, "whoDefend", "ability" to defense) }
                    repeat(6) {
                        answerDuel(f, attacker, winner != "defender")
                        answerDuel(f, defender, winner != "attacker")
                    }
                    val result = f.party["duelOutcome"] as Map<*, *>
                    val effect = when {
                        winner == "tie" -> "tie"
                        winner == "attacker" && defense == "shield" -> "blocked"
                        winner == "defender" && defense == "reflect" -> "reflected"
                        winner == "attacker" -> "hit"
                        else -> "repelled"
                    }
                    assertEquals(effect, result["effect"])
                    assertEquals(effect == "reflected" && ability == "replace", attackerCard != f.secrets(defender)[attacker])
                    assertEquals(effect == "hit" && ability == "replace", defenderCard != f.secrets(attacker)[defender])
                    val stolen = if (ability == "steal" && effect in setOf("hit", "reflected")) 20 else 0
                    // A defender who bought reflection has exactly 20 coins left; the attacker has 25.
                    assertEquals(stolen.toString(), result["stolen"])
                    assertEquals("ask", f.party["step"])
                    assertEquals(defender, f.current)
                }
            }
        }
    }

    @Test fun unknownCardReplacementRequiresMajorityAndDoesNotRevealOwnCard() {
        val f = Fixture(3)
        val player = f.current
        val voters = f.order.filter { it != player }
        val seen = mutableSetOf(f.secrets(voters.first()).getValue(player))
        repeat(3) {
            val previous = f.secrets(voters.first()).getValue(player)
            val revision = f.party["revision"]
            val version = f.party["privateVersion"] as Int
            assertEquals(true, f.party["replacementAvailable"])
            assertThrows(IllegalStateException::class.java) { f.command(player, "whoReplaceUnknown") }
            f.command(voters[0], "whoReplaceUnknown")
            assertEquals(previous, f.secrets(voters[0])[player])
            assertThrows(IllegalStateException::class.java) { f.command(voters[0], "whoReplaceUnknown") }
            f.command(voters[1], "whoReplaceUnknown")
            val replacement = f.secrets(voters[0]).getValue(player)
            assertTrue(seen.add(replacement))
            assertEquals(replacement, f.secrets(voters[1])[player])
            assertEquals(emptyList<String>(), f.party["replacementVotes"])
            assertEquals(version + 1, f.party["privateVersion"])
            assertEquals(player, f.current)
            assertTrue((f.party["changedCards"] as List<*>).contains(player))
            assertFalse(f.party.containsKey("coins"))
            assertFalse(f.secrets(player).containsKey(player))
            assertThrows(IllegalStateException::class.java) {
                f.command(voters[0], "whoReplaceUnknown", "revision" to revision)
            }
        }
    }

    @Test fun fewerOwnTurnsEarnMorePointsAndEqualTurnsTie() {
        val f = Fixture(3)
        val first = f.current
        f.vote("yes")
        f.vote("yes")
        assertEquals(1, (f.party["turnCounts"] as Map<*, *>)[first])
        f.vote("no")
        val second = f.current
        f.vote("yes", guess = true)
        val third = f.current
        f.vote("yes", guess = true)
        assertEquals(first, f.current)
        assertEquals(2, (f.party["turnCounts"] as Map<*, *>)[first])
        f.vote("yes", guess = true)
        val scores = f.game.presentation().players
        assertEquals(500, scores.getValue(first)["score"])
        assertEquals(1000, scores.getValue(second)["score"])
        assertEquals(1000, scores.getValue(third)["score"])
        assertEquals(listOf(second, third, first), f.places)
    }

    @Test fun untimedTurnsSupportManualPassAndQuestionLimit() {
        val f = Fixture(3, WhoAmISettings(turnSeconds = 0, questions = 1))
        val first = f.current
        f.time += 100_000
        assertFalse(f.game.tick())
        f.vote("yes")
        assertNotEquals(first, f.current)
        val next = f.current
        f.command(next, "whoPass")
        assertNotEquals(next, f.current)
    }
}
