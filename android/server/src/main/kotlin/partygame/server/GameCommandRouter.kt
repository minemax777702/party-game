package partygame.server

import org.json.JSONObject
import partygame.game.*

internal class GameCommandRouter(private val party: PartyMatch, private val quiz: Quiz) {
    fun execute(action: String, id: String, request: JSONObject): Boolean {
        when (action) {
            "arrangeFleet" -> {
                val ships = request.getJSONArray("ships")
                require(ships.length() <= 10)
                party.execute(id,request.getString("gameId"),request.getInt("round"), ArrangeFleet((0 until ships.length()).map { index ->
                    val ship = ships.getJSONArray(index)
                    require(ship.length() in 1..4)
                    (0 until ship.length()).map { ship.getInt(it) }
                }))
            }
            "randomizeFleet" -> party.execute(id,request.getString("gameId"),request.getInt("round"), RandomizeFleet)
            "readyFleet" -> party.execute(id,request.getString("gameId"),request.getInt("round"), ReadyFleet)
            "shootFleet" -> party.execute(id,request.getString("gameId"),request.getInt("round"), ShootFleet(request.getInt("cell")))
            "word" -> party.execute(id, request.getString("gameId"), request.getInt("round"), SubmitWord(request.getString("text")))
            "confirmWords" -> {
                val excluded = request.getJSONArray("excluded")
                party.execute(id, request.getString("gameId"), request.getInt("round"), ConfirmWords((0 until excluded.length()).map { excluded.getString(it) }))
            }
            "doneWords" -> party.execute(id, request.getString("gameId"), request.getInt("round"), FinishWords)
            "tap" -> party.execute(id, request.getString("gameId"), request.getInt("round"), ReactionTap)
            "answer" -> quiz.answer(id, request.getInt("round"), request.getInt("option"), request.getString("gameId"))
            else -> return false
        }
        return true
    }

    companion object {
        val actions = setOf("arrangeFleet", "randomizeFleet", "readyFleet", "shootFleet", "word", "confirmWords", "doneWords", "tap", "answer")
    }
}
