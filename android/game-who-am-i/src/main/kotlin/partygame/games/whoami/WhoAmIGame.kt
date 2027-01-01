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
    val rounds: Int = 1,
    val variant: String? = "classic"
) : PartyGameSettings, Serializable {
    init {
        require(category == "all" || category in WhoAmICards.categories)
        require(difficulty in setOf("easy", "normal", "hard"))
        require(assignment in setOf("automatic", "players"))
        require(turnSeconds in setOf(0, 30, 60, 90))
        require(questions in setOf(0, 1, 3))
        require(finish in setOf("quick", "classic", "full"))
        require(rounds in 1..5)
        require(variant in setOf("classic", "chaos"))
    }
    private companion object { const val serialVersionUID = 1L }
}

private data class Assign(val card: String) : PartyCommand
private data class Begin(val revision: Int, val guess: Boolean) : PartyCommand
private data class Vote(val revision: Int, val answer: String) : PartyCommand
private data class Pass(val revision: Int) : PartyCommand
private data class ReplaceUnknown(val revision: Int) : PartyCommand
private data class Attack(val revision: Int, val ability: String) : PartyCommand
private data class Defend(val revision: Int, val ability: String) : PartyCommand
private data class DuelAnswer(val revision: Int, val index: Int, val choice: Int) : PartyCommand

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
    var last: String = "",
    var extras: WhoExtras? = null,
    var turnCounts: MutableMap<String, Int>? = null,
    var usedDefenses: MutableMap<String, Set<String>>? = null,
    var soundEvent: String? = null,
    var soundSequence: Int = 0
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

private class WhoAmIRules : PartyLifecycle<WhoAmIState, WhoAmISettings> {
    override val descriptor = GameDescriptor("who-am-i", "Кто я?", 2, 8)
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "whoSettings" to { p -> WhoAmISettings(p.requiredString("category"), p.requiredString("difficulty"),
            p.requiredString("assignment"), p.requiredInt("turnSeconds"), p.requiredInt("questions"),
            p.requiredString("finish"), p.requiredInt("rounds"), (p["variant"] ?: "classic") as String) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf(
        "whoAssign" to { Assign(it.requiredString("card").also { card -> require(card.trim().length in 1..60 && card.none(Char::isISOControl)) }) },
        "whoQuestion" to { Begin(it.requiredInt("revision"), false) },
        "whoGuess" to { Begin(it.requiredInt("revision"), true) },
        "whoVote" to { Vote(it.requiredInt("revision"), it.requiredString("answer").also { answer -> require(answer in setOf("yes", "no", "unknown")) }) },
        "whoPass" to { Pass(it.requiredInt("revision")) },
        "whoReplaceUnknown" to { ReplaceUnknown(it.requiredInt("revision")) },
        "whoAttack" to { Attack(it.requiredInt("revision"), it.requiredString("ability")) },
        "whoDefend" to { Defend(it.requiredInt("revision"), it.requiredString("ability")) },
        "whoDuelAnswer" to { DuelAnswer(it.requiredInt("revision"), it.requiredInt("index"), it.requiredInt("choice")) }
    )
    override fun defaultSettings() = WhoAmISettings()
    override fun decodeSettings(settings: PartyGameSettings) = settings as? WhoAmISettings ?: error("Недопустимые настройки")
    override fun createState(random: Random) = WhoAmIState()
    override fun copyState(state: WhoAmIState) = state.copy(
        order = state.order.toList(), cards = LinkedHashMap(state.cards), usedCards = LinkedHashSet(state.usedCards),
        assigned = LinkedHashSet(state.assigned), places = ArrayList(state.places), votes = LinkedHashMap(state.votes),
        totalQuestions = LinkedHashMap(state.totalQuestions), extras = state.extras?.deepCopy(),
        turnCounts = state.turnCounts?.let { LinkedHashMap(it) },
        usedDefenses = state.usedDefenses?.let { LinkedHashMap(it) }
    )
    override fun restoreState(state: Serializable) = copyState(state as WhoAmIState)
    override fun lobbyFields(settings: WhoAmISettings) = mapOf("whoSettings" to mapOf(
        "category" to settings.category, "difficulty" to settings.difficulty, "assignment" to settings.assignment,
        "turnSeconds" to settings.turnSeconds, "questions" to settings.questions, "finish" to settings.finish,
        "rounds" to settings.rounds, "variant" to (settings.variant ?: "classic")
    ))

    override fun open(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        val order = context.players.keys.toList().shuffled(context.random)
        val previous = s.extras
        s.extras = WhoExtras().apply {
            if (context.settings.variant == "chaos") {
                order.forEach { coins[it] = previous?.coins?.get(it) ?: 30 }
            }
        }
        s.order = order
        s.cards.clear()
        s.assigned.clear()
        s.places.clear()
        s.votes.clear()
        s.totalQuestions = LinkedHashMap(order.associateWith { 0 })
        s.turnCounts = LinkedHashMap(order.associateWith { 0 })
        s.usedDefenses = linkedMapOf()
        s.current = 0
        s.questionsAsked = 0
        s.last = ""
        s.soundEvent = null
        s.soundSequence = 0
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
    private fun extra(s: WhoAmIState): WhoExtras = s.extras ?: WhoExtras().also { s.extras = it }
    private fun replacementPool(context: PartyMatchContext<WhoAmIState, WhoAmISettings>): List<String> =
        WhoAmICards.catalog(context.settings.category, context.settings.difficulty)
            .filterNot { it in context.state.usedCards || it in context.state.cards.values }

    private fun replaceCard(context: PartyMatchContext<WhoAmIState, WhoAmISettings>, player: String) {
        val s = context.state
        val e = extra(s)
        val card = replacementPool(context).random(context.random)
        s.cards[player] = card
        s.usedCards.add(card)
        e.privateVersion++
        e.changedCards.add(player)
        if (player == current(s)) {
            s.questionsAsked = 0
            s.turnRemaining = context.settings.turnSeconds * 1000L
        }
    }

    private fun startDuel(context: PartyMatchContext<WhoAmIState, WhoAmISettings>, defense: String) {
        val state = context.state
        val duel = checkNotNull(extra(state).duel)
        check(duel.defense.isEmpty())
        duel.defense = defense
        state.revision++
        context.transition(MatchPhase.PLAYING, WhoDuelTasks.seconds * 1000L)
    }

    private fun finishDuel(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        val e = extra(s)
        val duel = checkNotNull(e.duel)
        val a = duel.attacker
        val b = duel.defender
        val winner = when {
            duel.scores.getValue(a) > duel.scores.getValue(b) -> a
            duel.scores.getValue(b) > duel.scores.getValue(a) -> b
            else -> null
        }
        val target = when {
            winner == a && duel.defense != "shield" -> b
            winner == b && duel.defense == "reflect" -> a
            else -> null
        }
        val effect = when {
            winner == null -> "tie"
            winner == a && duel.defense == "shield" -> "blocked"
            winner == b && duel.defense == "reflect" -> "reflected"
            winner == a -> "hit"
            else -> "repelled"
        }
        var changed: String? = null
        var stolen = 0
        if (target != null) {
            val recipient = if (target == a) b else a
            if (duel.ability == "replace" && replacementPool(context).isNotEmpty()) {
                replaceCard(context, target)
                changed = target
            } else if (duel.ability == "steal") {
                val before = e.coins[target] ?: 0
                e.transfer(target, recipient, 20)
                stolen = before - (e.coins[target] ?: 0)
            }
        }
        if (winner != null && effect != "blocked") e.credit(winner, 10)
        e.outcome = mapOf(
            "attacker" to a, "defender" to b, "winner" to (winner ?: ""),
            "ability" to duel.ability, "changed" to (changed ?: ""),
            "defense" to duel.defense, "effect" to effect,
            "target" to (target ?: ""), "stolen" to stolen.toString()
        )
        e.protection[b] = 2
        e.duel = null
        s.step = "ask"
        s.revision++
        s.votes.clear()
        e.replacementVotes.clear()
        val remaining = if (changed == current(s)) s.turnRemaining else duel.remaining
        s.turnRemaining = remaining
        context.transition(MatchPhase.PLAYING, remaining)
    }
    private fun turns(s: WhoAmIState): MutableMap<String, Int> = s.turnCounts ?: LinkedHashMap(
        s.order.associateWith { if (it in s.places || (s.step != "assign" && it == current(s))) 1 else 0 }
    ).also { s.turnCounts = it }

    private fun scoreForTurns(turns: Int): Int = (1000 / turns.coerceAtLeast(1)).coerceAtLeast(1)

    private fun beginTurn(context: PartyMatchContext<WhoAmIState, WhoAmISettings>) {
        val s = context.state
        val counts = turns(s)
        val player = current(s)
        counts[player] = (counts[player] ?: 0) + 1
        s.step = "ask"
        s.revision++
        s.votes.clear()
        extra(s).apply {
            attackedThisTurn = false
            replacementVotes.clear()
            outcome = null
        }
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
        val e = extra(s)
        val player = current(s)
        e.protection[player]?.let { remaining ->
            if (remaining <= 1) e.protection.remove(player) else e.protection[player] = remaining - 1
        }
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
        val counts = turns(s)
        s.places.sortBy { counts[it] ?: 1 }
        val best = s.places.firstOrNull()?.let { counts[it] ?: 1 }
        val leaders = s.places.filter { (counts[it] ?: 1) == best }
        context.summary = if (leaders.isEmpty()) "Раунд завершён" else "Первое место: " + leaders.joinToString(", ") { context.players.getValue(it) }
        context.transition(if (context.round >= context.settings.rounds) MatchPhase.RESULTS else MatchPhase.REVEAL)
    }

    private fun sound(state: WhoAmIState, event: String) {
        state.soundEvent = event
        state.soundSequence++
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
            sound(s, "solved")
            s.places.add(player)
            if (context.settings.variant == "chaos") extra(s).credit(player, 20)
            val turns = turns(s).getValue(player).coerceAtLeast(1)
            context.award(player, scoreForTurns(turns), "Ходов: $turns")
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
            sound(s, answer)
            s.last = if (answer == "no") "Неверная догадка" else "Догадка не подтверждена"
            nextTurn(context)
            return
        }
        sound(s, answer)
        if (answer == "yes") {
            s.turnRemaining = context.settings.turnSeconds * 1000L
            if (context.settings.variant == "chaos") extra(s).rewardYes(player)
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
                s.cards[recipient] = card
                s.assigned.add(request.player)
                if (s.assigned.size == s.order.size) startPlaying(context)
            }
            is Begin -> {
                check(command.revision == s.revision && s.step == "ask" && request.player == current(s)) { "Сейчас другой ход" }
                extra(s).apply { changedCards.remove(request.player); replacementVotes.clear(); outcome = null }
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
            is ReplaceUnknown -> {
                val e = extra(s)
                val player = current(s)
                check(command.revision == s.revision && s.step == "ask" && request.player != player)
                check(replacementPool(context).isNotEmpty()) { "Нет новых персонажей" }
                check(e.replacementVotes.add(request.player)) { "Голос уже принят" }
                if (e.replacementVotes.size * 2 > s.order.size - 1) {
                    replaceCard(context, player)
                    e.replacementVotes.clear()
                    s.revision++
                    context.transition(MatchPhase.PLAYING, s.turnRemaining)
                }
            }
            is Attack -> {
                val e = extra(s)
                val player = current(s)
                check(context.settings.variant == "chaos" && command.revision == s.revision && s.step == "ask")
                check(request.player != player && request.player !in s.places && player !in s.places)
                check(!e.attackedThisTurn && player !in e.protection && (e.attacks[request.player] ?: 0) < 2)
                val cost = when (command.ability) {
                    "replace" -> { check(replacementPool(context).isNotEmpty()); 60 }
                    "steal" -> 40
                    else -> error("Неизвестная способность")
                }
                check(context.settings.turnSeconds == 0 || context.deadline > context.clock())
                e.spend(request.player, cost)
                e.attacks[request.player] = (e.attacks[request.player] ?: 0) + 1
                e.attackedThisTurn = true
                e.replacementVotes.clear()
                e.outcome = null
                val (kind, tasks) = WhoDuelTasks.create(context.random)
                val remaining = if (context.settings.turnSeconds > 0) (context.deadline - context.clock()).coerceAtLeast(0) else 0
                e.duel = WhoDuel(request.player, player, command.ability, kind, tasks, remaining)
                s.step = "duel"
                s.revision++
                context.transition(MatchPhase.PLAYING, 10_000)
            }
            is Defend -> {
                val e = extra(s)
                val duel = checkNotNull(e.duel)
                check(s.step == "duel" && command.revision == s.revision && request.player == duel.defender)
                check(duel.defense.isEmpty() && context.clock() < context.deadline) { "Выбор защиты завершён" }
                val cost = when (command.ability) {
                    "none" -> 0
                    "shield" -> 35
                    "reflect" -> 30
                    else -> error("Неизвестная защита")
                }
                if (cost > 0) {
                    val used = s.usedDefenses ?: linkedMapOf<String, Set<String>>().also { s.usedDefenses = it }
                    val abilities = used[request.player].orEmpty()
                    check(command.ability !in abilities) { "Защита уже использована в этом раунде" }
                    e.spend(request.player, cost)
                    used[request.player] = abilities + command.ability
                }
                startDuel(context, command.ability)
            }
            is DuelAnswer -> {
                val e = extra(s)
                val duel = checkNotNull(e.duel)
                check(s.step == "duel" && command.revision == s.revision && request.player in duel.progress)
                check(duel.defense.isNotEmpty() && context.clock() < context.deadline) { "Дуэль недоступна" }
                val index = duel.progress.getValue(request.player)
                check(command.index == index && index in duel.tasks.indices && command.choice in 0..3)
                if (command.choice == duel.tasks[index].answer) {
                    duel.scores[request.player] = duel.scores.getValue(request.player) + 1
                }
                duel.progress[request.player] = index + 1
                if (duel.progress.values.all { it == duel.tasks.size }) finishDuel(context)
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
        check(context.state.step != "duel") { "Дуэль нельзя пропустить" }
        if (context.state.step == "assign") startPlaying(context)
        else { context.state.last = "Ход пропущен"; nextTurn(context) }
    }
    override fun tick(context: PartyMatchContext<WhoAmIState, WhoAmISettings>): Boolean {
        when (context.state.step) {
            "assign" -> startPlaying(context)
            "duel" -> {
                if (checkNotNull(extra(context.state).duel).defense.isEmpty()) startDuel(context, "none")
                else finishDuel(context)
            }
            "ask" -> {
                if (context.settings.turnSeconds == 0) return false
                sound(context.state, "timeout")
                context.state.last = "Время хода истекло"
                nextTurn(context)
            }
            "vote", "guess" -> {
                if (context.state.votes.isEmpty()) {
                    sound(context.state, "timeout")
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
            "soundEvent" to s.soundEvent, "soundSequence" to s.soundSequence,
            "turnCounts" to turns(s).toMap(),
            "roundScores" to s.places.associateWith { scoreForTurns(turns(s)[it] ?: 1) },
            "duration" to when (s.step) { "assign" -> 60; "vote", "guess" -> 20; "duel" -> if (extra(s).duel?.defense.isNullOrEmpty()) 10 else WhoDuelTasks.seconds; else -> context.settings.turnSeconds }
        )
        val e = extra(s)
        data["privateVersion"] = e.privateVersion
        data["changedCards"] = e.changedCards.toList()
        data["replacementVotes"] = e.replacementVotes.toList()
        data["replacementAvailable"] = !done && s.step == "ask" && replacementPool(context).isNotEmpty()
        if (context.settings.variant == "chaos") {
            data["variant"] = "chaos"
            data["coins"] = e.coins.toMap()
            data["attacks"] = e.attacks.toMap()
            data["attackAvailable"] = !done && s.step == "ask" && !e.attackedThisTurn && current(s) !in e.protection
            data["attackReplaceAvailable"] = replacementPool(context).isNotEmpty()
            data["usedDefenses"] = s.usedDefenses.orEmpty().mapValues { it.value.toList() }
            data["duel"] = e.duel?.publicFields()?.let { fields ->
                if (e.duel?.defense.isNullOrEmpty()) fields - "tasks" else fields
            }
            data["duelOutcome"] = e.outcome
        }
        if (done) data["characters"] = s.cards.toMap()
        return MatchPublicState(if (assignment) "WHO_ASSIGN" else "WHO_PLAY",
            if (assignment) "Назначьте персонажей" else "Кто я?", if (assignment) s.assigned.toSet() else s.places.toSet(), timed, data)
    }
    override fun privateState(context: PartyMatchContext<WhoAmIState, WhoAmISettings>, player: String): Map<String, Any?> {
        val s = context.state
        val version = extra(s).privateVersion
        return if (s.step == "assign") mapOf("assignTarget" to target(s, player), "privateVersion" to version)
        else mapOf("characters" to s.cards.filterKeys { it != player }, "privateVersion" to version)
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
