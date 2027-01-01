package partygame.games.quiz

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class OwnQuizGameTest {
    private class Fixture(settings: QuizSettings = QuizSettings(rounds = 1, categories = 3, questions = 3, specials = false)) {
        var time = 0L
        val ids = listOf("a", "b", "c")
        val game = OwnQuizGame.create({ time }, Random(42)).apply {
            configure(settings)
            start(ids.associateWith { it })
        }
        val fields get() = game.presentation().fields
        @Suppress("UNCHECKED_CAST")
        val party get() = fields["party"] as Map<String, Any?>
        val chooser get() = party["chooser"] as String
        val step get() = party["step"] as String
        fun score(id: String) = game.presentation().players.getValue(id)["score"] as Int
        fun send(id: String, action: String, vararg fields: Pair<String, Any?>) {
            val payload = mapOf("revision" to party["revision"]) + fields.toMap()
            game.execute(PartyCommandRequest(id, this.fields["gameId"] as String, this.fields["round"] as Int,
                game.commands.getValue(action)(payload)))
        }
        fun expire() {
            time += (fields["remaining"] as Number).toLong() + 1
            assertTrue(game.tick())
        }
        fun choose(index: Int = 0) = send(chooser, "quizSelect", "value" to index)
    }

    @Test fun firstBuzzWinsAndWrongAnswerAllowsAnotherPlayer() {
        val f = Fixture()
        val chooser = f.chooser
        assertThrows(IllegalStateException::class.java) { f.send(f.ids.first { it != chooser }, "quizSelect", "value" to 0) }
        assertNull(f.party["question"])
        f.choose()
        assertEquals("reading", f.step)
        assertNull(f.party["answer"])
        assertThrows(IllegalStateException::class.java) { f.send("a", "quizBuzz") }
        f.expire()
        f.send("a", "quizBuzz")
        assertThrows(IllegalStateException::class.java) { f.send("b", "quizBuzz") }
        f.send("a", "quizAnswer", "text" to "incorrect")
        assertEquals(-100, f.score("a"))
        assertEquals(mapOf("a" to "wrong"), f.party["answerBadges"])
        assertThrows(IllegalStateException::class.java) { f.send("a", "quizBuzz") }
        f.send("b", "quizBuzz")
        f.send("b", "quizAnswer", "text" to " РИМ! ")
        assertEquals(100, f.score("b"))
        assertEquals("reveal", f.step)
        assertEquals("b", f.chooser)
        assertEquals("Рим", f.party["answer"])
        f.expire()
        assertEquals("board", f.step)
        assertNull(f.party["answer"])
        assertThrows(IllegalArgumentException::class.java) { f.choose() }
    }

    @Test fun ambiguousAnswerCanBeAcceptedByMajorityWithoutLeakingRightAnswer() {
        val f = Fixture(QuizSettings(rounds=1,categories=3,questions=3,specials=false,review=true))
        f.choose()
        f.expire()
        f.send("a", "quizBuzz")
        f.send("a", "quizAnswer", "text" to "столица Италии — Рим")
        assertEquals("review", f.step)
        assertNull(f.party["answer"])
        assertThrows(IllegalStateException::class.java) { f.send("a", "quizReview", "text" to "yes") }
        f.send("b", "quizReview", "text" to "yes")
        assertThrows(IllegalStateException::class.java) { f.send("b", "quizReview", "text" to "yes") }
        f.send("c", "quizReview", "text" to "yes")
        assertEquals(100, f.score("a"))
        assertEquals("reveal", f.step)
    }

    @Test fun negativeScoresCanBeDisabled() {
        val f = Fixture(QuizSettings(rounds=1,categories=3,questions=3,specials=false,negative=false))
        f.choose()
        f.expire()
        f.send("a", "quizBuzz")
        f.expire()
        assertEquals(0, f.score("a"))
    }

    @Test fun finalStakesAndAnswersRemainSecretUntilReveal() {
        val f = Fixture()
        f.choose()
        f.expire()
        f.send("a", "quizBuzz")
        f.send("a", "quizAnswer", "text" to "Рим")
        f.expire()
        repeat(8) {
            f.expire()
            f.expire()
            f.expire()
            f.expire()
        }
        assertEquals("finalThemes", f.step)
        assertNull(f.party["question"])
        repeat(2) { f.expire() }
        assertEquals("finalStake", f.step)
        assertNull(f.party["question"])
        assertThrows(IllegalArgumentException::class.java) { f.send("a", "quizStake", "value" to 101) }
        f.send("a", "quizStake", "value" to 50)
        assertEquals("finalAnswer", f.step)
        assertNull(f.party["answer"])
        assertFalse(f.party.containsKey("stakes"))
        val question = QuizQuestions.finalQuestions.first { it.prompt == f.party["question"] }
        f.send("a", "quizFinalAnswer", "text" to question.answers.first())
        assertEquals(150, f.score("a"))
        assertEquals("reveal", f.step)
        f.expire()
        assertEquals("RESULTS", f.fields["phase"])
    }

    @Test fun specialQuestionTypesAndTimersTerminate() {
        val f = Fixture(QuizSettings(rounds=1,categories=3,questions=3,specials=true,final=false))
        val seen = mutableSetOf<String>()
        repeat(150) {
            if (f.step == "finished") return@repeat
            (f.party["kind"] as? String)?.let(seen::add)
            f.expire()
        }
        assertEquals("finished", f.step)
        assertTrue(seen.containsAll(listOf("normal", "auction", "cat", "allin", "blitz")))
    }

    private fun specialFixture(kind: String): Fixture {
        val question = QuizQuestion("Тест", listOf("Да"), kind, options = listOf("Да", "Нет"))
        val pack = QuizPack("test", "Test", listOf(QuizRound(listOf("Тема"), listOf(QuizCell(0,100,question)))), emptyList(), 0)
        return Fixture(QuizSettings(rounds=1,categories=3,questions=3,specials=true,final=false,pack=pack))
    }

    @Test fun allPlayersStakeAndAnswerPrivately() {
        val f = specialFixture("stakeall")
        f.choose()
        assertEquals("allStake", f.step)
        assertNull(f.party["question"])
        for (id in f.ids) f.send(id,"quizStake","value" to 50)
        assertEquals("allAnswer", f.step)
        assertEquals(listOf("Да","Нет"), f.party["options"])
        f.send("a","quizFinalAnswer","text" to "Да")
        assertEquals(emptyMap<String,String>(), f.party["finalAnswers"])
        f.send("b","quizFinalAnswer","text" to "Нет")
        f.send("c","quizFinalAnswer","text" to "Да")
        assertEquals(50,f.score("a"))
        assertEquals(-50,f.score("b"))
        assertEquals(50,f.score("c"))
        assertEquals("reveal",f.step)
        assertEquals("correct",f.party["soundEvent"])
        f.expire()
        assertEquals("finished",f.step)
    }

    @Test fun noRiskDoublesRewardAndWrongAnswerDoesNotDeduct() {
        val f = specialFixture("norisk")
        val chooser = f.chooser
        f.choose()
        f.send(chooser,"quizAnswer","text" to "Да")
        assertEquals(200,f.score(chooser))
        val wrong = specialFixture("norisk")
        wrong.choose()
        wrong.send(wrong.chooser,"quizAnswer","text" to "Нет")
        assertEquals(0,wrong.score(wrong.chooser))
    }

    @Test fun giftAwardIsTransferredWithoutAnswer() {
        val f = specialFixture("gift")
        val target = f.ids.first { it != f.chooser }
        f.choose()
        f.send(f.chooser,"quizTarget","text" to target)
        assertEquals(100,f.score(target))
        assertEquals("reveal",f.step)
    }

    @Test fun largeBoardPagesPreserveAllQuestionsAndDoNotResetTimer() {
        val cells = (0 until 8).flatMap { theme ->
            (0 until 7).map { question ->
                QuizCell(theme, (question+1)*100, QuizQuestion("Вопрос $theme-$question", listOf("Да")))
            }
        }
        val pack = QuizPack("test", "Large", listOf(QuizRound((0 until 8).map { "Тема $it" }, cells)), emptyList(), 0)
        val f = Fixture(QuizSettings(rounds=1,categories=8,questions=7,final=false,pack=pack))
        assertEquals(4, f.party["boardPages"])
        assertEquals(56, f.party["totalCount"])
        val indexes = mutableSetOf<Int>()
        f.time += 1000
        val remaining = f.fields["remaining"]
        for (page in 0 until 4) {
            f.send(f.chooser,"quizPage","value" to page)
            assertEquals(page,f.party["boardPage"])
            assertEquals(remaining,f.fields["remaining"])
            val visible = (f.party["cells"] as List<*>).map { it as Map<*,*> }
            assertTrue(visible.size<=36)
            assertTrue(visible.groupBy { it["theme"] }.size<=6)
            assertTrue(visible.groupBy { it["theme"] }.values.all { it.size<=6 })
            visible.forEach { assertTrue(indexes.add(it["index"] as Int)) }
        }
        assertEquals(cells.indices.toSet(),indexes)
        assertThrows(IllegalArgumentException::class.java) { f.choose(0) }
        f.choose(55)
        assertEquals("reading",f.step)
        assertEquals(1,f.party["usedCount"])
    }

    @Test fun mediaHasIndependentPlaybackStageBeforeAnswerTimer() {
        val question = QuizQuestion("Видео", listOf("Да"), media=listOf(QuizMediaRef("test","video/mp4")))
        val pack = QuizPack("test","Media",listOf(QuizRound(listOf("Тема"),listOf(QuizCell(0,100,question)))),emptyList(),0)
        val f = Fixture(QuizSettings(rounds=1,categories=1,questions=1,answerSeconds=45,final=false,pack=pack))
        f.choose()
        assertEquals("media",f.step)
        f.time += 60_000
        assertFalse(f.game.tick())
        assertThrows(IllegalStateException::class.java) { f.send("a","quizBuzz") }
        f.send(f.chooser,"quizMediaContinue")
        assertEquals("buzz",f.step)
        assertEquals(30_000L,(f.fields["remaining"] as Number).toLong())
        f.send("a","quizBuzz")
        assertEquals(45_000L,(f.fields["remaining"] as Number).toLong())
    }

    @Test fun checkpointRestoresAnswerOwnershipAndDeadline() {
        val f = Fixture()
        f.choose()
        f.expire()
        f.send("a", "quizBuzz")
        val saved = f.game.saveState()
        val restored = OwnQuizGame.create({ 900L }, Random(43))
        restored.restoreState(saved)
        assertEquals(f.party, restored.presentation().fields["party"])
        assertEquals(f.fields["remaining"], restored.presentation().fields["remaining"])
    }
}
