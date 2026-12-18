package partygame.game

object WordDuelLifecycle : PartyLifecycle {
    override fun deck(context: PartyMatchContext, rounds: Int): List<Int> =
        DuelContent.wordDeck.shuffled(context.random).take(rounds)

    override fun open(context: PartyMatchContext) = with(context) {
        transition(PartyStage.WORDS, wordSeconds * 1000L)
    }

    override fun tick(context: PartyMatchContext): Boolean = with(context) {
        when (stage) {
            PartyStage.WORDS -> beginWordReview()
            PartyStage.WORD_REVIEW -> revealWords()
            else -> return false
        }
        true
    }
}
