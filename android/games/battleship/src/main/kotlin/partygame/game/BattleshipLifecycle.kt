package partygame.game
import java.io.Serializable
import kotlin.random.Random

enum class FleetStage { FLEET_SETUP, FLEET_FIRE }
data class FleetState(
    var stage: FleetStage = FleetStage.FLEET_SETUP,
    val fleets: MutableMap<String, List<List<Int>>> = linkedMapOf(),
    val shots: MutableMap<String, Set<Int>> = linkedMapOf(),
    val ready: MutableSet<String> = linkedSetOf(),
    var turn: String? = null,
    var lastShot: Int? = null,
    var lastTarget: String? = null
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

object BattleshipLifecycle : PartyLifecycle<FleetState, BattleshipSettings> {
    override val descriptor = GameDescriptor("BATTLESHIP", "Морской бой", 2, 2, 200)
    override fun defaultSettings() = BattleshipSettings()
    override fun decodeSettings(settings: PartyGameSettings) = settings as BattleshipSettings
    override fun createState(random: Random) = FleetState()
    override fun copyState(state: FleetState) = state.copy(
        fleets = state.fleets.mapValuesTo(linkedMapOf()) { (_, fleet) -> fleet.map { it.toList() } },
        shots = state.shots.mapValuesTo(linkedMapOf()) { (_, shots) -> shots.toSet() },
        ready = state.ready.toMutableSet())
    override fun restoreState(state: Serializable) = state as FleetState
    override fun lobbyFields(settings: BattleshipSettings) = mapOf("fleetSeconds" to settings.seconds)

    override val privateUpdateActions = setOf("arrangeFleet", "randomizeFleet", "readyFleet", "shootFleet")
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "configureFleet" to { BattleshipSettings(it.requiredInt("seconds")) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf(
        "arrangeFleet" to { payload ->
            val ships = payload.requiredList("ships")
            require(ships.size <= 10)
            ArrangeFleet(ships.map { value ->
                val ship = value as? List<*> ?: error("Недопустимый корабль")
                require(ship.size in 1..4)
                ship.map { (it as? Number)?.toInt() ?: error("Недопустимая клетка") }
            })
        },
        "randomizeFleet" to { RandomizeFleet },
        "readyFleet" to { ReadyFleet },
        "shootFleet" to { ShootFleet(it.requiredInt("cell")) }
    )
    override fun recoveryPolicy(context: PartyMatchContext<FleetState, BattleshipSettings>) =
        if (canPause(context)) PartyRecoveryPolicy.PAUSE else PartyRecoveryPolicy.KEEP_STATE
    override fun canPause(context: PartyMatchContext<FleetState, BattleshipSettings>) =
        context.phase == MatchPhase.PLAYING

    override fun execute(context: PartyMatchContext<FleetState, BattleshipSettings>, request: PartyCommandRequest) {
        with(context) {
            when (val command = request.command) {
                is ArrangeFleet -> gameArrangeFleet(request.player, request.match, request.round, command.ships)
                RandomizeFleet -> gameRandomizeFleet(request.player, request.match, request.round)
                ReadyFleet -> gameReadyFleet(request.player, request.match, request.round)
                is ShootFleet -> gameShootFleet(request.player, request.match, request.round, command.cell)
                else -> error("Команда недоступна для текущей игры")
            }
        }
    }

    override fun open(context: PartyMatchContext<FleetState, BattleshipSettings>) = with(context) {
        state.stage = FleetStage.FLEET_SETUP
        state.fleets.clear()
        state.shots.clear()
        state.ready.clear()
        state.turn = null
        state.lastShot = null
        state.lastTarget = null
        transition(MatchPhase.PLAYING, 120_000)
    }

    override fun tick(context: PartyMatchContext<FleetState, BattleshipSettings>): Boolean = with(context) {
        when (state.stage) {
            FleetStage.FLEET_SETUP -> {
                for (id in players.keys) if (id !in state.ready && FleetRules.valid(fleet(id))) state.ready.add(id)
                if (state.ready.size == players.size) beginFleet()
                else {
                    val winner = players.keys.singleOrNull { it in state.ready }
                    if (winner != null) scores[winner] = 20
                    summary = winner?.let { "Победитель: ${players.getValue(it)} · соперник не подготовил флот" }
                        ?: "Время расстановки истекло. Ничья."
                    transition(MatchPhase.RESULTS)
                }
            }
            FleetStage.FLEET_FIRE -> {
                val id = requireNotNull(state.turn)
                summary = "${players.getValue(id)} · время хода истекло"
                state.turn = opponent(id)
                state.lastShot = null
                state.lastTarget = null
                transition(MatchPhase.PLAYING, settings.seconds * 1000L)
            }
        }
        true
    }

    override fun publicState(context: PartyMatchContext<FleetState, BattleshipSettings>) = with(context) {
        val stage = if (phase == MatchPhase.PLAYING) state.stage.name else phase.name
        MatchPublicState(stage,
            if (stage == "FLEET_SETUP") "Расставьте корабли" else "Морской бой",
            if (stage == "FLEET_SETUP") state.ready.toSet() else emptySet(),
            phase == MatchPhase.PLAYING, mapOf(
                "turn" to state.turn.takeIf { stage == "FLEET_FIRE" },
                "fleets" to players.keys.associateWith { fleetMarks(it, false) },
                "shipsLeft" to if (stage != "FLEET_SETUP") players.keys.associateWith { remainingShips(it) } else emptyMap(),
                "lastShot" to state.lastShot, "lastTarget" to state.lastTarget, "choices" to emptyList<Any>()))
    }
    override fun privateState(context: PartyMatchContext<FleetState, BattleshipSettings>, player: String) =
        mapOf("fleet" to context.fleet(player))
}
