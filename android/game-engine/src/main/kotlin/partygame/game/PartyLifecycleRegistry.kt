package partygame.game

internal object PartyLifecycleRegistry {
    private val games = mapOf(
        PartyMode.REACTION to ReactionLifecycle,
        PartyMode.WORD_DUEL to WordDuelLifecycle,
        PartyMode.BATTLESHIP to BattleshipLifecycle
    )

    fun get(mode: PartyMode): PartyLifecycle =
        requireNotNull(games[mode]) { "Игра недоступна" }
}
