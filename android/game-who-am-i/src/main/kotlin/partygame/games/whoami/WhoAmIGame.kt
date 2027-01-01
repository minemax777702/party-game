package partygame.games.whoami

import partygame.game.*
import java.io.Serializable
import kotlin.random.Random

data class WhoAmISettings(
    val category: String = "all",
    val difficulty: String = "normal",
    val assignment: String = "automatic",
    val turnSeconds: Int = 60,
    val questions: Int = 0,
    val finish: String = "full",
    val rounds: Int = 1
) : PartyGameSettings, Serializable {
    init {
        require(category == "all" || category in WhoAmICards.categories)
        require(difficulty in setOf("easy", "normal", "hard"))
        require(assignment in setOf("automatic", "players"))
        require(turnSeconds in setOf(0, 30, 60, 90))
        require(questions in setOf(0, 1, 3))
        require(finish in setOf("quick", "classic", "full"))
        require(rounds in 1..5)
    }
    private companion object { const val serialVersionUID = 1L }
}

private data class Assign(val card: String) : PartyCommand
private data class Begin(val revision: Int, val guess: Boolean) : PartyCommand
private data class Vote(val revision: Int, val answer: String) : PartyCommand
private data class Pass(val revision: Int) : PartyCommand

internal data class WhoAmIState(
    var order: List<String> = emptyList(),
    val cards: MutableMap<String, String> = linkedMapOf(),
    val usedCards: MutableSet<String> = linkedSetOf(),
    val assigned: MutableSet<String> = linkedSetOf(),
    val places: MutableList<String> = arrayListOf(),
    val votes: MutableMap<String, String> = linkedMapOf(),
    var current: Int = 0,
    var revision: Int = 0,
    var step: String = "assign",
    var questionsAsked: Int = 0,
    var totalQuestions: MutableMap<String, Int> = linkedMapOf(),
    var turnRemaining: Long = 0,
    var last: String = ""
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

private class WhoAmIRules : PartyLifecycle<WhoAmIState, WhoAmISettings> {
    override val descriptor = GameDescriptor("who-am-i", "Кто я?", 2, 8)
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "whoSettings" to { p -> WhoAmISettings(p.requiredString("category"), p.requiredString("difficulty"),
            p.requiredString("assignment"), p.requiredInt("turnSeconds"), p.requiredInt("questions"),
            p.requiredString("finish"), p.requiredInt("rounds")) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf(
        "whoAssign" to { Assign(it.requiredString("card").also { card -> require(card.trim().length in 1..60 && card.none(Char::isISOControl)) }) },
        "whoQuestion" to { Begin(it.requiredInt("revision"), false) },
        "whoGuess" to { Begin(it.requiredInt("revision"), true) },
        "whoVote" to { Vote(it.requiredInt("revision"), it.requiredString("answer").also { answer -> require(answer in setOf("yes", "no", "unknown")) }) },
        "whoPass" to { Pass(it.requiredInt("revision")) }
    )
    override fun defaultSettings() = WhoAmISettings()
    override fun decodeSettings(settings: PartyGameSettings) = settings as? WhoAmISettings ?: error("Недопустимые настройки")
    override fun createState(random: Random) = WhoAmIState()
    override fun copyState(state: WhoAmIState) = state.copy(
        order = state.order.toList(), cards = LinkedHashMap(state.cards), usedCards = LinkedHashSet(state.usedCards),
        assigned = LinkedHashSet(state.assigned), places = ArrayList(state.places), votes = LinkedHashMap(state.votes),
        totalQuestions = LinkedHashMap(state.totalQuestions)
    )
    override fun restoreState(state: Serializable) = copyState(state as WhoAmIState)
    override fun lobbyFields(settings: WhoAmISettings) = mapOf("whoSettings" to mapOf(
        "category" to settings.category, "difficulty" to settings.difficulty, "assignment" to settings.assignment,
        "turnSeconds" to settings.turnSeconds, "questions" to settings.questions, "finish" to settings.finish,
        "rounds" to settings.rounds
    ))

    override fun open(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        val order = context.players.keys.toList().shuffled(context.random)
        s.order = order
        s.cards.clear()
        s.assigned.clear()
        s.places.clear()
        s.votes.clear()
        s.totalQuestions = LinkedHashMap(order.associateWith { 0 })
        s.current = 0
        s.questionsAsked = 0
        s.last = ""
        s.revision++
        val cards = WhoAmICards.deal(context.settings.category, context.settings.difficulty, order.size, context.random, s.usedCards)
        order.forEachIndexed { index, player -> s.cards[player] = cards[index] }
        if (context.settings.assignment == "players") {
            s.step = "assign"
            context.transition(MatchPhase.PLAYING, 60_000)
        } else startPlaying(context)
    }

    private fun target(s: WhoAmIState, player: String): String = s.order[(s.order.indexOf(player) + 1) % s.order.size]
    private fun current(s: WhoAmIState) = s.order[s.current]
    private fun beginTurn(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        s.step = "ask"
        s.revision++
        s.votes.clear()
        s.questionsAsked = 0
        s.turnRemaining = context.settings.turnSeconds * 1000L
        context.transition(MatchPhase.PLAYING, if (s.turnRemaining > 0) s.turnRemaining else 0)
    }
    private fun startPlaying(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        context.state.usedCards.addAll(context.state.cards.values)
        beginTurn(context)
    }
    private fun nextTurn(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        repeat(s.order.size) {
            s.current = (s.current + 1) % s.order.size
            if (current(s) !in s.places) {
                beginTurn(context)
                return
            }
        }
        finishRound(context)
    }
    private fun finishRound(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        s.step = "finished"
        s.revision++
        s.votes.clear()
        context.summary = if (s.places.isEmpty()) "Раунд завершён" else "Первое место: " + context.players.getValue(s.places.first())
        context.transition(if (context.round >= context.settings.rounds) MatchPhase.RESULTS else MatchPhase.REVEAL)
    }

    private fun resolveVote(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        val player = current(s)
        val guess = s.step == "guess"
        val yes = s.votes.values.count { it == "yes" }
        val no = s.votes.values.count { it == "no" }
        val answer = when {
            yes * 2 > s.votes.size -> "yes"
            no * 2 > s.votes.size -> "no"
            else -> "unknown"
        }
        if (guess && answer == "yes") {
            s.places.add(player)
            val place = s.places.size
            context.award(player, (s.order.size - place + 1) * 100, "Угадал · место $place")
            s.last = "${context.players.getValue(player)} — угадал!"
            val finished = when (context.settings.finish) {
                "quick" -> true
                "classic" -> s.places.size >= s.order.size - 1
                else -> s.places.size == s.order.size
            }
            if (finished) finishRound(context) else nextTurn(context)
            return
        }
        if (guess) {
            s.last = if (answer == "no") "Неверная догадка" else "Догадка не подтверждена"
            nextTurn(context)
            return
        }
        s.last = when (answer) { "yes" -> "Да"; "no" -> "Нет"; else -> "Не знаю / нет большинства" }
        val limit = context.settings.questions
        if (answer == "no" || (limit > 0 && s.questionsAsked >= limit) ||
            (context.settings.turnSeconds > 0 && s.turnRemaining <= 0)) {
            nextTurn(context)
        } else {
            s.step = "ask"
            s.revision++
            s.votes.clear()
            context.transition(MatchPhase.PLAYING, s.turnRemaining)
        }
    }

    override fun execute(context: PartyMatchContext<WhoAmIState, WhoAmISettings>, request: PartyCommandRequest) {
        context.validate(request.player, request.match, request.round)
        check(context.phase == MatchPhase.PLAYING)
        val s = context.state
        when (val command = request.command) {
            is Assign -> {
                check(s.step == "assign" && request.player !in s.assigned)
                val card = command.card.trim()
                val recipient = target(s, request.player)
                require(s.cards.none { (id, value) -> id != recipient && value.equals(card, ignoreCase = true) }) { "Этот персонаж уже выбран" }
                s.cards[recipient] = card
                s.assigned.add(request.player)
                if (s.assigned.size == s.order.size) startPlaying(context)
            }
            is Begin -> {
                check(command.revision == s.revision && s.step == "ask" && request.player == current(s)) { "Сейчас другой ход" }
                s.turnRemaining = if (context.settings.turnSeconds > 0) (context.deadline - context.clock()).coerceAtLeast(0) else 0
                if (!command.guess) {
                    s.questionsAsked++
                    s.totalQuestions[request.player] = s.totalQuestions.getValue(request.player) + 1
                }
                s.step = if (command.guess) "guess" else "vote"
                s.revision++
                s.votes.clear()
                context.transition(MatchPhase.PLAYING, 20_000)
            }
            is Vote -> {
                check(command.revision == s.revision && s.step in setOf("vote", "guess") && request.player != current(s)) { "Голосование недоступно" }
                check(request.player !in s.votes) { "Голос уже принят" }
                s.votes[request.player] = command.answer
                if (s.votes.size == s.order.size - 1) resolveVote(context)
            }
            is Pass -> {
                check(command.revision == s.revision && s.step == "ask" && request.player == current(s))
                s.last = "Ход передан"
                nextTurn(context)
            }
            else -> error("Неизвестная команда игры")
        }
    }
    override fun canPause(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) =
        context.phase == MatchPhase.PLAYING && (context.state.step != "ask" || context.settings.turnSeconds > 0)
    override fun skip(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        check(context.phase == MatchPhase.PLAYING)
        if (context.state.step == "assign") startPlaying(context)
        else { context.state.last = "Ход пропущен"; nextTurn(context) }
    }
    override fun tick(context: PartyMatchContext<WhoAmIState, WhoAmISettings>): Boolean {
        when (context.state.step) {
            "assign" -> startPlaying(context)
            "ask" -> {
                if (context.settings.turnSeconds == 0) return false
                context.state.last = "Время хода истекло"
                nextTurn(context)
            }
            "vote", "guess" -> {
                if (context.state.votes.isEmpty()) {
                    context.state.last = "Нет ответов — ход передан"
                    nextTurn(context)
                } else resolveVote(context)
            }
            else -> return false
        }
        return true
    }

    override fun publicState(context: PartyMatchContext<WhoAmIState, WhoAmISettings>): MatchPublicState {
        val s = context.state
        val done = context.phase != MatchPhase.PLAYING
        val assignment = s.step == "assign"
        val timed = !done && (s.step != "ask" || context.settings.turnSeconds > 0)
        val data = linkedMapOf<String, Any?>(
            "step" to s.step, "revision" to s.revision, "current" to if (done || assignment) null else current(s),
            "order" to s.order, "places" to s.places.toList(), "votes" to s.votes.keys.toList(),
            "assigned" to s.assigned.toList(), "questionsAsked" to s.questionsAsked, "questionCounts" to s.totalQuestions.toMap(),
            "last" to s.last, "rounds" to context.settings.rounds,
            "duration" to when (s.step) { "assign" -> 60; "vote", "guess" -> 20; else -> context.settings.turnSeconds }
        )
        if (done) data["characters"] = s.cards.toMap()
        return MatchPublicState(if (assignment) "WHO_ASSIGN" else "WHO_PLAY",
            if (assignment) "Назначьте персонажей" else "Кто я?", if (assignment) s.assigned.toSet() else s.places.toSet(), timed, data)
    }
    override fun privateState(context: PartyMatchContext<WhoAmIState, WhoAmISettings>, player: String): Map<String, Any?> {
        val s = context.state
        return if (s.step == "assign") mapOf("assignTarget" to target(s, player))
        else mapOf("characters" to s.cards.filterKeys { it != player })
    }
}

object WhoAmIGame {
    fun create(clock: () -> Long, random: Random = Random.Default): RegisteredGame {
        val match = PartyMatch(WhoAmIRules(), clock, random)
        return object : RegisteredGame by match {
            override fun presentation(): GamePresentation {
                val view = match.presentation()
                val rounds = (match.lobbyFields()["whoSettings"] as Map<*, *>)["rounds"]
                return view.copy(fields = view.fields + ("total" to rounds))
            }
        }
    }
}
