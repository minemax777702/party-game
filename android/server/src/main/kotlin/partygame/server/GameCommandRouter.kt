package partygame.server

import org.json.JSONObject
import partygame.game.*

internal class GameCommandRouter(private val party: PartyMatch, private val quiz: Quiz) {
    fun execute(action: String, id: String, request: JSONObject): Boolean {
        when (action) {
            "arrangeFleet" -> {
                val ships = request.getJSONArray("ships")
                require(ships.length() <= 10)
                party.arrangeFleet(id,request.getString("gameId"),request.getInt("round"),(0 until ships.length()).map { index ->
                    val ship = ships.getJSONArray(index)
                    require(ship.length() in 1..4)
                    (0 until ship.length()).map { ship.getInt(it) }
                })
            }
            "randomizeFleet" -> party.randomizeFleet(id,request.getString("gameId"),request.getInt("round"))
            "readyFleet" -> party.readyFleet(id,request.getString("gameId"),request.getInt("round"))
            "shootFleet" -> party.shootFleet(id,request.getString("gameId"),request.getInt("round"),request.getInt("cell"))
            "word" -> party.word(id, request.getString("gameId"), request.getInt("round"), request.getString("text"))
            "confirmWords" -> {
                val excluded = request.getJSONArray("excluded")
                party.confirmWords(id, request.getString("gameId"), request.getInt("round"),
                    (0 until excluded.length()).map { excluded.getString(it) })
            }
            "doneWords" -> party.doneWords(id, request.getString("gameId"), request.getInt("round"))
            "tap" -> party.tap(id, request.getString("gameId"), request.getInt("round"))
            "answer" -> quiz.answer(id, request.getInt("round"), request.getInt("option"), request.getString("gameId"))
            else -> return false
        }
        return true
    }

    companion object {
        val actions = setOf("arrangeFleet", "randomizeFleet", "readyFleet", "shootFleet", "word", "confirmWords", "doneWords", "tap", "answer")
    }
}
