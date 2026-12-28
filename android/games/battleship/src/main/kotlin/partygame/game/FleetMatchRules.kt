package partygame.game

internal typealias FleetContext = PartyMatchContext<FleetState, BattleshipSettings>
internal fun FleetContext.opponent(id: String): String = players.keys.single { it != id }
internal fun FleetContext.fleet(id: String): List<List<Int>> = state.fleets[id].orEmpty()
internal fun FleetContext.shots(id: String): Set<Int> = state.shots[id].orEmpty()
internal fun FleetContext.fleetMarks(id: String, own: Boolean): List<String> = FleetRules.marks(fleet(id), shots(id), own)
internal fun FleetContext.remainingShips(id: String): Int = fleet(id).count { ship -> !ship.all(shots(id)::contains) }
internal fun FleetContext.gameArrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == FleetStage.FLEET_SETUP && player !in state.ready)
    require(FleetRules.valid(ships, false)) { "Корабли пересекаются, соприкасаются или выходят за поле" }
    state.fleets[player] = ships.map { it.toList() }
}
internal fun FleetContext.gameRandomizeFleet(player: String, match: String, currentRound: Int) {
    gameArrangeFleet(player, match, currentRound, FleetRules.randomFleet(random))
}
internal fun FleetContext.gameReadyFleet(player: String, match: String, currentRound: Int) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == FleetStage.FLEET_SETUP && player !in state.ready)
    require(FleetRules.valid(fleet(player))) { "Расставьте все 10 кораблей" }
    state.ready.add(player)
    if (state.ready.size == players.size) beginFleet()
}
internal fun FleetContext.beginFleet() {
    state.turn = players.keys.random(random)
    state.stage = FleetStage.FLEET_FIRE
    transition(MatchPhase.PLAYING, settings.seconds * 1000L)
}
internal fun FleetContext.gameShootFleet(player: String, match: String, currentRound: Int, cell: Int) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == FleetStage.FLEET_FIRE && state.turn == player) { "Сейчас ход другого игрока" }
    fire(player, cell)
}
internal fun FleetContext.fire(player: String, cell: Int) {
    val target = opponent(player)
    require(cell in 0..99 && fleetMarks(target, false)[cell] == "unknown") { "Выберите свободную клетку" }
    val ships = fleet(target)
    val hits = shots(target) + cell
    state.shots[target] = hits
    state.lastShot = cell
    state.lastTarget = target
    val hit = ships.any { cell in it }
    val sunk = ships.any { cell in it && it.all(hits::contains) }
    summary = "${players.getValue(player)} · ${"АБВГДЕЖЗИК"[cell%10]}${cell/10+1}: " +
        when { sunk -> "Потоплен"; hit -> "Попадание"; else -> "Мимо" }
    if (hit) scores[player] = scores.getValue(player) + 1
    if (remainingShips(target) == 0) {
        summary = "Победитель: ${players.getValue(player)}"
        transition(MatchPhase.RESULTS)
    } else {
        if (!hit) state.turn = target
        round++
        transition(MatchPhase.PLAYING, settings.seconds * 1000L)
    }
}
