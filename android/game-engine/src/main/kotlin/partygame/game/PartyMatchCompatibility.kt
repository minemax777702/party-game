package partygame.game

val PartyMatch.wordSeconds: Int get() = (settings(PartyMode.WORD_DUEL) as WordDuelSettings).seconds
val PartyMatch.fleetSeconds: Int get() = (settings(PartyMode.BATTLESHIP) as BattleshipSettings).seconds

fun PartyMatch.configureFleet(seconds: Int) = configure(PartyMode.BATTLESHIP, BattleshipSettings(seconds))
fun PartyMatch.configureWordSeconds(seconds: Int) = configure(PartyMode.WORD_DUEL, WordDuelSettings(seconds))

fun PartyMatch.tap(player: String, match: String, currentRound: Int) =
    execute(player, match, currentRound, ReactionTap)

fun PartyMatch.arrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) =
    execute(player, match, currentRound, ArrangeFleet(ships))

fun PartyMatch.randomizeFleet(player: String, match: String, currentRound: Int) =
    execute(player, match, currentRound, RandomizeFleet)

fun PartyMatch.readyFleet(player: String, match: String, currentRound: Int) =
    execute(player, match, currentRound, ReadyFleet)

fun PartyMatch.shootFleet(player: String, match: String, currentRound: Int, cell: Int) =
    execute(player, match, currentRound, ShootFleet(cell))

fun PartyMatch.confirmWords(player: String, match: String, currentRound: Int, excluded: List<String>) =
    execute(player, match, currentRound, ConfirmWords(excluded))

fun PartyMatch.word(player: String, match: String, currentRound: Int, input: String) =
    execute(player, match, currentRound, SubmitWord(input))

fun PartyMatch.doneWords(player: String, match: String, currentRound: Int) =
    execute(player, match, currentRound, FinishWords)
