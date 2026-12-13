package partygame.server

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import fi.iki.elonen.NanoHTTPD
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONArray
import org.json.JSONObject
import partygame.game.Quiz
import partygame.game.QuizPhase
import partygame.game.sampleQuestions
import partygame.lobby.Lobby
import partygame.lobby.PlayerSession
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class GameServer(private val assets: AssetManager, val address: String, administratorName: String) : NanoHTTPD(address, 8080) {
    private val lock = Any()
    private val roomId = UUID.randomUUID().toString()
    private var sequence = 0L
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val lobby = Lobby(administratorName)
    private val quiz = Quiz(sampleQuestions(), SystemClock::elapsedRealtime)
    private val sessions = mutableMapOf(lobby.hostSession.playerId to lobby.hostSession)
    private val lastSeen = mutableMapOf<String, Long>()
    val roomCode = (1000 + SecureRandom().nextInt(9000)).toString()
    val hostSession = lobby.hostSession
    private val push = object : WebSocketServer(InetSocketAddress(address, 8081)) {
        override fun onOpen(connection: WebSocket, handshake: ClientHandshake) {
            val origin = handshake.getFieldValue("Origin")
            if (origin != "http://$address:8080") connection.close(1008, "Invalid origin")
            else synchronized(lock) { connection.send(state().toString()) }
        }
        override fun onClose(connection: WebSocket, code: Int, reason: String, remote: Boolean) = Unit
        override fun onMessage(connection: WebSocket, message: String) = Unit
        override fun onError(connection: WebSocket?, error: Exception) = Unit
        override fun onStart() = Unit
    }

    fun launch() {
        start(SOCKET_READ_TIMEOUT, false)
        try {
            push.start()
            scheduler.scheduleAtFixedRate({ runCatching { publish() } }, 0, 1, TimeUnit.SECONDS)
        } catch (error: Exception) { shutdown(); throw error }
    }

    fun shutdown() {
        scheduler.shutdownNow()
        stop()
        runCatching { push.stop(1000) }
    }

    override fun serve(session: IHTTPSession): Response {
        return try {
            when {
                session.method == Method.GET && session.uri in listOf("/", "/tv", "/play", "/host") ->
                    asset("index.html", "text/html; charset=utf-8")
                session.method == Method.GET && session.uri.matches(Regex("/assets/[A-Za-z0-9._-]+\\.(js|css)")) ->
                    asset(session.uri.removePrefix("/"), if (session.uri.endsWith(".js")) "application/javascript; charset=utf-8" else "text/css; charset=utf-8")
                session.method == Method.GET && session.uri in listOf("/music/lobby.wav", "/music/question.wav", "/music/results.wav") ->
                    audioAsset(session.uri.removePrefix("/"))
                session.method == Method.GET && session.uri == "/qr" -> qr()
                session.method == Method.GET && session.uri == "/api/state" ->
                    synchronized(lock) { json(state()) }
                session.method == Method.POST && session.uri == "/api/command" -> {
                    val origin = session.headers["origin"]
                    require(origin == null || origin == "http://$address:8080") { "Недопустимый источник" }
                    val length = session.headers["content-length"]?.toIntOrNull() ?: -1
                    require(length in 1..8192) { "Недопустимый запрос" }
                    val request = JSONObject(readUtf8Body(session.inputStream, length))
                    val result = synchronized(lock) {
                        val response = command(request)
                        val snapshot = state()
                        response.put("state", snapshot)
                        runCatching { push.broadcast(snapshot.toString()) }
                        response
                    }
                    json(result)
                }
                else -> json(JSONObject().put("error", "Страница не найдена"), Response.Status.NOT_FOUND)
            }
        } catch (error: Exception) {
            json(JSONObject().put("error", error.message ?: "Ошибка запроса"), Response.Status.BAD_REQUEST)
        }
    }

    private fun command(request: JSONObject): JSONObject {
        expireDisconnected()
        val action = request.getString("action")
        if (action == "join") {
            require(request.optString("code") == roomCode) { "Неверный код комнаты" }
            val session = lobby.join(request.getString("name"))
            sessions[session.playerId] = session
            lastSeen[session.playerId] = SystemClock.elapsedRealtime()
            return JSONObject().put("id", session.playerId).put("token", session.token)
        }
        val id = request.getString("id")
        val session = sessions[id]
        require(session != null && session.token == request.optString("token")) { "Сессия недействительна" }
        if (id != hostSession.playerId) {
            lastSeen[id] = SystemClock.elapsedRealtime()
            lobby.reconnect(session)
        }
        when (action) {
            "reconnect" -> lobby.reconnect(session)
            "leave" -> { lobby.leave(session); sessions.remove(id); lastSeen.remove(id) }
            "start" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                val players = lobby.start(session).players.filter { it.connected }.map { it.id }.toSet()
                quiz.start(players)
            }
            "answer" -> quiz.answer(id, request.getInt("round"), request.getInt("option"))
            "next" -> {
                require(id == hostSession.playerId) { "Только хост" }
                quiz.next()
            }
            "reset" -> {
                require(id == hostSession.playerId) { "Только хост" }
                check(quiz.view().phase != QuizPhase.LOBBY) { "Игра не запущена" }
                lobby.finish(session)
                quiz.reset()
            }
            else -> error("Неизвестная команда")
        }
        return JSONObject().put("ok", true)
    }

    private fun expireDisconnected() {
        val now = SystemClock.elapsedRealtime()
        for ((id, seen) in lastSeen) {
            if (now - seen > 30_000) sessions[id]?.let { lobby.disconnect(it) }
        }
    }

    private fun publish() = synchronized(lock) {
        if (push.connections.isNotEmpty()) push.broadcast(state().toString())
    }

    private fun state(): JSONObject {
        expireDisconnected()
        val game = quiz.view()
        val players = JSONArray()
        for (player in lobby.snapshot().players) {
            players.put(JSONObject().put("id", player.id).put("name", player.name)
                .put("host", player.isHost).put("connected", player.connected).put("score", if (game.phase == QuizPhase.QUESTION) JSONObject.NULL else game.scores[player.id] ?: 0)
                .put("answered", player.id in game.answered))
        }
        return JSONObject().put("type", "state").put("roomId", roomId).put("sequence", ++sequence).put("phase", game.phase.name).put("round", game.round)
            .put("total", game.total).put("question", game.question ?: JSONObject.NULL)
            .put("options", JSONArray(game.options)).put("correct", game.correct ?: JSONObject.NULL)
            .put("remaining", game.remainingMillis).put("players", players).put("code", roomCode)
            .put("joinUrl", "http://$address:8080/play")
    }

    private fun asset(path: String, mime: String): Response {
        val bytes = assets.open(path).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    private fun audioAsset(path: String): Response {
        val bytes = assets.open(path).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, "audio/wav", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "public, max-age=3600")
        }
    }

    private fun qr(): Response {
        val matrix = QRCodeWriter().encode("http://$address:8080/play", BarcodeFormat.QR_CODE, 256, 256)
        val pixels = IntArray(256 * 256) { index -> if (matrix[index % 256, index / 256]) 0xff000000.toInt() else 0xffffffff.toInt() }
        val bitmap = Bitmap.createBitmap(pixels, 256, 256, Bitmap.Config.ARGB_8888)
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        val bytes = stream.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    private fun json(body: JSONObject, status: Response.Status = Response.Status.OK): Response =
        body.toString().toByteArray(Charsets.UTF_8).let { bytes ->
        newFixedLengthResponse(status, "application/json; charset=utf-8", ByteArrayInputStream(bytes), bytes.size.toLong())
        }.apply {
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
        }
}
