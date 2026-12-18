package partygame.game

fun PartyMatchContext.opponent(id: String): String = players.keys.single { it != id }
fun PartyMatchContext.fleet(id: String): List<List<Int>> = entries["fleet:$id"]?.split(";")?.filter { it.isNotEmpty() }?.map { ship -> ship.split(",").map(String::toInt) }.orEmpty()
fun PartyMatchContext.saveFleet(id: String, ships: List<List<Int>>) { entries["fleet:$id"] = ships.joinToString(";") { it.joinToString(",") } }
fun PartyMatchContext.shots(id: String): Set<Int> = entries["shots:$id"]?.split(",")?.filter { it.isNotEmpty() }?.map(String::toInt)?.toSet().orEmpty()
fun PartyMatchContext.fleetMarks(id: String, own: Boolean): List<String> = FleetRules.marks(fleet(id),shots(id),own)
fun PartyMatchContext.remainingShips(id: String): Int = fleet(id).count { ship -> !ship.all(shots(id)::contains) }
fun PartyMatchContext.gameArrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) {
    validate(player,match,currentRound)
    check(stage == PartyStage.FLEET_SETUP && player !in votes)
    require(FleetRules.valid(ships,false)) { "Корабли пересекаются, соприкасаются или выходят за поле" }
    saveFleet(player,ships)
}
fun PartyMatchContext.gameRandomizeFleet(player: String, match: String, currentRound: Int) {
    gameArrangeFleet(player,match,currentRound,FleetRules.randomFleet(random))
}
fun PartyMatchContext.gameReadyFleet(player: String, match: String, currentRound: Int) {
    validate(player,match,currentRound)
    check(stage == PartyStage.FLEET_SETUP && player !in votes)
    require(FleetRules.valid(fleet(player))) { "Расставьте все 10 кораблей" }
    votes[player] = "ready"
    if (votes.size == players.size) beginFleet()
}
fun PartyMatchContext.beginFleet() {
    entries["turn"] = players.keys.random(random)
    transition(PartyStage.FLEET_FIRE,fleetSeconds * 1000L)
}
fun PartyMatchContext.gameShootFleet(player: String, match: String, currentRound: Int, cell: Int) {
    validate(player,match,currentRound)
    check(stage == PartyStage.FLEET_FIRE && entries["turn"] == player) { "Сейчас ход другого игрока" }
    fire(player,cell)
}
fun PartyMatchContext.fire(player: String, cell: Int) {
    val target = opponent(player)
    require(cell in 0..99 && fleetMarks(target,false)[cell] == "unknown") { "Выберите свободную клетку" }
    val ships = fleet(target)
    val hits = shots(target) + cell
    entries["shots:$target"] = hits.joinToString(",")
    entries["lastShot"] = cell.toString()
    entries["lastTarget"] = target
    val hit = ships.any { cell in it }
    val sunk = ships.any { cell in it && it.all(hits::contains) }
    summary = "${players.getValue(player)} · ${"АБВГДЕЖЗИК"[cell%10]}${cell/10+1}: " + when { sunk -> "Потоплен"; hit -> "Попадание"; else -> "Мимо" }
    if (hit) scores[player] = scores.getValue(player) + 1
    if (remainingShips(target) == 0) {
        summary = "Победитель: ${players.getValue(player)}"
        transition(PartyStage.RESULTS)
    } else {
        if (!hit) entries["turn"] = target
        round++
        transition(PartyStage.FLEET_FIRE,fleetSeconds * 1000L)
    }
}

