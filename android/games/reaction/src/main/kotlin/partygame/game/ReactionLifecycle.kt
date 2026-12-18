package partygame.game

object ReactionLifecycle : PartyLifecycle {
    override fun open(context: PartyMatchContext) = with(context) {
        transition(PartyStage.WAIT, random.nextLong(2500, 6501))
    }

    override fun tick(context: PartyMatchContext): Boolean = with(context) {
        when (stage) {
            PartyStage.WAIT -> {
                stage = PartyStage.SIGNAL
                deadline += ReactionRules.signalMillis
                if (taps.size == players.size) revealReaction()
            }
            PartyStage.SIGNAL -> revealReaction()
            else -> return false
        }
        true
    }
}
