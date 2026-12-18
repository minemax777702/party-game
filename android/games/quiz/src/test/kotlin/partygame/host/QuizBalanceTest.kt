package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class QuizBalanceTest {
    @Test fun exactBankAndBalancedSelection() {
        val bank=QuestionBank.all()
        assertEquals(1000,bank.size)
        assertEquals(1000,bank.map { it.text }.distinct().size)
        assertEquals(10,bank.groupBy { it.category }.size)
        assertTrue(bank.groupBy { it.category }.values.all { it.size==100 })
        for (difficulty in listOf("mixed","easy","medium","hard")) {
            for (rounds in listOf(5,10,15,20,30)) {
                val quiz=Quiz(bank,{ 0L },random=Random(27))
                quiz.configure(GameSettings(rounds=rounds,category="math",difficulty=difficulty))
                quiz.start(setOf("a","b"))
                val first=quiz.checkpoint().selected
                assertEquals(rounds,first.size)
                assertEquals(rounds,first.map { it.text }.distinct().size)
                assertTrue(first.zipWithNext().all { (a,b)->a.category!=b.category })
                val counts=QuestionBank.categories.keys.map { topic -> first.count { it.category==topic } }
                assertTrue(counts.maxOrNull()!!-counts.minOrNull()!!<=1)
                if(difficulty!="mixed") assertTrue(first.all { it.difficulty==difficulty })
                quiz.reset()
                quiz.start(setOf("a","b"))
                assertTrue(quiz.checkpoint().selected.none { next -> first.any { it.text==next.text } })
            }
        }
    }
}
