package partygame.server

import org.json.JSONArray
import org.json.JSONObject
import partygame.game.PartyCommandRequest
import partygame.game.RegisteredGame

internal class GameCommandRouter(private val games: Map<String, RegisteredGame>) {
    val settingsActions: Set<String> get() = games.values.flatMap { it.settingsActions.keys }.toSet()
    val actions: Set<String> get() = games.values.flatMap { it.commands.keys }.toSet()

    fun execute(mode: String, action: String, id: String, request: JSONObject): Boolean {
        if (action !in actions) return false
        val game = games.getValue(mode)
        val decode = requireNotNull(game.commands[action]) { "Команда недоступна для выбранной игры" }
        game.execute(PartyCommandRequest(id, request.getString("gameId"), request.getInt("round"), decode(request.toPayload())))
        return true
    }

    fun configure(mode: String, action: String, request: JSONObject) {
        val game = games.getValue(mode)
        val decode = requireNotNull(game.settingsActions[action]) { "Настройки недоступны для выбранной игры" }
        game.configure(decode(request.toPayload()))
    }

    private fun JSONObject.toPayload(): Map<String, Any?> = keys().asSequence().associateWith { key ->
        unwrap(get(key))
    }

    private fun unwrap(value: Any?): Any? = when (value) {
        JSONObject.NULL -> null
        is JSONObject -> value.toPayload()
        is JSONArray -> (0 until value.length()).map { unwrap(value.get(it)) }
        else -> value
    }
}
