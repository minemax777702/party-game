package partygame.game
import java.io.Serializable
import java.util.UUID
import kotlin.random.Random

class PartyMatch<S : Serializable, C : PartyGameSettings>(
    private val rules: PartyLifecycle<S, C>,
    private val clockSource: () -> Long,
    private val randomSource: Random = Random.Default
) : RegisteredGame, GameSession<MatchView?, MatchCheckpoint<S>?> {
    private var gameSettings = rules.defaultSettings()
    private var gameState: S? = null
    private var gameId = ""
    private var round = 0
    private var phase = MatchPhase.RESULTS
    private var deadline = 0L
    private var pausedAt: Long? = null
    private var players = linkedMapOf<String, String>()
    private var scores = linkedMapOf<String, Int>()
    private var results = linkedMapOf<String, PartyRoundResult>()
    private var summary = ""
    private val context = object : PartyMatchContext<S, C> {
        override val clock get() = clockSource
        override val random get() = randomSource
        override val settings get() = gameSettings
        override val state get() = requireNotNull(gameState)
        override val phase get() = this@PartyMatch.phase
        override var round: Int
            get() = this@PartyMatch.round
            set(value) { this@PartyMatch.round = value }
        override var deadline: Long
            get() = this@PartyMatch.deadline
            set(value) { this@PartyMatch.deadline = value }
        override val players get() = this@PartyMatch.players
        override val scores get() = this@PartyMatch.scores
        override var summary: String
            get() = this@PartyMatch.summary
            set(value) { this@PartyMatch.summary = value }
        override fun transition(phase: MatchPhase, duration: Long) = this@PartyMatch.transition(phase, duration)
        override fun validate(player: String, match: String, currentRound: Int) = this@PartyMatch.validate(player, match, currentRound)
        override fun award(player: String, points: Int, message: String) = this@PartyMatch.award(player, points, message)
    }

    override val active get() = gameState != null
    override val descriptor get() = rules.descriptor
    override val privateUpdateActions get() = rules.privateUpdateActions
    override val settingsActions get() = rules.settingsActions
    override val commands get() = rules.commands
    override val session: GameSession<*, *> get() = this

    override fun configure(settings: PartyGameSettings) {
        check(!active) { "Изменить настройки можно только в лобби" }
        gameSettings = rules.decodeSettings(settings)
    }

    override fun start(players: Map<String, String>) {
        check(!active)
        require(players.size in descriptor.minimum..descriptor.maximum) { "Неподходящее количество игроков" }
        gameState = rules.createState(randomSource)
        gameId = UUID.randomUUID().toString()
        round = 1
        this.players = LinkedHashMap(players)
        scores = LinkedHashMap(players.keys.associateWith { 0 })
        open()
    }

    private fun open() {
        results.clear()
        summary = ""
        pausedAt = null
        rules.open(context)
    }

    private fun transition(next: MatchPhase, duration: Long = 0) {
        phase = next
        deadline = clockSource() + duration
    }

    override fun tick(): Boolean {
        if (!active || pausedAt != null || phase != MatchPhase.PLAYING || clockSource() < deadline) return false
        return rules.tick(context)
    }

    private fun validate(player: String, match: String, currentRound: Int) {
        tick()
        require(active && player in players && match == gameId && currentRound == round) { "Недействительный раунд" }
        check(pausedAt == null) { "Игра на паузе" }
    }

    override fun execute(request: PartyCommandRequest) {
        check(active) { "Игра не запущена" }
        rules.execute(context, request)
    }

    fun execute(player: String, match: String, currentRound: Int, command: PartyCommand) =
        execute(PartyCommandRequest(player, match, currentRound, command))

    private fun award(player: String, points: Int, message: String) {
        scores[player] = scores.getValue(player) + points
        results[player] = PartyRoundResult(points, message)
    }

    override fun pause() {
        tick()
        check(active && pausedAt == null && rules.canPause(context))
        pausedAt = clockSource()
    }

    override fun resume() {
        val at = pausedAt ?: error("Игра не на паузе")
        deadline += (clockSource() - at).coerceAtLeast(0)
        pausedAt = null
    }

    override fun skip() {
        tick()
        check(active && pausedAt == null)
        rules.skip(context)
    }

    override fun next() {
        check(active && phase == MatchPhase.REVEAL)
        if (round == descriptor.rounds) transition(MatchPhase.RESULTS)
        else { round++; open() }
    }

    override fun reset() {
        gameState = null
        pausedAt = null
        players.clear()
        scores.clear()
        results.clear()
        summary = ""
    }

    override fun view(): MatchView? {
        if (!active) return null
        tick()
        val publicState = rules.publicState(context)
        return MatchView(gameId, round, phase,
            if (publicState.timed && phase == MatchPhase.PLAYING) (deadline - (pausedAt ?: clockSource())).coerceAtLeast(0) else 0,
            pausedAt != null, publicState, scores.toMap(),
            if (phase == MatchPhase.REVEAL) results.toMap() else emptyMap(), summary)
    }

    fun privateView(player: String): Map<String, Any?>? {
        if (!active || player !in players) return null
        tick()
        return rules.privateState(context, player)
    }

    override fun privatePresentation(player: String): Map<String, Any?>? {
        val current = view() ?: return null
        val personal = privateView(player) ?: return null
        return personal + mapOf("gameId" to current.gameId, "round" to current.round, "stage" to current.publicState.stage)
    }

    override fun presentation(): GamePresentation {
        val current = view() ?: return GamePresentation(mapOf(
            "phase" to "LOBBY", "gameId" to "", "round" to 0, "total" to (descriptor.rounds ?: 0),
            "paused" to false, "remaining" to 0, "party" to null))
        val stage = when (current.phase) {
            MatchPhase.PLAYING -> current.publicState.stage
            else -> current.phase.name
        }
        val party = current.publicState.data + mapOf("stage" to stage, "prompt" to current.publicState.prompt,
            "summary" to current.summary, "timed" to current.publicState.timed)
        val fields = mapOf("gameId" to current.gameId, "round" to current.round,
            "total" to (descriptor.rounds ?: current.round), "phase" to
                if (current.phase == MatchPhase.PLAYING) "QUESTION" else current.phase.name,
            "paused" to current.paused, "remaining" to current.remaining, "party" to party)
        val members = players.keys.associateWith { id ->
            val result = current.results[id]
            mapOf("participating" to true, "score" to current.scores.getValue(id),
                "answered" to if (current.phase == MatchPhase.REVEAL) (id in current.results) else (id in current.publicState.submitted),
                "partyResult" to result?.let { mapOf("points" to it.points, "message" to it.message) })
        }
        return GamePresentation(fields, members)
    }

    override fun lobbyFields(): Map<String, Any?> = rules.lobbyFields(gameSettings)

    override fun checkpoint(): MatchCheckpoint<S>? = gameState?.let {
        MatchCheckpoint(gameId, round, phase, (deadline - (pausedAt ?: clockSource())).coerceAtLeast(0),
            players.toMap(), scores.toMap(), results.toMap(), summary, rules.copyState(it))
    }

    override fun restore(saved: MatchCheckpoint<S>?) {
        if (saved == null) { reset(); return }
        require(saved.round in 1..(descriptor.rounds ?: Int.MAX_VALUE))
        require(saved.players.size in descriptor.minimum..descriptor.maximum)
        require(saved.scores.keys == saved.players.keys && saved.remaining >= 0)
        gameState = rules.copyState(saved.state)
        gameId = saved.gameId
        round = saved.round
        phase = saved.phase
        players = LinkedHashMap(saved.players)
        scores = LinkedHashMap(saved.scores)
        results = LinkedHashMap(saved.results)
        summary = saved.summary
        deadline = clockSource() + saved.remaining
        pausedAt = null
        when (rules.recoveryPolicy(context)) {
            PartyRecoveryPolicy.KEEP_STATE -> Unit
            PartyRecoveryPolicy.PAUSE -> pausedAt = clockSource()
            PartyRecoveryPolicy.RESTART_ROUND -> open()
        }
    }

    override fun saveState(): Serializable = MatchSave(gameSettings as? Serializable, checkpoint())
    override fun restoreState(saved: Serializable) {
        val stored = saved as? MatchSave ?: error("Неизвестный формат состояния")
        reset()
        if (stored.settings != null) configure(stored.settings as PartyGameSettings)
        val checkpoint = stored.checkpoint
        restore(checkpoint?.let { MatchCheckpoint(it.gameId, it.round, it.phase, it.remaining,
            it.players, it.scores, it.results, it.summary, rules.restoreState(it.state)) })
    }
}
