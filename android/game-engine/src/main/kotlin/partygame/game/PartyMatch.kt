package partygame.game

import java.util.UUID
import kotlin.random.Random

class PartyMatch(private val clock: () -> Long, private val random: Random = Random.Default,
    private val isLearnedWord: (String) -> Boolean = { false },
    private val rememberWords: (Set<String>) -> Unit = {}
) {
    private var mode: PartyMode? = null
    private var gameId = ""
    private var round = 0
    private var stage = PartyStage.RESULTS
    private var deadline = 0L
    private var pausedAt: Long? = null
    private var players = linkedMapOf<String, String>()
    private var scores = linkedMapOf<String, Int>()
    private var deck = emptyList<Int>()
    private var entries = linkedMapOf<String, String>()
    private var votes = linkedMapOf<String, String>()
    private var taps = linkedMapOf<String, Long>()
    private var choices = emptyList<PartyChoice>()
    private var results = linkedMapOf<String, PartyRoundResult>()
    private var summary = ""
    private val context = object : PartyMatchContext {
        override val clock: () -> Long
            get() = this@PartyMatch.clock
        override val random: kotlin.random.Random
            get() = this@PartyMatch.random
        override val isLearnedWord: (String) -> Boolean
            get() = this@PartyMatch.isLearnedWord
        override val rememberWords: (Set<String>) -> Unit
            get() = this@PartyMatch.rememberWords
        override var mode: PartyMode?
            get() = this@PartyMatch.mode
            set(value) { this@PartyMatch.mode = value }
        override var round: Int
            get() = this@PartyMatch.round
            set(value) { this@PartyMatch.round = value }
        override var stage: PartyStage
            get() = this@PartyMatch.stage
            set(value) { this@PartyMatch.stage = value }
        override var deadline: Long
            get() = this@PartyMatch.deadline
            set(value) { this@PartyMatch.deadline = value }
        override var players: LinkedHashMap<String, String>
            get() = this@PartyMatch.players
            set(value) { this@PartyMatch.players = value }
        override var scores: LinkedHashMap<String, Int>
            get() = this@PartyMatch.scores
            set(value) { this@PartyMatch.scores = value }
        override var deck: List<Int>
            get() = this@PartyMatch.deck
            set(value) { this@PartyMatch.deck = value }
        override var entries: LinkedHashMap<String, String>
            get() = this@PartyMatch.entries
            set(value) { this@PartyMatch.entries = value }
        override var votes: LinkedHashMap<String, String>
            get() = this@PartyMatch.votes
            set(value) { this@PartyMatch.votes = value }
        override var taps: LinkedHashMap<String, Long>
            get() = this@PartyMatch.taps
            set(value) { this@PartyMatch.taps = value }
        override var choices: List<PartyChoice>
            get() = this@PartyMatch.choices
            set(value) { this@PartyMatch.choices = value }
        override var summary: String
            get() = this@PartyMatch.summary
            set(value) { this@PartyMatch.summary = value }
        override fun settings(mode: PartyMode): PartyGameSettings = gameSettings.getValue(mode)
        override fun transition(next: PartyStage, duration: Long) = this@PartyMatch.transition(next, duration)
        override fun validate(player: String, match: String, currentRound: Int) = this@PartyMatch.validate(player, match, currentRound)
        override fun award(player: String, points: Int, message: String) = this@PartyMatch.award(player, points, message)
    }

    val active: Boolean get() = mode != null
    private val gameSettings = PartyLifecycleRegistry.defaultSettings().toMutableMap()

    val wordSeconds: Int get() = context.wordSeconds
    val fleetSeconds: Int get() = context.fleetSeconds

    fun configure(mode: PartyMode, settings: PartyGameSettings) {
        check(!active) { "Изменить настройки можно только в лобби" }
        require(PartyLifecycleRegistry.get(mode).defaultSettings()::class == settings::class)
        gameSettings[mode] = settings
    }

    fun configureFleet(seconds: Int) = configure(PartyMode.BATTLESHIP, BattleshipSettings(seconds))

    fun configureWordSeconds(seconds: Int) = configure(PartyMode.WORD_DUEL, WordDuelSettings(seconds))

    fun start(selected: PartyMode, participants: Map<String, String>) {
        check(!active)
        require(selected in PartyMode.supported) { "Игра удалена" }
        require(participants.size in selected.minimum..selected.maximum) { "Недостаточно игроков" }
        mode = selected
        gameId = UUID.randomUUID().toString()
        round = 1
        players = LinkedHashMap(participants)
        scores = LinkedHashMap(participants.keys.associateWith { 0 })
        entries.clear(); taps.clear(); votes.clear()
        deck = rules().deck(context, selected.rounds)
        open()
    }

    private fun open() {
        entries.clear(); votes.clear(); taps.clear(); results.clear()
        choices = emptyList(); summary = ""; pausedAt = null
        rules().open(context)
    }

    private fun rules() = PartyLifecycleRegistry.get(requireNotNull(mode))

    private fun transition(next: PartyStage, duration: Long = 0) {
        stage = next
        deadline = clock() + duration
    }

    fun tick(): Boolean {
        if (!active || pausedAt != null || clock() < deadline) return false
        return rules().tick(context)
    }

    private fun validate(player: String, match: String, currentRound: Int) {
        tick()
        require(player in players && match == gameId && currentRound == round) { "Недействительный раунд" }
        check(pausedAt == null) { "Игра на паузе" }
    }

    fun execute(player: String, match: String, currentRound: Int, command: PartyCommand) {
        rules().execute(context, PartyCommandRequest(player, match, currentRound, command))
    }

    fun tap(player: String, match: String, currentRound: Int) =
        execute(player, match, currentRound, ReactionTap)

    fun arrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) =
        execute(player, match, currentRound, ArrangeFleet(ships))

    fun randomizeFleet(player: String, match: String, currentRound: Int) =
        execute(player, match, currentRound, RandomizeFleet)

    fun readyFleet(player: String, match: String, currentRound: Int) =
        execute(player, match, currentRound, ReadyFleet)

    fun shootFleet(player: String, match: String, currentRound: Int, cell: Int) =
        execute(player, match, currentRound, ShootFleet(cell))

    fun confirmWords(player: String, match: String, currentRound: Int, excluded: List<String>) =
        execute(player, match, currentRound, ConfirmWords(excluded))

    fun word(player: String, match: String, currentRound: Int, input: String) =
        execute(player, match, currentRound, SubmitWord(input))

    fun doneWords(player: String, match: String, currentRound: Int) =
        execute(player, match, currentRound, FinishWords)

    private fun award(player: String, points: Int, message: String) {
        scores[player] = scores.getValue(player) + points
        results[player] = PartyRoundResult(points, message)
    }

    fun pause() {
        tick()
        // Reaction timing must not be manipulated once a round starts.
        check(mode != PartyMode.REACTION && stage in listOf(PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE) && pausedAt == null)
        pausedAt = clock()
    }
    fun resume() {
        val at = pausedAt ?: error("Игра не на паузе")
        deadline += (clock() - at).coerceAtLeast(0)
        pausedAt = null
    }
    fun skip() {
        tick()
        check(pausedAt == null)
        when (stage) {
            PartyStage.WORDS -> context.beginWordReview()
            else -> error("Пропуск недоступен")
        }
    }
    fun next() {
        check(stage == PartyStage.REVEAL)
        if (round == requireNotNull(mode).rounds) transition(PartyStage.RESULTS)
        else { round++; open() }
    }
    fun reset() { mode = null; pausedAt = null }

    fun view(): PartyView? {
        val current = mode ?: return null
        tick()
        val publicState = rules().publicState(context)
        return PartyView(
            mode = current,
            gameId = gameId,
            round = round,
            stage = stage,
            remaining = if (stage in listOf(PartyStage.WAIT, PartyStage.REVEAL, PartyStage.RESULTS)) 0 else
                (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            paused = pausedAt != null,
            prompt = publicState.prompt,
            choices = if (stage == PartyStage.REVEAL) choices else emptyList(),
            scores = scores.toMap(),
            submitted = if (stage == PartyStage.REVEAL) results.keys.toSet() else publicState.submitted,
            results = if (stage == PartyStage.REVEAL) results.toMap() else emptyMap(),
            summary = summary,
            turn = publicState.turn,
            letters = publicState.letters,
            signalAt = publicState.signalAt,
            fleets = publicState.fleets,
            shipsLeft = publicState.shipsLeft,
            lastShot = publicState.lastShot,
            lastTarget = publicState.lastTarget
        )
    }

    fun privateView(player: String): PartyPrivate? {
        if (!active || player !in players) return null
        tick()
        return rules().privateState(context, player)
    }

    fun checkpoint(): PartyCheckpoint? {
        val selected = mode ?: return null
        return PartyCheckpoint(selected, gameId, round, stage, (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            players.toMap(), scores.toMap(), deck, entries.toMap(), votes.toMap(), taps.toMap(), choices, results.toMap(), summary)
    }

    fun restore(saved: PartyCheckpoint) {
        require(saved.mode in PartyMode.supported)
        require(saved.round in 1..saved.mode.rounds && saved.players.size in saved.mode.minimum..saved.mode.maximum)
        mode = saved.mode; gameId = saved.gameId; round = saved.round; stage = saved.stage
        players = LinkedHashMap(saved.players); scores = LinkedHashMap(saved.scores); deck = saved.deck
        entries = LinkedHashMap(saved.entries); votes = LinkedHashMap(saved.votes); taps = LinkedHashMap(saved.taps)
        choices = saved.choices; results = LinkedHashMap(saved.results); summary = saved.summary
        deadline = clock() + saved.remaining
        pausedAt = if (stage in listOf(PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE)) clock() else null
        // A restored reaction round restarts to avoid measuring downtime.
        if (stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) open()
    }
}
