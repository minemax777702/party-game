package partygame.game

import java.io.Serializable

data class QuizAnswer(val option: Int) : PartyCommand

class QuizRegistration(private val quiz: Quiz) : RegisteredGame {
    private val counts by lazy { listOf("mixed", "easy", "medium", "hard").associateWith { quiz.available(GameSettings(difficulty = it)) } }
    override fun tick(): Boolean = quiz.tick()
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

    override fun saveState(): Serializable = quiz.checkpoint()
    override fun restoreState(saved: Serializable) = quiz.restore(saved as QuizCheckpoint)

    override fun lobbyFields(): Map<String, Any?> {
        val settings = quiz.view().settings
        return mapOf("settings" to mapOf("rounds" to settings.rounds, "seconds" to settings.seconds,
            "difficulty" to settings.difficulty, "speedBonus" to settings.speedBonus,
            "streakBonus" to settings.streakBonus, "automatic" to settings.automatic),
            "categories" to QuestionBank.categories, "counts" to counts,
            "category" to null, "explanation" to null, "question" to null,
            "options" to emptyList<String>(), "correct" to null)
    }

    override fun presentation(): GamePresentation {
        val game = quiz.view()
        val fields = mapOf("phase" to game.phase.name, "gameId" to game.gameId, "round" to game.round,
            "total" to game.total, "paused" to game.paused, "remaining" to game.remainingMillis,
            "category" to game.category, "explanation" to game.explanation,
            "question" to game.question, "options" to game.options, "correct" to game.correct)
        val players = game.stats.mapValues { (id, stat) ->
            val result = game.results[id]
            val values = linkedMapOf<String, Any?>("participating" to true,
                "score" to if (game.phase == QuizPhase.QUESTION) null else game.scores[id] ?: 0,
                "answered" to (id in game.answered))
            if (game.phase in listOf(QuizPhase.REVEAL, QuizPhase.RESULTS)) {
                values["correctCount"] = stat.correct
                values["bestStreak"] = stat.bestStreak
                values["fastest"] = stat.fastest
                values["result"] = result?.let { mapOf("option" to it.option, "correct" to it.correct,
                    "points" to it.points, "millis" to it.millis) }
            }
            values
        }
        return GamePresentation(fields, players, if (game.phase == QuizPhase.QUESTION) null else 0)
    }
}
