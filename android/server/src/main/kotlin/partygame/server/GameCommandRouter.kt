package partygame.server

import org.json.JSONObject
import partygame.game.*

internal class GameCommandRouter(private val games: Map<String, RegisteredGame>) {
    fun execute(mode: String, action: String, id: String, request: JSONObject): Boolean {
        val route = routes[action] ?: return false
        require(route.mode == mode) { "Команда недоступна для выбранной игры" }
        val game = games.getValue(mode)
        game.execute(PartyCommandRequest(id, request.getString("gameId"), request.getInt("round"), route.decode(request)))
        return true
    }

    private data class Route(val mode: String, val decode: (JSONObject) -> PartyCommand)

    companion object {
        private val routes = mapOf(
            "arrangeFleet" to Route("BATTLESHIP") { request ->
                val ships = request.getJSONArray("ships")
                require(ships.length() <= 10)
                ArrangeFleet((0 until ships.length()).map { index ->
                    val ship = ships.getJSONArray(index)
                    require(ship.length() in 1..4)
                    (0 until ship.length()).map { ship.getInt(it) }
                })
            },
            "randomizeFleet" to Route("BATTLESHIP") { RandomizeFleet },
            "readyFleet" to Route("BATTLESHIP") { ReadyFleet },
            "shootFleet" to Route("BATTLESHIP") { ShootFleet(it.getInt("cell")) },
            "word" to Route("WORD_DUEL") { SubmitWord(it.getString("text")) },
            "confirmWords" to Route("WORD_DUEL") { request ->
                val excluded = request.getJSONArray("excluded")
                ConfirmWords((0 until excluded.length()).map { excluded.getString(it) })
            },
            "doneWords" to Route("WORD_DUEL") { FinishWords },
            "tap" to Route("REACTION") { ReactionTap },
            "answer" to Route("QUIZ") { QuizAnswer(it.getInt("option")) }
        )

        val actions: Set<String> get() = routes.keys
    }
}
