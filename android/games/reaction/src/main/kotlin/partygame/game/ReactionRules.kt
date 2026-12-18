package partygame.game

internal object ReactionRules {
    const val signalMillis = 5000L

    fun results(players: Set<String>, taps: Map<String, Long>): Map<String, PartyRoundResult> {
        val valid = taps.filterValues { it >= 0 }.entries.sortedWith(compareBy({ it.value }, { it.key }))
        val awards = listOf(100, 60, 30)
        return players.associateWith { id ->
            val value = taps[id]
            val points = when {
                value == null -> 0
                value < 0 -> -50
                else -> awards.getOrElse(valid.indexOfFirst { it.key == id }.coerceAtLeast(0)) { 0 }
            }
            PartyRoundResult(points, when {
                value == null -> "Без нажатия"
                value < 0 -> "Фальстарт"
                else -> "${value} мс"
            })
        }
    }

    fun summary(players: Map<String, String>, taps: Map<String, Long>): String =
        taps.filterValues { it >= 0 }.entries.sortedWith(compareBy({ it.value }, { it.key }))
            .firstOrNull()?.let { "Первый: ${players[it.key]} · ${it.value} мс" } ?: "Нет правильных нажатий"
}
