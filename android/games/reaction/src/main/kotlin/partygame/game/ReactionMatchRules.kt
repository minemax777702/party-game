package partygame.game

fun PartyMatchContext.gameTap(player: String, match: String, currentRound: Int) {
    validate(player, match, currentRound)
    check(mode == PartyMode.REACTION && stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL))
    check(player !in taps) { "Нажатие уже принято" }
    taps[player] = if (stage == PartyStage.WAIT) -1 else (ReactionRules.signalMillis - (deadline - clock())).coerceIn(0, ReactionRules.signalMillis)
    if (stage == PartyStage.SIGNAL && taps.size == players.size) revealReaction()
}

fun PartyMatchContext.revealReaction() {
    ReactionRules.results(players.keys, taps).forEach { (id, result) ->
        award(id, result.points, result.message)
    }
    summary = ReactionRules.summary(players, taps)
    transition(PartyStage.REVEAL)
}

