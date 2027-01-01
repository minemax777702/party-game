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
import partygame.game.GamePackageSupport
import partygame.game.GamePackageLimits
import partygame.game.GameMedia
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
    private val requestLimits = RequestLimits(180, 60_000, SystemClock::elapsedRealtime)
    private val joinLimits = RequestLimits(5, 60_000, SystemClock::elapsedRealtime)
    private val socketLimits = RequestLimits(30, 60_000, SystemClock::elapsedRealtime)
    private val expectedOrigin = "http://$address:8080"
    private val identifierPattern = Regex("[A-Za-z0-9-]{1,128}")
    private val tokenPattern = Regex("[a-f0-9]{64}")
    private val commandIdPattern = Regex("[A-Za-z0-9-]{1,80}")
    private val actionPattern = Regex("[A-Za-z][A-Za-z0-9_-]{0,63}")

    init {
        setAsyncRunner(object : DefaultAsyncRunner() {
            @Synchronized
            override fun exec(clientHandler: ClientHandler) {
                if (running.size >= 64) clientHandler.close()
                else super.exec(clientHandler)
            }
        })
    }
    private val stopping = java.util.concurrent.atomic.AtomicBoolean(false)
    private val assetPattern = Regex("/assets/[A-Za-z0-9._-]+\\.(js|css|ogg)")
    private val packageBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val mediaPattern = Regex("/game-media/([a-z0-9-]{1,64})/([a-f0-9]{32})")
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
            val peer = connection.remoteSocketAddress?.address?.hostAddress
            val rejection = when {
                origin != expectedOrigin -> "Origin rejected"
                handshake.getFieldValue("Host") != "${this@GameServer.address}:8081" -> "Host rejected"
                handshake.resourceDescriptor != "/" -> "Path rejected"
                peer == null -> "Peer unavailable"
                !socketLimits.allow(peer) -> "Connection rate exceeded"
                connections.size > 64 -> "Connection capacity exceeded"
                else -> null
            }
            if (rejection != null) connection.close(1008, rejection)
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
        override fun onMessage(connection: WebSocket, message: java.nio.ByteBuffer) { connection.close(1008, "Read-only connection") }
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
                        val activeGame = game?.takeIf { it.active }
                        val changed = activeGame?.tick() == true
                        if (activeGame != null) roomDirty = true
                        if (changed || SystemClock.elapsedRealtime() - lastPublish >= 1000) publish()
                        if (activeGame != null) nextDelay = 50L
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
        if (session.headers["host"] != "$address:8080") return json(JSONObject().put("error", "Недопустимый адрес"), Response.Status.FORBIDDEN)
        if (!requestLimits.allow(session.remoteIpAddress)) return limited("Слишком много запросов")
        return try {
            when {
                session.method == Method.GET && session.uri in pagePaths ->
                    asset("index.html", "text/html; charset=utf-8")
                session.method == Method.GET && assetPattern.matches(session.uri) ->
                    asset(session.uri.removePrefix("/"), when {
                        session.uri.endsWith(".js") -> "application/javascript; charset=utf-8"
                        session.uri.endsWith(".ogg") -> "audio/ogg"
                        else -> "text/css; charset=utf-8"
                    })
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
                session.method == Method.POST && session.uri == "/api/game-package" -> importGamePackage(session)
                (session.method == Method.GET || session.method == Method.HEAD) && mediaPattern.matches(session.uri) -> gameMedia(session)
                session.method == Method.POST && session.uri == "/api/command" -> {
                    val origin = session.headers["origin"]
                    require(origin == null || origin == expectedOrigin) { "Недопустимый источник" }
                    require(session.headers["transfer-encoding"] == null) { "Недопустимый запрос" }
                    require(session.headers["content-type"]?.substringBefore(';')?.trim()?.equals("application/json", true) == true) { "Ожидается JSON" }
                    val length = session.headers["content-length"]?.toIntOrNull() ?: -1
                    require(length in 1..8192) { "Недопустимый запрос" }
                    val body = readUtf8Body(session.inputStream, length)
                    checkJsonDepth(body)
                    val request = JSONObject(body)
                    require(!request.has("protocolVersion") || request.opt("protocolVersion") == 1) { "Несовместимая версия протокола" }
                    val action = request.opt("action")
                    require(action is String && actionPattern.matches(action)) { "Недопустимая команда" }
                    val rawCommandId = request.opt("commandId")
                    require(rawCommandId == null || rawCommandId is String && commandIdPattern.matches(rawCommandId)) { "Недопустимый идентификатор команды" }
                    val commandId = rawCommandId as? String ?: ""
                    if (action == "join") {
                        if (!joinLimits.allow(session.remoteIpAddress)) return limited("Слишком много попыток подключения")
                        require(request.opt("code") is String && request.getString("code") == roomCode) { "Неверный код комнаты" }
                        require(request.opt("name") is String && request.getString("name").trim().length in 1..24) { "Недопустимое имя" }
                        if (request.has("avatar")) require(request.opt("avatar") is Int && request.getInt("avatar") in 0..7) { "Недопустимый аватар" }
                    } else {
                        require(request.opt("id") is String && identifierPattern.matches(request.getString("id")) &&
                            request.opt("token") is String && tokenPattern.matches(request.getString("token"))) { "Недопустимая сессия" }
                    }
                    val result = synchronized(lock) {
                        check(!stopping.get()) { "Сервер остановлен" }
                        if (action != "join") authenticatedSession(request)
                        if (action == "private") return@synchronized privateState(request)
                        if (action == "history") {
                            require(request.getString("id") == hostSession.playerId) { "Только администратор" }
                            return@synchronized JSONObject().put("history", JSONArray(history.toString()))
                        }
                        val cacheKey = if (action == "join") "join:" + session.remoteIpAddress + ":" + commandId
                            else request.getString("id") + ":" + commandId
                        val fingerprint = body
                        val cacheable = commandId.isNotEmpty() && action != "reconnect" && action != "leave"
                        if (cacheable) commandResults[cacheKey]?.let { cached ->
                            require(cached.first == fingerprint) { "Повторный идентификатор команды" }
                            val response = JSONObject(cached.second)
                            if (action == "join") authenticatedSession(response)
                            return@synchronized attachState(response, action, request, state())
                        }
                        validateCommandFields(action, request)
                        val previousRevision = if (action == "reconnect") lobby.snapshot().revision else null
                        val response = command(request)
                        val changed = action != "reconnect" || lobby.snapshot().revision != previousRevision
                        if (changed) roomDirty = true
                        val snapshot = state()
                        if (action != "reconnect") runCatching { saveRoom(true) }
                        if (cacheable) {
                            commandResults[cacheKey] = fingerprint to response.toString()
                            while (commandResults.size > 256) commandResults.remove(commandResults.keys.first())
                        }
                        attachState(response, action, request, snapshot)
                        if (changed) broadcastState(snapshot)
                        response
                    }
                    json(result)
                }
                else -> json(JSONObject().put("error", "Страница не найдена"), Response.Status.NOT_FOUND)
            }
        } catch (error: Exception) {
            json(JSONObject().put("error", error.message?.takeIf { error is IllegalArgumentException || error is IllegalStateException } ?: "Ошибка запроса"), Response.Status.BAD_REQUEST)
        }
    }

    private fun importGamePackage(session: IHTTPSession): Response {
        val origin = session.headers["origin"]
        require(origin == null || origin == expectedOrigin) { "Недопустимый источник" }
        require(session.headers["transfer-encoding"] == null &&
            session.headers["content-type"]?.substringBefore(';')?.trim() == "application/octet-stream") { "Ожидается бинарный пакет" }
        val length = session.headers["content-length"]?.toLongOrNull() ?: -1
        require(length in 1..GamePackageLimits.MAX_ARCHIVE_BYTES) { "Пакет должен быть не больше 512 МБ" }
        val id = session.headers["x-party-id"].orEmpty()
        val token = session.headers["x-party-token"].orEmpty()
        val mode = session.headers["x-party-mode"].orEmpty()
        require(identifierPattern.matches(id) && tokenPattern.matches(token))
        val credentials = JSONObject().put("id", id).put("token", token)
        fun authorizedGame(): GamePackageSupport {
            check(!stopping.get()) { "Сервер остановлен" }
            require(authenticatedSession(credentials).playerId == hostSession.playerId) { "Только администратор" }
            check(lobby.snapshot().phase == LobbyPhase.WAITING && mode == selectedMode) { "Выбранная игра изменилась" }
            return selectedGame() as? GamePackageSupport ?: error("Игра не поддерживает импорт пакетов")
        }
        synchronized(lock) { authorizedGame() }
        check(packageBusy.compareAndSet(false, true)) { "Другой пакет уже загружается" }
        var temporary: File? = null
        try {
            val directory = requireNotNull(checkpointFile.parentFile)
            require(directory.usableSpace >= length + GamePackageLimits.DISK_RESERVE_BYTES) { "Недостаточно места для загрузки пакета" }
            val upload = File.createTempFile("party-package-", ".tmp", directory)
            temporary = upload
            upload.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val count = session.inputStream.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    require(count > 0) { "Загрузка прервана" }
                    output.write(buffer, 0, count)
                    remaining -= count
                }
            }
            return synchronized(lock) {
                val game = authorizedGame()
                upload.inputStream().use(game::importPackage)
                roomDirty = true
                val snapshot = state()
                runCatching { saveRoom(true) }
                broadcastState(snapshot)
                json(JSONObject().put("ok", true).put("state", snapshot))
            }
        } finally {
            temporary?.delete()
            packageBusy.set(false)
        }
    }

    private fun gameMedia(session: IHTTPSession): Response {
        val match = requireNotNull(mediaPattern.matchEntire(session.uri))
        val mode = match.groupValues[1]
        val id = match.groupValues[2]
        val resource: GameMedia = synchronized(lock) {
            if (mode != selectedMode) null else (registeredGames[mode] as? GamePackageSupport)?.media(id)
        } ?: return json(JSONObject().put("error", "Материал недоступен"), Response.Status.NOT_FOUND)
        val length = resource.file.length()
        if (length <= 0) return json(JSONObject().put("error", "Материал недоступен"), Response.Status.NOT_FOUND)
        var start = 0L
        var end = length - 1
        val range = session.headers["range"]
        if (range != null) {
            val bounds = Regex("bytes=([0-9]*)-([0-9]*)").matchEntire(range)
            val first = bounds?.groupValues?.get(1).orEmpty()
            val last = bounds?.groupValues?.get(2).orEmpty()
            val valid = bounds != null && (first.isNotEmpty() || last.isNotEmpty()) &&
                (first.isEmpty() || first.toLongOrNull() != null) && (last.isEmpty() || last.toLongOrNull() != null)
            if (valid) {
                if (first.isEmpty()) start = (length - (last.toLongOrNull() ?: 0)).coerceAtLeast(0)
                else {
                    start = first.toLong()
                    end = minOf(last.toLongOrNull() ?: end, end)
                }
            }
            if (!valid || start !in 0 until length || end < start) {
                val status = object : Response.IStatus {
                    override fun getRequestStatus() = 416
                    override fun getDescription() = "416 Range Not Satisfiable"
                }
                return newFixedLengthResponse(status, "text/plain", "").apply {
                    addHeader("Content-Range", "bytes */$length")
                }
            }
        }
        val stream = resource.file.inputStream()
        try {
            stream.channel.position(start)
            return newFixedLengthResponse(if (range == null) Response.Status.OK else Response.Status.PARTIAL_CONTENT,
                resource.mime, stream, end - start + 1).apply {
                addHeader("Accept-Ranges", "bytes")
                addHeader("Cache-Control", "no-store")
                addHeader("X-Content-Type-Options", "nosniff")
                if (range != null) addHeader("Content-Range", "bytes $start-$end/$length")
            }
        } catch (failure: Exception) {
            stream.close()
            throw failure
        }
    }

    private fun limited(message: String): Response =
        json(JSONObject().put("error", message), object : Response.IStatus {
            override fun getRequestStatus() = 429
            override fun getDescription() = "429 Too Many Requests"
        }).apply { addHeader("Retry-After", "60") }

    private fun authenticatedSession(request: JSONObject): partygame.lobby.PlayerSession {
        val session = sessions[request.getString("id")]
        require(session != null && session.token == request.optString("token")) { "Сессия недействительна" }
        return session
    }

    private fun validateCommandFields(action: String, request: JSONObject) {
        when (action) {
            "lock" -> require(request.opt("locked") is Boolean) { "Недопустимое значение блокировки" }
            "kick" -> require(request.opt("playerId") is String && identifierPattern.matches(request.getString("playerId"))) { "Недопустимый игрок" }
            "selectGame" -> require(request.opt("mode") is String && request.getString("mode") in registeredGames) { "Неизвестная игра" }
            "music" -> require(request.opt("enabled") is Boolean && request.opt("volume") is Int &&
                request.getInt("volume") in 0..100) { "Недопустимые настройки музыки" }
        }
        if (action in gameCommands.actions) {
            require(request.opt("gameId") is String && identifierPattern.matches(request.getString("gameId")) &&
                request.opt("round") is Int && request.getInt("round") >= 0) { "Недопустимое состояние игры" }
        }
    }

    private fun attachState(response: JSONObject, action: String, request: JSONObject, snapshot: JSONObject): JSONObject {
        response.put("state", snapshot)
        val privateActions = registeredGames[selectedMode]?.privateUpdateActions.orEmpty()
        if (action != "join" && action != "leave" && (action in privateActions || action == "reconnect" && privateActions.isNotEmpty())) {
            response.put("personal", privateState(request))
        }
        return response
    }

    private fun privateState(request: JSONObject): JSONObject {
        val session = authenticatedSession(request)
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
                val snapshot = lobby.snapshot()
                check(snapshot.phase == LobbyPhase.WAITING)
                val connected = snapshot.players.filter { it.connected }
                val game = selectedGame()
                require(connected.size in game.descriptor.minimum..game.descriptor.maximum) { "Неподходящее количество игроков" }
                if (request.has("settingsAction") || request.has("settings")) {
                    require(request.getString("mode") == selectedMode) { "Выбранная игра изменилась" }
                    gameCommands.configure(selectedMode, request.getString("settingsAction"), request.getJSONObject("settings"))
                }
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
            .put("history", JSONArray())
            .put("serverNow", SystemClock.elapsedRealtime()).put("type", "state").put("roomId", roomId)
            .put("protocolVersion", 1).put("sequence", ++sequence).put("code", roomCode).put("joinUrl", "http://$address:8080/play")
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
            addHeader("Referrer-Policy", "no-referrer")
            addHeader("X-Frame-Options", "DENY")
            if (path == "index.html") {
                addHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self' ws://$address:8081; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'")
            }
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

    private fun json(body: JSONObject, status: Response.IStatus = Response.Status.OK): Response =
        body.put("protocolVersion", 1).apply {
            if (status.requestStatus >= 400) put("errorCode", when (status.requestStatus) {
                403 -> "FORBIDDEN"
                404 -> "NOT_FOUND"
                429 -> "RATE_LIMITED"
                503 -> "UNAVAILABLE"
                else -> "INVALID_REQUEST"
            })
        }.toString().toByteArray(Charsets.UTF_8).let { bytes ->
        newFixedLengthResponse(status, "application/json; charset=utf-8", ByteArrayInputStream(bytes), bytes.size.toLong())
        }.apply {
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
            if (status.requestStatus >= 400) closeConnection(true)
        }
}
