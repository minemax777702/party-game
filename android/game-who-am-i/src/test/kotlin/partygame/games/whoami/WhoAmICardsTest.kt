package partygame.games.whoami

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class WhoAmICardsTest {
    private val difficulties = listOf("easy", "normal", "hard")

    @Test fun catalogContainsDistinctCardsAndEnoughForFiveFullRounds() {
        val all = WhoAmICards.categories.flatMap { category ->
            difficulties.flatMap { difficulty ->
                val cards = WhoAmICards.catalog(category, difficulty)
                assertTrue("$category/$difficulty", cards.size >= 40)
                assertTrue(cards.all { it.isNotBlank() && it.length <= 60 })
                cards
            }
        }
        assertEquals(1374, all.size)
        assertEquals(all.size, all.map { it.lowercase(java.util.Locale.ROOT).replace('ё', 'е') }.toSet().size)
    }

    @Test fun noRepeatsInFiveRoundsForEveryCategoryAndDifficulty() {
        for (category in WhoAmICards.categories + "all") {
            for (difficulty in difficulties) {
                val used = mutableSetOf<String>()
                val random = Random(42)
                repeat(5) {
                    val cards = WhoAmICards.deal(category, difficulty, 8, random, used)
                    assertEquals(8, cards.toSet().size)
                    assertTrue(cards.none { it in used })
                    used.addAll(cards)
                }
                assertEquals(40, used.size)
            }
        }
    }

    @Test fun exhaustedDeckReusesCardsWithoutDuplicatesWithinRound() {
        val pool = WhoAmICards.catalog("animals", "easy")
        val fresh = pool.take(3)
        val deal = WhoAmICards.deal("animals", "easy", 8, Random(42), pool.drop(3).toSet())
        assertEquals(8, deal.toSet().size)
        assertTrue(deal.containsAll(fresh))
    }
}
