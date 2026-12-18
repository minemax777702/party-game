package partygame.game

object WordDuelLifecycle : PartyLifecycle {
    override val privateUpdateActions: Set<String> = setOf("word", "doneWords", "confirmWords")
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "configureWordDuel" to { WordDuelSettings(it.requiredInt("seconds")) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf(
        "word" to { SubmitWord(it.requiredString("text")) },
        "doneWords" to { FinishWords },
        "confirmWords" to { payload ->
            ConfirmWords(payload.requiredList("excluded").map { it as? String ?: error("Недопустимое слово") })
        }
    )

    override fun recoveryPolicy(context: PartyMatchContext): PartyRecoveryPolicy =
        if (canPause(context)) PartyRecoveryPolicy.PAUSE
        else PartyRecoveryPolicy.KEEP_STATE

    override fun canPause(context: PartyMatchContext): Boolean =
        context.stage in listOf(PartyStage.WORDS, PartyStage.WORD_REVIEW)

    override fun skip(context: PartyMatchContext) {
        check(context.stage == PartyStage.WORDS) { "Пропуск недоступен" }
        context.beginWordReview()
    }

    override fun execute(context: PartyMatchContext, request: PartyCommandRequest) {
        with(context) {
            when (val command = request.command) {
                is SubmitWord -> gameWord(request.player, request.match, request.round, command.input)
                is ConfirmWords -> gameConfirmWords(request.player, request.match, request.round, command.excluded)
                FinishWords -> gameDoneWords(request.player, request.match, request.round)
                else -> error("Команда недоступна для текущей игры")
            }
        }
    }

    override fun defaultSettings(): PartyGameSettings = WordDuelSettings()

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

    override fun publicState(context: PartyMatchContext) = with(context) {
        PartyPublicState(
            prompt = "Составляйте слова из букв",
            submitted = when (stage) {
                PartyStage.WORDS -> votes.keys.toSet()
                PartyStage.WORD_REVIEW -> players.keys.filter(context::reviewComplete).toSet()
                else -> emptySet()
            },
            letters = DuelContent.words[deck[round - 1]].first
        )
    }

    override fun privateState(context: PartyMatchContext, player: String) = with(context) {
        val words = submittedWords(player)
        PartyPrivate(
            words = words.filter { reviewStatus(player, it) != "rejected" },
            pendingWords = words.filter { reviewStatus(player, it) == "rejected" }.map { WordReview(it, "rejected") },
            reviewWords = if (stage == PartyStage.WORD_REVIEW) players.keys.filter { it != player }
                .flatMap { owner -> submittedWords(owner).map { WordReview(it, reviewStatus(owner, it), knownWord(it)) } }
                else emptyList()
        )
    }
}
