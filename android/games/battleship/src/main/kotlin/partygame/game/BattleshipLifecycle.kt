package partygame.game

object BattleshipLifecycle : PartyLifecycle {
    override val privateUpdateActions: Set<String> = setOf("arrangeFleet", "randomizeFleet", "readyFleet", "shootFleet")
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

    override fun recoveryPolicy(context: PartyMatchContext): PartyRecoveryPolicy =
        if (canPause(context)) PartyRecoveryPolicy.PAUSE
        else PartyRecoveryPolicy.KEEP_STATE

    override fun canPause(context: PartyMatchContext): Boolean =
        context.stage in listOf(PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE)

    override fun execute(context: PartyMatchContext, request: PartyCommandRequest) {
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

    override fun defaultSettings(): PartyGameSettings = BattleshipSettings()

    override fun open(context: PartyMatchContext) = with(context) {
        transition(PartyStage.FLEET_SETUP, 120_000)
    }

    override fun tick(context: PartyMatchContext): Boolean = with(context) {
        when (stage) {
            PartyStage.FLEET_SETUP -> {
                for (id in players.keys) if (id !in votes) {
                    if (FleetRules.valid(fleet(id))) votes[id] = "ready"
                }
                if (votes.size == players.size) beginFleet()
                else {
                    val winner = players.keys.singleOrNull { it in votes }
                    if (winner != null) scores[winner] = 20
                    summary = winner?.let { "Победитель: ${players.getValue(it)} · соперник не подготовил флот" }
                        ?: "Время расстановки истекло. Ничья."
                    transition(PartyStage.RESULTS)
                }
            }
            PartyStage.FLEET_FIRE -> {
                val id = entries.getValue("turn")
                summary = "${players.getValue(id)} · время хода истекло"
                entries["turn"] = opponent(id)
                entries.remove("lastShot")
                entries.remove("lastTarget")
                transition(PartyStage.FLEET_FIRE, fleetSeconds * 1000L)
            }
            else -> return false
        }
        true
    }

    override fun publicState(context: PartyMatchContext) = with(context) {
        PartyPublicState(
            prompt = if (stage == PartyStage.FLEET_SETUP) "Расставьте корабли" else "Морской бой",
            submitted = if (stage == PartyStage.FLEET_SETUP) votes.keys.toSet() else emptySet(),
            turn = if (stage == PartyStage.FLEET_FIRE) entries["turn"] else null,
            fleets = players.keys.associateWith { fleetMarks(it, false) },
            shipsLeft = if (stage != PartyStage.FLEET_SETUP) players.keys.associateWith { remainingShips(it) } else emptyMap(),
            lastShot = entries["lastShot"]?.toIntOrNull(),
            lastTarget = entries["lastTarget"]
        )
    }

    override fun privateState(context: PartyMatchContext, player: String) = PartyPrivate(fleet = context.fleet(player))
}
