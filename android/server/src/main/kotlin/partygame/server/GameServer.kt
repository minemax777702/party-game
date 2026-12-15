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
import partygame.game.Quiz
import partygame.game.QuizPhase
import partygame.game.QuestionBank
import partygame.game.GameSettings
import partygame.game.PartyMatch
import partygame.game.PartyMode
import partygame.game.PartyStage
import partygame.game.TestBotDriver
import partygame.lobby.LobbyPhase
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
    private val savedRoom = if (restore) RoomStorage.read(checkpointFile) ?: error("Не удалось восстановить комнату") else null
    private val saved = savedRoom?.base
    private val lobby = Lobby(administratorName, saved = saved?.lobby)
    private val bots = savedRoom?.bots.orEmpty().toMutableSet()
    private var autoHost = savedRoom?.autoHost == true && bots.isNotEmpty()
    private val botDriver = TestBotDriver(SystemClock::elapsedRealtime)
    private val bank = QuestionBank.all()
    private val quiz = Quiz(bank, SystemClock::elapsedRealtime).apply { saved?.quiz?.let(::restore) }
    private val reviewedWords = ReviewedWordStore(File(checkpointFile.parentFile, "reviewed-words.db"))
    private var privateSequence = 0L
    private val party = PartyMatch(
        SystemClock::elapsedRealtime,
        isLearnedWord = { word ->
            runCatching { reviewedWords.contains(word) }.getOrElse { error ->
                android.util.Log.e("PartyGame", "Could not read reviewed vocabulary", error)
                false
            }
        },
        rememberWords = { words ->
            if (bots.isNotEmpty()) Unit else runCatching { reviewedWords.remember(words) }.onFailure { error ->
                android.util.Log.e("PartyGame", "Could not save reviewed vocabulary", error)
            }
        }
    ).apply {
        configureWordSeconds(savedRoom?.wordSeconds ?: 45)
        configureFleet(savedRoom?.fleetSeconds ?: 30, savedRoom?.fleetDifficulty ?: 1)
        savedRoom?.party?.let(::restore)
    }
    private var selectedMode = savedRoom?.mode ?: "QUIZ"
    private var lastPublish = 0L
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
        bots.forEach { id -> sessions[id]?.let { lobby.reconnect(it) } }
        start(SOCKET_READ_TIMEOUT, false)
        try {
            push.start()
            saveRoom(true)
            scheduler.scheduleAtFixedRate({ runCatching {
                synchronized(lock) {
                    val changed = party.tick()
                    val automated = if (autoHost) bots + hostSession.playerId else bots.toSet()
                    val botChanged = if (lobby.snapshot().phase == LobbyPhase.PLAYING && bots.isNotEmpty()) {
                        runCatching { botDriver.step(quiz, party, automated, autoHost) }.getOrElse { error ->
                            android.util.Log.e("PartyGame", "Test bot action failed", error)
                            false
                        }
                    } else false
                    if (changed || botChanged || SystemClock.elapsedRealtime() - lastPublish >= 1000) publish()
                }
            } }, 0, 50, TimeUnit.MILLISECONDS)
        } catch (error: Exception) { shutdown(); throw error }
    }

    fun discardRoom() = synchronized(lock) { persistenceEnabled = false; RoomStorage.delete(checkpointFile) }

    private fun saveRoom(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!persistenceEnabled || !force && now - lastSave < 3000) return
        RoomStorage.write(checkpointFile, StoredRoomV4(RoomCheckpoint(roomCode, lobby.checkpoint(), quiz.checkpoint(), musicEnabled, musicVolume, recordedGame), selectedMode, party.checkpoint(), party.wordSeconds, bots.toSet(), autoHost, party.fleetSeconds, party.fleetDifficulty))
        lastSave = now
    }

    fun shutdown() {
        scheduler.shutdownNow()
        stop()
        runCatching { push.stop(1000) }
        synchronized(lock) { reviewedWords.close() }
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
                session.method == Method.GET && session.uri == "/api/clock" ->
                    json(JSONObject().put("serverNow", SystemClock.elapsedRealtime()).put("roomId", roomId))
                session.method == Method.GET && session.uri == "/api/state" ->
                    synchronized(lock) { json(state()) }
                session.method == Method.POST && session.uri == "/api/command" -> {
                    val origin = session.headers["origin"]
                    require(origin == null || origin == "http://$address:8080") { "Недопустимый источник" }
                    val length = session.headers["content-length"]?.toIntOrNull() ?: -1
                    require(length in 1..8192) { "Недопустимый запрос" }
                    val request = JSONObject(readUtf8Body(session.inputStream, length))
                    val result = synchronized(lock) {
                        if (request.optString("action") == "private") return@synchronized privateState(request)
                        val response = command(request)
                        val snapshot = state()
                        if (request.optString("action") != "reconnect") runCatching { saveRoom(true) }
                        response.put("state", snapshot)
                        if ((selectedMode == "WORD_DUEL" && request.optString("action") in setOf("word", "doneWords", "confirmWords", "reconnect")) || (selectedMode == "BATTLESHIP" && request.optString("action") in setOf("arrangeFleet","randomizeFleet","readyFleet","shootFleet","reconnect"))) {
                            response.put("personal", privateState(request))
                        }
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

    private fun privateState(request: JSONObject): JSONObject {
        val session = sessions[request.getString("id")]
        require(session != null && session.token == request.optString("token")) { "Сессия недействительна" }
        val view = party.view() ?: return JSONObject()
        val personal = party.privateView(session.playerId) ?: return JSONObject()
        return JSONObject().put("privateSequence", ++privateSequence).put("roomId", roomId).put("gameId", view.gameId).put("round", view.round)
            .put("stage", view.stage.name).put("role", personal.role ?: JSONObject.NULL)
            .put("location", personal.location ?: JSONObject.NULL).put("ownChoice", personal.ownChoice ?: JSONObject.NULL)
            .put("selected", personal.selected ?: JSONObject.NULL).put("words", JSONArray(personal.words))
            .put("pendingWords", JSONArray(personal.pendingWords.map { JSONObject().put("word", it.word).put("status", it.status).put("known", it.known) }))
            .put("reviewWords", JSONArray(personal.reviewWords.map { JSONObject().put("word", it.word).put("status", it.status).put("known",it.known) }))
            .put("fleet", JSONArray(personal.fleet.map { JSONArray(it) }))
    }

    private fun configureBots(count: Int, automatic: Boolean) {
        check(lobby.snapshot().phase == LobbyPhase.WAITING) { "Настройте ботов в лобби" }
        require(count in 0..7)
        val members = lobby.snapshot().players
        require(count == 0 || members.all { it.isHost || it.id in bots }) { "Для теста нужна комната без других игроков" }
        val mode = PartyMode.entries.firstOrNull { it.name == selectedMode }
        require(count == 0 || count + 1 in (mode?.minimum ?: 2)..(mode?.maximum ?: 8)) { "Неподходящее количество ботов" }
        while (bots.size > count) {
            val id = bots.last()
            lobby.kick(hostSession, id)
            sessions.remove(id)
            bots.remove(id)
        }
        while (bots.size < count) {
            val names = lobby.snapshot().players.map { it.name }.toSet()
            val number = (1..32).first { candidate -> names.none { it.equals("Бот $candidate", ignoreCase = true) } }
            val session = lobby.addBot(hostSession, "Бот $number", number % 8)
            bots.add(session.playerId)
            sessions[session.playerId] = session
        }
        autoHost = automatic && bots.isNotEmpty()
        botDriver.reset()
    }

    private fun command(request: JSONObject): JSONObject {
        expireDisconnected()
        val action = request.getString("action")
        if (action == "join") {
            check(bots.isEmpty()) { "Комната в тестовом режиме" }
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
        if (action in setOf("configureBots", "selectGame", "configure", "configureWordDuel", "configureFleet", "lock", "kick", "start", "next", "reset", "pause", "resume", "skip", "music")) {
            require(id == hostSession.playerId) { "Только администратор" }
        }
        when (action) {
            "reconnect" -> lobby.reconnect(session)
            "leave" -> { lobby.leave(session); sessions.remove(id); lastSeen.remove(id) }
            "configureBots" -> configureBots(request.getInt("count"), request.optBoolean("automatic", false))
            "selectGame" -> {
                check(lobby.snapshot().phase == LobbyPhase.WAITING)
                val choice = request.getString("mode")
                require(choice == "QUIZ" || PartyMode.entries.any { it.name == choice })
                selectedMode = choice
                if (bots.isNotEmpty()) {
                    val mode = PartyMode.entries.firstOrNull { it.name == choice }
                    configureBots(bots.size.coerceIn((mode?.minimum ?: 2) - 1, (mode?.maximum ?: 8) - 1), autoHost)
                }
            }
            "configureFleet" -> {
                check(selectedMode == "BATTLESHIP" && lobby.snapshot().phase == LobbyPhase.WAITING)
                party.configureFleet(request.getInt("seconds"),request.getInt("difficulty"))
            }
            "configureWordDuel" -> {
                check(selectedMode == "WORD_DUEL" && lobby.snapshot().phase == LobbyPhase.WAITING)
                party.configureWordSeconds(request.getInt("seconds"))
            }
            "configure" -> {
                check(selectedMode == "QUIZ")
                quiz.configure(GameSettings(request.getInt("rounds"), request.getInt("seconds"),
                    request.getString("category"), request.getString("difficulty"),
                    request.getBoolean("speedBonus"), request.getBoolean("streakBonus"), request.getBoolean("automatic")))
            }
            "lock" -> lobby.setLocked(session, request.getBoolean("locked"))
            "kick" -> {
                val target = request.getString("playerId")
                check(target !in bots) { "Измените количество ботов в настройках теста" }
                lobby.kick(session, target)
                sessions.remove(target)
                lastSeen.remove(target)
            }
            "pause" -> if (party.active) party.pause() else quiz.pause()
            "resume" -> if (party.active) party.resume() else quiz.resume()
            "skip" -> if (party.active) party.skip() else quiz.skip()
            "music" -> {
                musicEnabled = request.getBoolean("enabled")
                musicVolume = request.getInt("volume").coerceIn(0, 100)
            }
            "start" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                val connected = lobby.snapshot().players.filter { it.connected }
                val mode = if (selectedMode == "QUIZ") null else PartyMode.valueOf(selectedMode)
                require(connected.size in (mode?.minimum ?: 2)..(mode?.maximum ?: 8)) { "Неподходящее количество игроков" }
                lobby.start(session)
                if (mode == null) quiz.start(connected.map { it.id }.toSet())
                else party.start(mode, connected.associate { it.id to it.name })
            }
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
            "bid" -> party.bid(id, request.getString("gameId"), request.getInt("round"), request.getInt("amount"))
            "claim" -> party.claim(id, request.getString("gameId"), request.getInt("round"), request.getInt("cell"))
            "word" -> party.word(id, request.getString("gameId"), request.getInt("round"), request.getString("text"))
            "confirmWords" -> {
                val excluded = request.getJSONArray("excluded")
                party.confirmWords(id, request.getString("gameId"), request.getInt("round"),
                    (0 until excluded.length()).map { excluded.getString(it) })
            }
            "doneWords" -> party.doneWords(id, request.getString("gameId"), request.getInt("round"))
            "color" -> party.color(id, request.getString("gameId"), request.getInt("round"), request.getString("choiceId"))
            "tap" -> party.tap(id, request.getString("gameId"), request.getInt("round"))
            "write" -> party.write(id, request.getString("gameId"), request.getInt("round"), request.getString("text"))
            "vote" -> party.vote(id, request.getString("gameId"), request.getInt("round"), request.getString("choiceId"))
            "answer" -> quiz.answer(id, request.getInt("round"), request.getInt("option"), request.getString("gameId"))
            "next" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                if (party.active) party.next() else quiz.next()
            }
            "reset" -> {
                require(id == hostSession.playerId) { "Только администратор" }
                check(party.active || quiz.view().phase != QuizPhase.LOBBY) { "Игра не запущена" }
                lobby.finish(session)
                quiz.reset()
                party.reset()
                botDriver.reset()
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
        lastPublish = SystemClock.elapsedRealtime()
        val snapshot = state()
        runCatching { saveRoom(false) }
        if (push.connections.isNotEmpty()) push.broadcast(snapshot.toString())
    }

    private fun state(): JSONObject {
        expireDisconnected()
        val game = quiz.view()
        val extra = party.view()
        val phase = when (extra?.stage) {
            null -> game.phase.name
            PartyStage.REVEAL -> "REVEAL"
            PartyStage.RESULTS -> "RESULTS"
            else -> "QUESTION"
        }
        val activeGameId = extra?.gameId ?: game.gameId
        val total = extra?.mode?.rounds ?: game.total
        val players = JSONArray()
        val config = game.settings
        for (player in lobby.snapshot().players) {
            players.put(JSONObject().put("id", player.id).put("name", player.name)
                .put("host", player.isHost).put("connected", player.connected).put("avatar", player.avatar)
                .put("bot", player.id in bots).put("automated", player.id in bots || (player.isHost && autoHost))
                .put("participating", if (extra != null) player.id in extra.scores else player.id in game.stats)
                .put("score", if (extra != null) extra.scores[player.id] ?: 0 else if (game.phase == QuizPhase.QUESTION) JSONObject.NULL else game.scores[player.id] ?: 0)
                .put("answered", if (extra != null) player.id in extra.submitted else player.id in game.answered).apply {
                    if (extra != null && extra.stage == PartyStage.REVEAL) {
                        val result = extra.results[player.id]
                        put("partyResult", result?.let { JSONObject().put("points", it.points).put("message", it.message) } ?: JSONObject.NULL)
                    }
                    if (extra == null && game.phase in listOf(QuizPhase.REVEAL, QuizPhase.RESULTS)) {
                        val stat = game.stats[player.id]
                        val result = game.results[player.id]
                        put("correctCount", stat?.correct ?: 0).put("bestStreak", stat?.bestStreak ?: 0)
                        put("fastest", stat?.fastest ?: JSONObject.NULL)
                        put("result", result?.let { JSONObject().put("option", it.option).put("correct", it.correct).put("points", it.points).put("millis", it.millis) } ?: JSONObject.NULL)
                    }
                })
        }
        if (phase == "RESULTS" && bots.isEmpty() && recordedGame != activeGameId) {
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
        val counts = JSONObject()
        for (category in QuestionBank.categories.keys) {
            val difficulties = JSONObject()
            for (difficulty in listOf("mixed", "easy", "medium", "hard")) {
                difficulties.put(difficulty, quiz.available(config.copy(category = category, difficulty = difficulty)))
            }
            counts.put(category, difficulties)
        }
        val choices = JSONArray()
        extra?.choices?.forEach { choice ->
            val item = JSONObject().put("id", choice.id).put("text", choice.text)
            if (extra?.stage == PartyStage.REVEAL) {
                item.put("truth", choice.truth).put("votes", extra.voteCounts[choice.id] ?: 0)
                if (extra.mode != PartyMode.SPY) item.put("author", lobby.snapshot().players.firstOrNull { it.id == choice.owner }?.name ?: JSONObject.NULL)
            }
            choices.put(item)
        }
        val games = JSONArray().put(JSONObject().put("id", "QUIZ").put("title", "Викторина").put("minimum", 2))
        PartyMode.entries.forEach { games.put(JSONObject().put("id", it.name).put("title", it.title).put("minimum", it.minimum).put("maximum", it.maximum).put("rounds", it.rounds)) }
        val accounts = JSONObject()
        extra?.accounts?.forEach { (id, account) ->
            val purchases = JSONArray()
            account.purchases.forEach { purchase -> purchases.put(JSONObject().put("round", purchase.round).put("title", purchase.title).put("price", purchase.price).put("value", purchase.value)) }
            accounts.put(id, JSONObject().put("cash", account.cash).put("assets", account.assets).put("balance", account.balance).put("purchases", purchases))
        }
        val partyData = extra?.let {
            JSONObject().put("stage", it.stage.name).put("prompt", it.prompt).put("choices", choices)
                .put("summary", it.summary).put("timed", it.stage in listOf(PartyStage.SIGNAL, PartyStage.WRITE, PartyStage.DISCUSS, PartyStage.VOTE, PartyStage.BID, PartyStage.CLAIM, PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.COLOR, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE))
                .put("board", JSONArray(it.board)).put("turn", it.turn ?: JSONObject.NULL).put("legalCells", JSONArray(it.legalCells))
                .put("budgets", JSONObject(it.budgets)).put("colorWord", it.colorWord ?: JSONObject.NULL)
                .put("ink", it.ink ?: JSONObject.NULL).put("letters", it.letters ?: JSONObject.NULL)
                .put("accounts", accounts).put("estimate", it.estimate ?: JSONObject.NULL)
                .put("signalAt", it.signalAt ?: JSONObject.NULL)
                .put("fleets", JSONObject(it.fleets.mapValues { entry -> JSONArray(entry.value) }))
                .put("shipsLeft",JSONObject(it.shipsLeft)).put("lastShot",it.lastShot ?: JSONObject.NULL).put("lastTarget",it.lastTarget ?: JSONObject.NULL)
        }
        return JSONObject().put("testMode", bots.isNotEmpty()).put("botCount", bots.size).put("autoHost", autoHost).put("mode", selectedMode).put("wordSeconds", party.wordSeconds).put("fleetSeconds",party.fleetSeconds).put("fleetDifficulty",party.fleetDifficulty).put("games", games).put("party", partyData ?: JSONObject.NULL)
            .put("gameId", activeGameId).put("paused", extra?.paused ?: game.paused)
            .put("category", game.category ?: JSONObject.NULL).put("explanation", game.explanation ?: JSONObject.NULL)
            .put("locked", lobby.locked || bots.isNotEmpty()).put("musicEnabled", musicEnabled).put("musicVolume", musicVolume)
            .put("settings", JSONObject().put("rounds", config.rounds).put("seconds", config.seconds)
                .put("category", config.category).put("difficulty", config.difficulty).put("speedBonus", config.speedBonus)
                .put("streakBonus", config.streakBonus).put("automatic", config.automatic))
            .put("categories", JSONObject(QuestionBank.categories)).put("counts", counts)
            .put("history", if (phase == "LOBBY") history else JSONArray())
            .put("serverNow", SystemClock.elapsedRealtime()).put("type", "state").put("roomId", roomId).put("sequence", ++sequence).put("phase", phase).put("round", extra?.round ?: game.round)
            .put("total", total).put("question", game.question ?: JSONObject.NULL)
            .put("options", JSONArray(game.options)).put("correct", game.correct ?: JSONObject.NULL)
            .put("remaining", extra?.remaining ?: game.remainingMillis).put("players", players).put("code", roomCode)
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
        val matrix = RoomInvitation.matrix(address, roomCode)
        val pixels = IntArray(matrix.width * matrix.height) { index -> if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt() }
        val bitmap = Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        val bytes = stream.toByteArray()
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
