package partygame.games.whoami

import java.io.Serializable
import kotlin.random.Random

internal data class DuelTask(val prompt: String, val options: List<String>, val answer: Int) : Serializable {
    fun publicFields() = mapOf("prompt" to prompt, "options" to options)
}

internal data class WhoDuel(
    val attacker: String,
    val defender: String,
    val ability: String,
    val kind: String,
    val tasks: List<DuelTask>,
    val remaining: Long,
    val progress: MutableMap<String, Int> = linkedMapOf(attacker to 0, defender to 0),
    val scores: MutableMap<String, Int> = linkedMapOf(attacker to 0, defender to 0),
    var defense: String = "",
    var retryUsed: Boolean = false
) : Serializable {
    fun deepCopy() = copy(progress = LinkedHashMap(progress), scores = LinkedHashMap(scores))
    fun publicFields(): Map<String, Any?> = mapOf(
        "attacker" to attacker, "defender" to defender, "ability" to ability, "kind" to kind,
        "progress" to progress.toMap(), "scores" to scores.toMap(), "total" to tasks.size,
        "defense" to defense,
        "tasks" to progress.mapValues { (_, index) -> tasks.getOrNull(index)?.publicFields() }
    )
}

internal data class WhoExtras(
    val coins: MutableMap<String, Int> = linkedMapOf(),
    val yesCounts: MutableMap<String, Int> = linkedMapOf(),
    val attacks: MutableMap<String, Int> = linkedMapOf(),
    val protection: MutableMap<String, Int> = linkedMapOf(),
    val replacementVotes: MutableSet<String> = linkedSetOf(),
    val replacedByVote: MutableSet<String> = linkedSetOf(),
    val changedCards: MutableSet<String> = linkedSetOf(),
    var privateVersion: Int = 0,
    var attackedThisTurn: Boolean = false,
    var duel: WhoDuel? = null,
    var outcome: Map<String, String>? = null
) : Serializable {
    fun deepCopy() = copy(
        coins = LinkedHashMap(coins), yesCounts = LinkedHashMap(yesCounts),
        attacks = LinkedHashMap(attacks), protection = LinkedHashMap(protection),
        replacementVotes = LinkedHashSet(replacementVotes), replacedByVote = LinkedHashSet(replacedByVote),
        changedCards = LinkedHashSet(changedCards), duel = duel?.deepCopy()
    )

    fun credit(player: String, amount: Int) {
        coins[player] = ((coins[player] ?: 0) + amount).coerceIn(0, 100)
    }

    fun spend(player: String, amount: Int) {
        check((coins[player] ?: 0) >= amount) { "Недостаточно монет" }
        credit(player, -amount)
    }

    fun transfer(from: String, to: String, amount: Int) {
        val actual = minOf(amount, coins[from] ?: 0, 100 - (coins[to] ?: 0))
        credit(from, -actual)
        credit(to, actual)
    }

    fun rewardYes(player: String) {
        val count = yesCounts[player] ?: 0
        yesCounts[player] = count + 1
        credit(player, if (count < 3) 10 else 5)
    }
}

internal object WhoDuelTasks {
    const val seconds = 60
    const val count = 6
    fun create(random: Random): Pair<String, List<DuelTask>> {
        val kind = listOf("math", "odd", "compare").random(random)
        return kind to List(count) {
            when (kind) {
                "math" -> {
                    val a = random.nextInt(2, 20)
                    val b = random.nextInt(2, 13)
                    val answer = a + b
                    val values = listOf(answer, answer - 2, answer + 1, answer + 3).shuffled(random)
                    DuelTask("$a + $b = ?", values.map(Int::toString), values.indexOf(answer))
                }
                "odd" -> {
                    val symbols = listOf("●", "■", "▲", "◆", "★").shuffled(random)
                    val index = random.nextInt(4)
                    DuelTask("Найди отличающийся символ", List(4) { if (it == index) symbols[1] else symbols[0] }, index)
                }
                else -> {
                    val values = (10..99).shuffled(random).take(4)
                    DuelTask("Выбери самое большое число", values.map(Int::toString), values.indexOf(values.maxOrNull()))
                }
            }
        }
    }
}
