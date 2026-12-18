package partygame.game

data class QuizAnswer(val option: Int) : PartyCommand

class QuizRegistration(private val quiz: Quiz) : RegisteredGame {
    override val active: Boolean get() = quiz.view().phase != QuizPhase.LOBBY
    override val descriptor = GameDescriptor("QUIZ", "Викторина", 2, 8)
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "configure" to { input -> GameSettings(input.requiredInt("rounds"), input.requiredInt("seconds"),
            "all", input.requiredString("difficulty"), input.requiredBoolean("speedBonus"),
            input.requiredBoolean("streakBonus"), input.requiredBoolean("automatic")) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf("answer" to { QuizAnswer(it.requiredInt("option")) })
    override val session: GameSession<*, *> get() = quiz
    override fun start(players: Map<String, String>) = quiz.start(players.keys)
    override fun configure(settings: PartyGameSettings) = quiz.configure(settings as GameSettings)
    override fun execute(request: PartyCommandRequest) {
        val command = request.command as QuizAnswer
        quiz.answer(request.player, request.round, command.option, request.match)
    }
}
