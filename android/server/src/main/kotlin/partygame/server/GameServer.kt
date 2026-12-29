package partygame.server


import android.content.res.AssetManager
import android.graphics.Bitmap
import android.os.SystemClock
import fi.iki.elonen.NanoHTTPD
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONArray
import org.json.JSONObject
import partygame.lobby.LobbyPhase
import java.io.File
import partygame.lobby.Lobby
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class GameServer(private val assets: AssetManager, val address: String, administratorName: String, private val historyFile: File, private val checkpointFile: File, restore: Boolean = false, gameFactory: GameHostFactory) : NanoHTTPD(address, 8080) {
    private val lock = Any()
    private val requestLimits = LinkedHashMap<String, Pair<Long, Int>>()
    private val joinLimits = LinkedHashMap<String, Pair<Long, Int>>()

    private fun allowRequest(limits: LinkedHashMap<String, Pair<Long, Int>>, key: String, maximum: Int, window: Long): Boolean = synchronized(limits) {
        val now = SystemClock.elapsedRealtime()
        val previous = limits[key]
        val entry = if (previous == null || now - previous.first >= window) now to 0 else previous
        if (entry.second >= maximum) return@synchronized false
        limits[key] = entry.first to (entry.second + 1)
        while (limits.size > 512) limits.remove(limits.keys.first())
        true
    }
    private val stopping = java.util.concurrent.atomic.AtomicBoolean(false)
    private val assetPattern = Regex("/assets/[A-Za-z0-9._-]+\\.(js|css)")
    private val pagePaths = setOf("/", "/tv", "/play", "/host")
    private val roomId = UUID.randomUUID().toString()
    private var sequence = 0L
    private val commandResults = LinkedHashMap<String, Pair<String, String>>()
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val savedRoom = if (restore) {
        RoomStorage.read(checkpointFile) ?: error("Не удалось восстановить комнату")
    } else null
    private val lobby = Lobby(administratorName, saved = savedRoom?.lobby)
    private val gameHost = gameFactory.create(checkpointFile.parentFile, savedRoom?.gameState)
    private val registeredGames = gameHost.games
    private val gamesMetadata = JSONArray().apply {
        registeredGames.values.forEach { registered ->
            val descriptor = registered.descriptor
            put(JSONObject().put("id", descriptor.id).put("title", descriptor.title)
                .put("minimum", descriptor.minimum).put("maximum", descriptor.maximum).put("rounds", descriptor.rounds))
        }
    }
    private val emptyHistory = JSONArray()
    private val administratorActions = setOf("selectGame", "lock", "kick", "start", "next", "reset", "pause", "resume", "skip", "music")
    private val gameCommands = GameCommandRouter(registeredGames)
    private var selectedMode = savedRoom?.mode?.takeIf { it in registeredGames } ?: gameHost.defaultMode
    private fun selectedGame() = requireNotNull(registeredGames[selectedMode]) { "Нет доступной игры" }
    private var privateSequence = 0L
    private var lastPublish = 0L
    private var musicEnabled = savedRoom?.musicEnabled ?: true
    private var musicVolume = savedRoom?.musicVolume ?: 35
    private var recordedGame = savedRoom?.recordedGame.orEmpty()
    private val history = runCatching {
        val stored = JSONArray(historyFile.readText())
        JSONArray().apply {
            for (index in 0 until stored.length()) {
                val entry = stored.optJSONObject(index) ?: continue
                val mode = entry.optString("mode")
                if (mode in registeredGames) {
                    put(entry)
                    if (length() > 30) remove(0)
                }
            }
        }
    }.getOrElse { JSONArray() }
    private val sessions = lobby.checkpoint().members.associate { it.player.id to it.session }.toMutableMap()
    private val lastSeen = mutableMapOf<String, Long>()
    val roomCode = savedRoom?.roomCode ?: (1000 + SecureRandom().nextInt(9000)).toString()
    private var lastSave = 0L
    private var roomDirty = true
    private var persistenceEnabled = true
    val hostSession = lobby.hostSession
    private val authorizedSockets = java.util.concurrent.ConcurrentHashMap.newKeySet<WebSocket>()
    private val push = object : WebSocketServer(InetSocketAddress(address, 8081), 2, listOf(org.java_websocket.drafts.Draft_6455(emptyList<org.java_websocket.extensions.IExtension>(), 8192))) {
        override fun onOpen(connection: WebSocket, handshake: ClientHandshake) {
            val origin = handshake.getFieldValue("Origin")
            if (origin != "http://$address:8080" || connections.size > 64) connection.close(1008, "Invalid origin")
            else synchronized(lock) {
                if (stopping.get()) connection.close(1001, "Server stopping")
                else {
                    authorizedSockets.add(connection)
                    connection.send(state().toString())
                }
            }
        }
        override fun onClose(connection: WebSocket, code: Int, reason: String, remote: Boolean) { authorizedSockets.remove(connection) }
        override fun onMessage(connection: WebSocket, message: String) { connection.close(1008, "Read-only connection") }
        override fun onError(connection: WebSocket?, error: Exception) = Unit
        override fun onStart() = Unit
    }

    fun launch() {
        check(!stopping.get()) { "Сервер остановлен" }
        start(SOCKET_READ_TIMEOUT, false)
        try {
            push.connectionLostTimeout = 30
            push.start()
            saveRoom(true)
            scheduleNextTick(0)
        } catch (error: Exception) { shutdown(); throw error }
    }

    private fun scheduleNextTick(delayMillis: Long) {
        if (stopping.get() || scheduler.isShutdown) return
        try {
            scheduler.schedule({
                var nextDelay = 1000L
                try {
                    synchronized(lock) {
                        if (stopping.get()) return@synchronized
                        val game = registeredGames[selectedMode]
                        val changed = game?.tick() == true
                        if (game != null) roomDirty = true
                        if (changed || SystemClock.elapsedRealtime() - lastPublish >= 1000) publish()
                        if (game != null) nextDelay = 50L
                    }
                } catch (_: Exception) {
                    nextDelay = 50L
                } finally {
                    scheduleNextTick(nextDelay)
                }
            }, delayMillis, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            if (!scheduler.isShutdown) throw IllegalStateException("Не удалось запланировать обновление комнаты")
        }
    }

    fun flushCheckpoint() = synchronized(lock) { saveRoom(true) }

    fun discardRoom() = synchronized(lock) { persistenceEnabled = false; RoomStorage.delete(checkpointFile) }

    private fun saveRoom(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!persistenceEnabled || !force && (!roomDirty || now - lastSave < 3000)) return
        RoomStorage.write(checkpointFile, RoomRecord(roomCode, lobby.checkpoint(), selectedMode, musicEnabled, musicVolume, recordedGame, gameHost.checkpoint()))
        lastSave = now
        roomDirty = false
    }

    fun shutdown() {
        if (!stopping.compareAndSet(false, true)) return
        scheduler.shutdownNow()
        try {
            synchronized(lock) { runCatching { saveRoom(true) } }
        } finally {
            try {
                stop()
            } finally {
                try {
                    runCatching { push.stop(1000) }
                } finally {
                    synchronized(lock) {
                        commandResults.clear()
                        gameHost.close()
                    }
                }
            }
        }
    }

    override fun serve(session: IHTTPSession): Response {
        if (stopping.get()) return json(JSONObject().put("error", "Сервер остановлен"), Response.Status.SERVICE_UNAVAILABLE)
        if (!allowRequest(requestLimits, session.remoteIpAddress, 180, 60000L)) return json(JSONObject().put("error", "Слишком много запросов"), Response.Status.lookup(429) ?: Response.Status.FORBIDDEN)
        return try {
            when {
                session.method == Method.GET && session.uri in pagePaths ->
                    asset("index.html", "text/html; charset=utf-8")
                session.method == Method.GET && assetPattern.matches(session.uri) ->
                    asset(session.uri.removePrefix("/"), if (session.uri.endsWith(".js")) "application/javascript; charset=utf-8" else "text/css; charset=utf-8")
                session.method == Method.GET && session.uri == "/music/lobby.mp3" ->
                    audioAsset(session.uri.removePrefix("/"))
                session.method == Method.GET && session.uri == "/qr" -> qr()
                session.method == Method.GET && session.uri == "/api/clock" ->
                    json(JSONObject().put("serverNow", SystemClock.elapsedRealtime()).put("roomId", roomId))
                session.method == Method.GET && session.uri == "/api/state" ->
                    synchronized(lock) {
                        if (stopping.get()) json(JSONObject().put("error", "Сервер остановлен"), Response.Status.SERVICE_UNAVAILABLE)
                        else json(state())
                    }
                session.method == Method.POST && session.uri == "/api/command" -> {
                    val origin = session.headers["origin"]
                    require(origin == null || origin == "http://$address:8080") { "Недопустимый источник" }
                    val length = session.headers["content-length"]?.toIntOrNull() ?: -1
                    require(length in 1..8192) { "Недопустимый запрос" }
                    val request = JSONObject(readUtf8Body(session.inputStream, length))
                    val action = request.opt("action")
                    require(action is String && action.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,63}"))) { "Недопустимая команда" }
                    if (action == "join") {
                        require(request.opt("code") is String && request.optString("code").matches(Regex("[0-9]{4}"))) { "Недопустимый код комнаты" }
                        require(request.opt("name") is String && request.optString("name").length in 1..80) { "Недопустимое имя" }
                        if (request.optString("code") != roomCode && !allowRequest(joinLimits, session.remoteIpAddress, 5, 60000L)) return json(JSONObject().put("error", "Слишком много попыток подключения"), Response.Status.lookup(429) ?: Response.Status.FORBIDDEN)
                    } else {
                        require(request.opt("id") is String && request.optString("id").length in 1..128 && request.opt("token") is String && request.optString("token").length in 1..256) { "Недопустимая сессия" }
                    }
                    val result = synchronized(lock) {
                        check(!stopping.get()) { "Сервер остановлен" }
                        if (request.optString("action") == "private") return@synchronized privateState(request)
                        val commandId = request.optString("commandId")
                        require(commandId.isEmpty() || commandId.matches(Regex("[A-Za-z0-9-]{1,80}"))) { "Недопустимый идентификатор команды" }
                        val cacheKey = request.optString("id") + ":" + request.optString("token") + ":" + commandId
                        val fingerprint = request.toString()
                        if (commandId.isNotEmpty()) commandResults[cacheKey]?.let { cached ->
                            require(cached.first == fingerprint) { "Повторный идентификатор команды" }
                            return@synchronized JSONObject(cached.second).put("state", state())
                        }
                        roomDirty = true
                        val response = command(request)
                        val snapshot = state()
                        if (request.optString("action") != "reconnect") runCatching { saveRoom(true) }
                        response.put("state", snapshot)
                        val privateActions = registeredGames[selectedMode]?.privateUpdateActions.orEmpty()
                        if (request.optString("action") in privateActions || request.optString("action") == "reconnect" && privateActions.isNotEmpty()) {
                            response.put("personal", privateState(request))
                        }
                        if (commandId.isNotEmpty()) {
                            commandResults[cacheKey] = fingerprint to response.toString()
                            while (commandResults.size > 256) commandResults.remove(commandResults.keys.first())
                        }
                        broadcastState(snapshot)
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

    private fun privateState(request: JSONObject): JSONObject {
        val session = sessions[request.getString("id")]
        require(session != null && java.security.MessageDigest.isEqual(session.token.toByteArray(Charsets.UTF_8), request.optString("token").toByteArray(Charsets.UTF_8))) { "Сессия недействительна" }
        val personal = gameHost.privateState(session.playerId) ?: return JSONObject()
        return personal.put("privateSequence", ++privateSequence).put("roomId", roomId)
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
        if (action in gameCommands.settingsActions || action in administratorActions) {
            require(id == hostSession.playerId) { "Только администратор" }
        }
        when (action) {
            "reconnect" -> lobby.reconnect(session)
            "leave" -> { lobby.leave(session); sessions.remove(id); lastSeen.remove(id) }

            "selectGame" -> {
                check(lobby.snapshot().phase == LobbyPhase.WAITING)
                val choice = request.getString("mode")
                require(choice in registeredGames)
                selectedMode = choice
            }
            in gameCommands.settingsActions -> {
                check(lobby.snapshot().phase == LobbyPhase.WAITING)
                gameCommands.configure(selectedMode, action, request)
            }
            "lock" -> lobby.setLocked(session, request.getBoolean("locked"))
            "kick" -> {
                val target = request.getString("playerId")
                lobby.kick(session, target)
                sessions.remove(target)
                lastSeen.remove(target)
            }
            "pause" -> selectedGame().session.pause()
            "resume" -> selectedGame().session.resume()
            "skip" -> selectedGame().session.skip()
            "music" -> {
                musicEnabled = request.getBoolean("enabled")
                musicVolume = request.getInt("volume").coerceIn(0, 100)
            }
            "start" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                val connected = lobby.snapshot().players.filter { it.connected }
                val game = selectedGame()
                require(connected.size in game.descriptor.minimum..game.descriptor.maximum) { "Неподходящее количество игроков" }
                lobby.start(session)
                game.start(connected.associate { it.id to it.name })
            }
            in gameCommands.actions -> gameCommands.execute(selectedMode, action, id, request)
            "next" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                selectedGame().session.next()
            }
            "reset" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                val game = selectedGame()
                check(game.active) { "Игра не запущена" }
                lobby.finish(session)
                game.session.reset()
            }
            else -> error("Неизвестная команда")
        }
        return JSONObject().put("ok", true)
    }

    private fun expireDisconnected() {
        val now = SystemClock.elapsedRealtime()
        val iterator = lastSeen.entries.iterator()
        while (iterator.hasNext()) {
            val (id, seen) = iterator.next()
            if (now - seen > 30_000) {
                sessions[id]?.let { lobby.disconnect(it) }
                roomDirty = true
                iterator.remove()
            }
        }
    }

    private fun publish() = synchronized(lock) {
        lastPublish = SystemClock.elapsedRealtime()
        if (push.connections.isEmpty() && registeredGames[selectedMode] == null) {
            expireDisconnected()
            runCatching { saveRoom(false) }
            return@synchronized
        }
        val snapshot = state()
        runCatching { saveRoom(false) }
        broadcastState(snapshot)
    }

    private fun broadcastState(snapshot: JSONObject) {
        val connections = push.connections
        if (connections.isEmpty()) return
        var message: String? = null
        for (connection in connections) {
            if (!connection.isOpen || connection.hasBufferedData() || connection !in authorizedSockets) continue
            val payload = message ?: snapshot.toString().also { message = it }
            runCatching { connection.send(payload) }
        }
    }

    private fun state(): JSONObject {
        expireDisconnected()
        val game = gameHost.state(lobby.snapshot().players)
        val phase = game.getString("phase")
        val activeGameId = game.getString("gameId")
        val total = game.getInt("total")
        val players = game.getJSONArray("players")
        if (phase == "RESULTS" && recordedGame != activeGameId) {
            val entry = JSONObject().put("gameId", activeGameId).put("date", System.currentTimeMillis())
                .put("mode", selectedMode).put("rounds", total).put("players", players)
            history.put(entry)
            while (history.length() > 30) history.remove(0)
            runCatching {
                val temporary = File(historyFile.parentFile, historyFile.name + ".tmp")
                temporary.writeText(history.toString())
                check(temporary.renameTo(historyFile))
            }.onSuccess { recordedGame = activeGameId }
                .onFailure { history.remove(history.length() - 1) }
        }
        return game.put("mode", selectedMode).put("games", gamesMetadata)
            .put("locked", lobby.locked).put("musicEnabled", musicEnabled).put("musicVolume", musicVolume)
            .put("history", if (phase == "LOBBY") history else emptyHistory)
            .put("serverNow", SystemClock.elapsedRealtime()).put("type", "state").put("roomId", roomId)
            .put("sequence", ++sequence).put("code", roomCode).put("joinUrl", "http://$address:8080/play")
    }

    private fun asset(path: String, mime: String): Response {
        val stream = assets.open(path, AssetManager.ACCESS_STREAMING)
        val response = try {
            val length = assets.openFd(path).use { it.length }
            if (length >= 0) newFixedLengthResponse(Response.Status.OK, mime, stream, length)
            else newChunkedResponse(Response.Status.OK, mime, stream)
        } catch (_: java.io.IOException) {
            newChunkedResponse(Response.Status.OK, mime, stream)
        }
        return response.apply {
            addHeader("Cache-Control", if (path == "index.html") "no-cache" else if (path.startsWith("assets/")) "public, max-age=31536000, immutable" else "public, max-age=3600")
            addHeader("X-Content-Type-Options", "nosniff")
        }
    }

    private fun audioAsset(path: String): Response = asset(path, "audio/mpeg")

    private val qrBytes: ByteArray by lazy {
        val matrix = RoomInvitation.matrix(address, roomCode)
        val pixels = IntArray(matrix.width * matrix.height) { index -> if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt() }
        val bitmap = Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        try {
            ByteArrayOutputStream().use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                stream.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun qr(): Response {
        val bytes = qrBytes
        return newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun json(body: JSONObject, status: Response.Status = Response.Status.OK): Response =
        body.toString().toByteArray(Charsets.UTF_8).let { bytes ->
        newFixedLengthResponse(status, "application/json; charset=utf-8", ByteArrayInputStream(bytes), bytes.size.toLong())
        }.apply {
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
        }
}
