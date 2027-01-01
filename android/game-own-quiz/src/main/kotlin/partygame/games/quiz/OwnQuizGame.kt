package partygame.games.quiz

import partygame.game.*
import java.io.Serializable
import kotlin.random.Random

data class QuizSettings(
    val rounds: Int = 2,
    val categories: Int = 5,
    val questions: Int = 4,
    val answerSeconds: Int = 20,
    val negative: Boolean = true,
    val specials: Boolean = true,
    val final: Boolean = true
) : PartyGameSettings, Serializable {
    init {
        require(rounds in 1..3 && categories in 3..6 && questions in 3..5)
        require(answerSeconds in setOf(10, 20, 30, 45, 60))
    }
    private companion object { const val serialVersionUID = 1L }
}

private data class QuizCommand(val action: String, val revision: Int, val index: Int = -1,
    val text: String = "") : PartyCommand

internal data class QuizCell(val theme: Int, val cost: Int, val question: QuizQuestion) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

internal data class QuizState(
    var order: List<String> = emptyList(),
    var themeNames: List<String> = emptyList(),
    var cells: List<QuizCell> = emptyList(),
    var used: Set<Int> = emptySet(),
    var chooser: String = "",
    var selected: Int = -1,
    var revision: Int = 0,
    var step: String = "board",
    var respondent: String? = null,
    var excluded: Set<String> = emptySet(),
    var stakes: Map<String, Int> = emptyMap(),
    var submissions: Map<String, String> = emptyMap(),
    var finalResults: Map<String, Int> = emptyMap(),
    var value: Int = 0,
    var part: Int = 0,
    var last: String = "",
    var revealed: String = "",
    var finalQuestion: QuizQuestion? = null,
    var isFinal: Boolean = false
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

private class QuizRules : PartyLifecycle<QuizState, QuizSettings> {
    override val descriptor = GameDescriptor("own-quiz", "Своя игра", 2, 8)
    override fun defaultSettings() = QuizSettings()
    override fun decodeSettings(settings: PartyGameSettings) = settings as? QuizSettings ?: error("Недопустимые настройки")
    override fun createState(random: Random) = QuizState()
    override fun copyState(state: QuizState) = state.copy(
        order = state.order.toList(), themeNames = state.themeNames.toList(), cells = state.cells.toList(),
        used = LinkedHashSet(state.used), excluded = LinkedHashSet(state.excluded),
        stakes = LinkedHashMap(state.stakes), submissions = LinkedHashMap(state.submissions),
        finalResults = LinkedHashMap(state.finalResults)
    )
    override fun restoreState(state: Serializable) = copyState(state as QuizState)
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "quizSettings" to { p -> QuizSettings(p.requiredInt("rounds"), p.requiredInt("categories"),
            p.requiredInt("questions"), p.requiredInt("answerSeconds"), p.requiredBoolean("negative"),
            p.requiredBoolean("specials"), p.requiredBoolean("final")) }
    )
    override fun lobbyFields(settings: QuizSettings) = mapOf("quizSettings" to mapOf(
        "rounds" to settings.rounds, "categories" to settings.categories, "questions" to settings.questions,
        "answerSeconds" to settings.answerSeconds, "negative" to settings.negative,
        "specials" to settings.specials, "final" to settings.final
    ))
    override val commands: Map<String, CommandDecoder> = listOf("quizSelect", "quizBuzz", "quizAnswer",
        "quizTarget", "quizStake", "quizFinalAnswer", "quizContinue", "quizPass").associateWith { action ->
        { p: CommandPayload ->
            QuizCommand(action, p.requiredInt("revision"),
                if (action in setOf("quizSelect", "quizStake")) p.requiredInt("value") else -1,
                if (action in setOf("quizAnswer", "quizTarget", "quizFinalAnswer"))
                    p.requiredString("text").also { require(it.length in 1..200 && it.none(Char::isISOControl)) } else "")
        }
    }

    private fun stage(c: PartyMatchContext<QuizState, QuizSettings>, step: String, seconds: Int) {
        c.state.step = step
        c.state.revision++
        c.transition(MatchPhase.PLAYING, seconds * 1000L)
    }

    override fun open(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        if (s.order.isEmpty()) s.order = c.players.keys.shuffled(c.random)
        if (s.chooser !in c.players) s.chooser = s.order.first()
        s.isFinal = false
        val themes = QuizQuestions.themes.take(c.settings.categories)
        s.themeNames = themes.map { it.name }
        val cells = themes.flatMapIndexed { theme, data ->
            data.questions.drop((c.round - 1) * 5).take(c.settings.questions).mapIndexed { index, question ->
                QuizCell(theme, (index + 1) * c.round * 100, question)
            }
        }.toMutableList()
        if (c.settings.specials) {
            val indexes = cells.indices.shuffled(c.random)
            val types = listOf("auction", "cat", "allin", "blitz")
            types.forEachIndexed { index, kind ->
                val position = indexes[index]
                val cell = cells[position]
                val question = if (kind == "blitz") QuizQuestion("Блиц: три ответа подряд", emptyList(), kind,
                    listOf(
                        QuizQuestion("Сколько минут в одном часе?", listOf("60", "шестьдесят")),
                        QuizQuestion("Какой день недели следует за пятницей?", listOf("Суббота")),
                        QuizQuestion("Сколько сторон у шестиугольника?", listOf("6", "шесть"))
                    )) else cell.question.copy(kind = kind)
                cells[position] = cell.copy(question = question)
            }
        }
        s.cells = cells
        s.used = emptySet()
        s.selected = -1
        s.respondent = null
        s.excluded = emptySet()
        s.stakes = emptyMap()
        s.submissions = emptyMap()
        s.finalResults = emptyMap()
        s.last = ""
        s.revealed = ""
        stage(c, "board", 30)
    }

    private fun question(s: QuizState): QuizQuestion = if (s.isFinal) checkNotNull(s.finalQuestion)
        else s.cells[s.selected].question
    private fun activeQuestion(s: QuizState): QuizQuestion {
        val q = question(s)
        return if (q.kind == "blitz") q.parts[s.part] else q
    }
    private fun correct(question: QuizQuestion, answer: String): Boolean {
        val normalized = normalizeAnswer(answer)
        return normalized.isNotEmpty() && question.answers.any { normalizeAnswer(it) == normalized }
    }
    private fun award(c: PartyMatchContext<QuizState, QuizSettings>, id: String, amount: Int) {
        val points = if (c.settings.negative) amount else amount.coerceAtLeast(-c.scores.getValue(id).coerceAtLeast(0))
        c.award(id, points, if (points >= 0) "+$points" else "$points")
    }
    private fun maxStake(c: PartyMatchContext<QuizState, QuizSettings>, player: String): Int =
        if (c.state.isFinal) c.scores.getValue(player).coerceAtLeast(0)
        else maxOf(c.state.value, c.scores.getValue(player))
    private fun eligibleFinal(c: PartyMatchContext<QuizState, QuizSettings>) =
        c.state.order.filter { c.scores.getValue(it) > 0 }

    private fun select(c: PartyMatchContext<QuizState, QuizSettings>, index: Int) {
        val s = c.state
        require(index in s.cells.indices && index !in s.used) { "Вопрос недоступен" }
        s.selected = index
        s.used = s.used + index
        s.value = s.cells[index].cost
        s.excluded = emptySet()
        s.respondent = null
        s.part = 0
        s.stakes = emptyMap()
        s.submissions = emptyMap()
        s.last = ""
        s.revealed = ""
        when (question(s).kind) {
            "auction" -> stage(c, "auction", 20)
            "cat" -> stage(c, "cat", 20)
            "allin" -> {
                s.respondent = s.chooser
                s.value = c.scores.getValue(s.chooser).coerceAtLeast(s.value)
                stage(c, "answer", c.settings.answerSeconds)
            }
            else -> stage(c, "reading", 3)
        }
    }

    private fun startAnswer(c: PartyMatchContext<QuizState, QuizSettings>, player: String) {
        c.state.respondent = player
        stage(c, "answer", c.settings.answerSeconds)
    }

    private fun finishAuction(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        val ranked = s.order.sortedWith(compareByDescending<String> { s.stakes[it] ?: 0 }
            .thenBy { if (it == s.chooser) 0 else 1 }.thenBy { s.order.indexOf(it) })
        val winner = ranked.first()
        s.value = maxOf(s.value, s.stakes[winner] ?: 0)
        s.stakes = emptyMap()
        startAnswer(c, winner)
    }

    private fun reveal(c: PartyMatchContext<QuizState, QuizSettings>, text: String) {
        val s = c.state
        s.last = text
        s.revealed = if (question(s).kind == "blitz")
            question(s).parts.joinToString(" · ") { it.answers.first() } else question(s).answers.first()
        stage(c, "reveal", 7)
    }

    private fun answer(c: PartyMatchContext<QuizState, QuizSettings>, text: String) {
        val s = c.state
        val player = checkNotNull(s.respondent)
        val q = question(s)
        val right = correct(activeQuestion(s), text)
        if (right && q.kind == "blitz" && s.part + 1 < q.parts.size) {
            s.part++
            stage(c, "answer", c.settings.answerSeconds)
            return
        }
        if (right) {
            award(c, player, s.value)
            s.chooser = player
            reveal(c, "Верно! +${s.value}")
        } else {
            award(c, player, -s.value)
            s.excluded = s.excluded + player
            s.last = "Неверно"
            s.respondent = null
            s.part = 0
            if (q.kind in setOf("auction", "cat", "allin") || s.excluded.size == s.order.size)
                reveal(c, "Правильного ответа нет")
            else stage(c, "buzz", 12)
        }
    }

    private fun advance(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        if (s.isFinal) {
            s.step = "finished"
            s.revision++
            c.transition(MatchPhase.RESULTS)
        } else if (s.used.size < s.cells.size) {
            s.selected = -1
            s.respondent = null
            s.last = ""
            s.revealed = ""
            stage(c, "board", 30)
        } else if (c.round < c.settings.rounds) {
            c.round++
            open(c)
        } else if (c.settings.final && eligibleFinal(c).isNotEmpty()) {
            c.round++
            s.isFinal = true
            s.selected = -1
            s.respondent = null
            s.finalQuestion = QuizQuestions.finalQuestions.random(c.random)
            s.stakes = emptyMap()
            s.submissions = emptyMap()
            s.finalResults = emptyMap()
            s.last = ""
            s.revealed = ""
            stage(c, "finalStake", 30)
        } else {
            s.step = "finished"
            s.revision++
            c.transition(MatchPhase.RESULTS)
        }
    }

    private fun finalAnswers(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        eligibleFinal(c).forEach { player -> if (player !in s.stakes) s.stakes = s.stakes + (player to 0) }
        stage(c, "finalAnswer", c.settings.answerSeconds)
    }

    private fun finishFinal(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        s.finalResults = s.stakes.mapValues { (player, stake) ->
            if (correct(question(s), s.submissions[player].orEmpty())) stake else -stake
        }
        s.finalResults.forEach { (player, points) -> award(c, player, points) }
        reveal(c, "Финальный раунд завершён")
    }

    override fun execute(c: PartyMatchContext<QuizState, QuizSettings>, request: PartyCommandRequest) {
        c.validate(request.player, request.match, request.round)
        val s = c.state
        val command = request.command as QuizCommand
        val player = request.player
        check(c.phase == MatchPhase.PLAYING && command.revision == s.revision) { "Состояние игры изменилось" }
        when (command.action) {
            "quizSelect" -> {
                check(s.step == "board" && player == s.chooser)
                select(c, command.index)
            }
            "quizBuzz" -> {
                check(s.step == "buzz" && player !in s.excluded) { "Право ответа уже получено" }
                startAnswer(c, player)
            }
            "quizAnswer", "quizPass" -> {
                check(s.step == "answer" && player == s.respondent)
                answer(c, if (command.action == "quizPass") "" else command.text)
            }
            "quizTarget" -> {
                check(s.step == "cat" && player == s.chooser && command.text in s.order && command.text != player)
                startAnswer(c, command.text)
            }
            "quizStake" -> {
                check(s.step in setOf("auction", "finalStake") && player !in s.stakes)
                check(!s.isFinal || player in eligibleFinal(c))
                val minimum = if (s.isFinal) 0 else s.value
                require(command.index == 0 || command.index in minimum..maxStake(c, player)) { "Недопустимая ставка" }
                s.stakes = s.stakes + (player to command.index)
                if (s.step == "auction" && s.stakes.size == s.order.size) finishAuction(c)
                else if (s.step == "finalStake" && s.stakes.size == eligibleFinal(c).size) finalAnswers(c)
            }
            "quizFinalAnswer" -> {
                check(s.step == "finalAnswer" && player in s.stakes && player !in s.submissions)
                s.submissions = s.submissions + (player to command.text)
                if (s.submissions.size == s.stakes.size) finishFinal(c)
            }
            "quizContinue" -> {
                check(s.step == "reveal" && player == s.chooser)
                advance(c)
            }
        }
    }

    override fun canPause(c: PartyMatchContext<QuizState, QuizSettings>) = c.phase == MatchPhase.PLAYING
    override fun skip(c: PartyMatchContext<QuizState, QuizSettings>) {
        check(c.phase == MatchPhase.PLAYING)
        tick(c)
    }
    override fun tick(c: PartyMatchContext<QuizState, QuizSettings>): Boolean {
        val s = c.state
        when (s.step) {
            "board" -> select(c, s.cells.indices.first { it !in s.used })
            "reading" -> stage(c, "buzz", 12)
            "buzz" -> reveal(c, "Время истекло")
            "answer" -> answer(c, "")
            "auction" -> finishAuction(c)
            "cat" -> startAnswer(c, s.order.first { it != s.chooser })
            "finalStake" -> finalAnswers(c)
            "finalAnswer" -> finishFinal(c)
            "reveal" -> advance(c)
            else -> return false
        }
        return true
    }

    override fun publicState(c: PartyMatchContext<QuizState, QuizSettings>): MatchPublicState {
        val s = c.state
        val reveal = s.step in setOf("reveal", "finished")
        val showQuestion = s.step in setOf("reading", "buzz", "answer", "finalAnswer", "reveal")
        val submitted = when (s.step) {
            "auction", "finalStake" -> s.stakes.keys
            "finalAnswer" -> s.submissions.keys
            else -> emptySet()
        }
        val data = linkedMapOf<String, Any?>(
            "step" to s.step, "revision" to s.revision, "chooser" to s.chooser,
            "themes" to s.themeNames, "cells" to s.cells.mapIndexed { index, cell ->
                mapOf("index" to index, "theme" to cell.theme, "cost" to cell.cost, "used" to (index in s.used))
            }, "selected" to s.selected, "respondent" to s.respondent, "excluded" to s.excluded.toList(),
            "kind" to if (s.selected >= 0 || s.isFinal) question(s).kind else null,
            "value" to s.value, "part" to s.part + 1, "final" to s.isFinal,
            "rounds" to c.settings.rounds + if (c.settings.final) 1 else 0,
            "question" to if (showQuestion) activeQuestion(s).prompt else null,
            "answer" to if (reveal) s.revealed else null, "last" to s.last,
            "submitted" to submitted.toList(),
            "eligible" to if (s.isFinal) (if (s.step == "finalStake") eligibleFinal(c) else s.stakes.keys.toList()) else s.order,
            "maxStakes" to if (s.step in setOf("auction", "finalStake")) s.order.associateWith { maxStake(c, it) } else emptyMap<String, Int>(),
            "finalResults" to if (reveal && s.isFinal) s.finalResults else emptyMap<String, Int>(),
            "finalAnswers" to if (reveal && s.isFinal) s.submissions else emptyMap<String, String>()
        )
        return MatchPublicState("QUIZ_PLAY", "Своя игра", submitted,
            c.phase == MatchPhase.PLAYING, data)
    }
}

object OwnQuizGame {
    fun create(clock: () -> Long, random: Random = Random.Default): RegisteredGame {
        val match = PartyMatch(QuizRules(), clock, random)
        return object : RegisteredGame by match {
            override fun presentation(): GamePresentation {
                val view = match.presentation()
                val settings = match.lobbyFields().getValue("quizSettings") as Map<*, *>
                val rounds = (settings["rounds"] as Int) + if (settings["final"] == true) 1 else 0
                return view.copy(fields = view.fields + ("total" to rounds))
            }
        }
    }
}
