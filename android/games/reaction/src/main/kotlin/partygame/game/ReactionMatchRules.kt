package partygame.game

internal fun PartyMatchContext<ReactionState, EmptyPartyGameSettings>.gameTap(player: String, match: String, currentRound: Int) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING)
    check(player !in state.taps) { "Нажатие уже принято" }
    state.taps[player] = if (state.stage == ReactionStage.WAIT) -1 else
        (ReactionRules.signalMillis - (deadline - clock())).coerceIn(0, ReactionRules.signalMillis)
    if (state.stage == ReactionStage.SIGNAL && state.taps.size == players.size) revealReaction()
}

internal fun PartyMatchContext<ReactionState, EmptyPartyGameSettings>.revealReaction() {
    ReactionRules.results(players.keys, state.taps).forEach { (id, result) ->
        award(id, result.points, result.message)
    }
    summary = ReactionRules.summary(players, state.taps)
    transition(MatchPhase.REVEAL)
}
