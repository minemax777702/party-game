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
import partygame.game.QuestionBank
import partygame.game.GameSettings
import java.io.File
import partygame.lobby.Lobby
import partygame.lobby.PlayerSession
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class GameServer(private val assets: AssetManager, val address: String, administratorName: String, private val historyFile: File, private val checkpointFile: File, restore: Boolean = false) : NanoHTTPD(address, 8080) {
    private val lock = Any()
    private val roomId = UUID.randomUUID().toString()
    private var sequence = 0L
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val saved = if (restore) RoomStorage.read(checkpointFile) ?: error("Не удалось восстановить комнату") else null
    private val lobby = Lobby(administratorName, saved = saved?.lobby)
    private val bank = QuestionBank.all()
    private val quiz = Quiz(bank, SystemClock::elapsedRealtime).apply { saved?.quiz?.let(::restore) }
    private var musicEnabled = saved?.musicEnabled ?: true
    private var musicVolume = saved?.musicVolume ?: 35
    private var recordedGame = saved?.recordedGame.orEmpty()
    private val history = runCatching { JSONArray(historyFile.readText()) }.getOrElse { JSONArray() }
    private val sessions = lobby.checkpoint().members.associate { it.player.id to it.session }.toMutableMap()
    private val lastSeen = mutableMapOf<String, Long>()
    val roomCode = saved?.roomCode ?: (1000 + SecureRandom().nextInt(9000)).toString()
    private var lastSave = 0L
    private var persistenceEnabled = true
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
            saveRoom(true)
            scheduler.scheduleAtFixedRate({ runCatching { publish() } }, 0, 1, TimeUnit.SECONDS)
        } catch (error: Exception) { shutdown(); throw error }
    }

    fun discardRoom() = synchronized(lock) { persistenceEnabled = false; RoomStorage.delete(checkpointFile) }

    private fun saveRoom(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!persistenceEnabled || !force && now - lastSave < 3000) return
        RoomStorage.write(checkpointFile, RoomCheckpoint(roomCode, lobby.checkpoint(), quiz.checkpoint(), musicEnabled, musicVolume, recordedGame))
        lastSave = now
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
                        if (request.optString("action") != "reconnect") runCatching { saveRoom(true) }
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
            val session = lobby.join(request.getString("name"), request.optInt("avatar", 0))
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
        if (action in setOf("configure", "lock", "kick", "start", "next", "reset", "pause", "resume", "skip", "music")) {
            require(id == hostSession.playerId) { "Только администратор" }
        }
        when (action) {
            "reconnect" -> lobby.reconnect(session)
            "leave" -> { lobby.leave(session); sessions.remove(id); lastSeen.remove(id) }
            "configure" -> {
                quiz.configure(GameSettings(request.getInt("rounds"), request.getInt("seconds"),
                    request.getString("category"), request.getString("difficulty"),
                    request.getBoolean("speedBonus"), request.getBoolean("streakBonus"), request.getBoolean("automatic")))
            }
            "lock" -> lobby.setLocked(session, request.getBoolean("locked"))
            "kick" -> {
                val target = request.getString("playerId")
                lobby.kick(session, target)
                sessions.remove(target)
                lastSeen.remove(target)
            }
            "pause" -> quiz.pause()
            "resume" -> quiz.resume()
            "skip" -> quiz.skip()
            "music" -> {
                musicEnabled = request.getBoolean("enabled")
                musicVolume = request.getInt("volume").coerceIn(0, 100)
            }
            "start" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                val players = lobby.start(session).players.filter { it.connected }.map { it.id }.toSet()
                quiz.start(players)
            }
            "answer" -> quiz.answer(id, request.getInt("round"), request.getInt("option"), request.getString("gameId"))
            "next" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                quiz.next()
            }
            "reset" -> {
                require(id == hostSession.playerId) { "Только администратор" }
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
        val snapshot = state()
        runCatching { saveRoom(false) }
        if (push.connections.isNotEmpty()) push.broadcast(snapshot.toString())
    }

    private fun state(): JSONObject {
        expireDisconnected()
        val game = quiz.view()
        val players = JSONArray()
        val config = game.settings
        for (player in lobby.snapshot().players) {
            players.put(JSONObject().put("id", player.id).put("name", player.name)
                .put("host", player.isHost).put("connected", player.connected).put("avatar", player.avatar)
                .put("participating", player.id in game.stats)
                .put("score", if (game.phase == QuizPhase.QUESTION) JSONObject.NULL else game.scores[player.id] ?: 0)
                .put("answered", player.id in game.answered).apply {
                    if (game.phase in listOf(QuizPhase.REVEAL, QuizPhase.RESULTS)) {
                        val stat = game.stats[player.id]
                        val result = game.results[player.id]
                        put("correctCount", stat?.correct ?: 0).put("bestStreak", stat?.bestStreak ?: 0)
                        put("fastest", stat?.fastest ?: JSONObject.NULL)
                        put("result", result?.let { JSONObject().put("option", it.option).put("correct", it.correct).put("points", it.points).put("millis", it.millis) } ?: JSONObject.NULL)
                    }
                })
        }
        if (game.phase == QuizPhase.RESULTS && recordedGame != game.gameId) {
            val entry = JSONObject().put("gameId", game.gameId).put("date", System.currentTimeMillis())
                .put("rounds", game.total).put("players", players)
            history.put(entry)
            while (history.length() > 30) history.remove(0)
            runCatching {
                val temporary = File(historyFile.parentFile, historyFile.name + ".tmp")
                temporary.writeText(history.toString())
                check(temporary.renameTo(historyFile))
            }.onSuccess { recordedGame = game.gameId }
                .onFailure { history.remove(history.length() - 1) }
        }
        val counts = JSONObject()
        for (category in QuestionBank.categories.keys) {
            val difficulties = JSONObject()
            for (difficulty in listOf("mixed", "easy", "medium", "hard")) {
                difficulties.put(difficulty, quiz.available(config.copy(category = category, difficulty = difficulty)))
            }
            counts.put(category, difficulties)
        }
        return JSONObject().put("gameId", game.gameId).put("paused", game.paused)
            .put("category", game.category ?: JSONObject.NULL).put("explanation", game.explanation ?: JSONObject.NULL)
            .put("locked", lobby.locked).put("musicEnabled", musicEnabled).put("musicVolume", musicVolume)
            .put("settings", JSONObject().put("rounds", config.rounds).put("seconds", config.seconds)
                .put("category", config.category).put("difficulty", config.difficulty).put("speedBonus", config.speedBonus)
                .put("streakBonus", config.streakBonus).put("automatic", config.automatic))
            .put("categories", JSONObject(QuestionBank.categories)).put("counts", counts)
            .put("history", if (game.phase == QuizPhase.LOBBY) history else JSONArray())
            .put("type", "state").put("roomId", roomId).put("sequence", ++sequence).put("phase", game.phase.name).put("round", game.round)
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
