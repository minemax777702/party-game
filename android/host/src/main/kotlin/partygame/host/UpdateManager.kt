package partygame.host

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.DateFormat
import java.util.Date
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

internal class UpdateManager(private val activity: Activity, private val canInstall: () -> Boolean) {
    private data class Release(val versionCode: Long, val versionName: String, val sha256: String, val size: Long, val apkUrl: String)
    init {
        runCatching { activity.getSharedPreferences("update_credentials", 0).edit().clear().apply() }
        runCatching { java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("party-game-update-token") } }
    }
    private val executor = Executors.newSingleThreadExecutor()
    private val directory = File(activity.cacheDir, "updates")
    private val api = "https://api.github.com/repos/minemax777702/party-game"
    private val browser = "https://github.com/minemax777702/party-game/releases"
    private val preferences = activity.getSharedPreferences("update_settings", 0)
    private var busy = false
    @Volatile private var closed = false
    private var pendingApk: File? = null
    private var pendingRelease: Release? = null
    private var availableRelease: Release? = null
    private var screen: Dialog? = null
    private var screenBody: LinearLayout? = null
    private var progressView: ProgressBar? = null
    private var progressText: TextView? = null
    private var progressPercent = 0
    private var downloading = false
    private var checkedAt = 0L
    private var status = "Проверка ещё не выполнялась."
    private val backgroundColor = 0xff11131b.toInt()
    private val panelColor = 0xff1a1e29.toInt()
    private val surfaceColor = 0xff242a38.toInt()
    private val strokeColor = 0xff343a48.toInt()
    private val accentColor = 0xffc5f477.toInt()
    private val textColor = 0xfff4f5f7.toInt()
    private val mutedColor = 0xffa9b0c1.toInt()

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + .5f).toInt()
    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun label(value: String, size: Int, color: Int = textColor, bold: Boolean = false) =
        TextView(activity).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    private fun button(value: String, primary: Boolean = false, enabled: Boolean = true, action: () -> Unit) =
        Button(activity).apply {
            text = value
            textSize = 14f
            isAllCaps = false
            isEnabled = enabled
            minHeight = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(if (primary) 0xff17210e.toInt() else textColor)
            background = shape(if (primary) accentColor else surfaceColor, 13, if (primary) accentColor else strokeColor)
            alpha = if (enabled) 1f else .5f
            stateListAnimator = null
            setOnClickListener { action() }
        }
    private fun LinearLayout.addRow(view: android.view.View, margin: Int = 12) {
        addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(margin) })
    }

    private fun openScreen() {
        if (closed || !canInstall() || screen?.isShowing == true) return
        val dialog = Dialog(activity, android.R.style.Theme_Material_NoActionBar)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(button("Назад") { dialog.dismiss() }, LinearLayout.LayoutParams(-2, dp(48)))
            addView(label("Обновления", 23, textColor, true), LinearLayout.LayoutParams(0, -2, 1f).apply {
                leftMargin = dp(16)
            })
        }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }
        root.addView(ScrollView(activity).apply {
            isFillViewport = true
            addView(body, ViewGroup.LayoutParams(-1, -2))
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        dialog.setContentView(root)
        dialog.setOnDismissListener {
            if (screen === dialog) {
                screen = null
                screenBody = null
                progressView = null
                progressText = null
            }
        }
        screen = dialog
        screenBody = body
        dialog.show()
        dialog.window?.apply {
            setLayout(-1, -1)
            setBackgroundDrawableResource(android.R.color.transparent)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            WindowCompat.getInsetsController(this, decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        ViewCompat.requestApplyInsets(root)
        renderScreen()
    }

    @Suppress("DEPRECATION")
    private fun renderScreen() {
        val body = screenBody ?: return
        body.removeAllViews()
        progressView = null
        progressText = null
        val installed = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val beta = preferences.getBoolean("beta", true)
        val current = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(panelColor, 20, strokeColor)
            setPadding(dp(18), dp(16), dp(18), dp(18))
            addRow(label("Установленная версия", 13, mutedColor), 0)
            addRow(label(installed.versionName ?: "—", 30, textColor, true), 4)
            addRow(label("Номер сборки: ${version(installed)}", 14, mutedColor), 4)
        }
        body.addRow(current, 0)
        body.addRow(label("Канал обновлений", 18, textColor, true), 20)
        val channels = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("Stable", !beta, !busy) { changeChannel(false) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
            addView(button("Beta", beta, !busy) { changeChannel(true) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        }
        body.addRow(channels)
        body.addRow(label(if (beta) "Тестовые версии с последними изменениями." else "Стабильные версии после полной проверки.", 14, mutedColor), 8)
        val result = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(panelColor, 20, strokeColor)
            setPadding(dp(18), dp(16), dp(18), dp(18))
            addRow(label("Состояние обновления", 17, textColor, true), 0)
            addRow(label(status, 15, if (busy) mutedColor else textColor))
            if (checkedAt > 0) addRow(label("Последняя проверка: " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(checkedAt)), 12, mutedColor), 8)
            val release = pendingRelease ?: availableRelease
            if (release != null && release.versionCode > version(installed)) {
                addRow(label("Версия ${release.versionName}", 23, accentColor, true))
                addRow(label("Номер сборки: ${release.versionCode} · " + release.apkUrl.substringAfter("/download/").substringBefore('/'), 14, mutedColor), 4)
                addRow(label("Размер: " + String.format(java.util.Locale.getDefault(), "%.2f МБ", release.size / 1048576.0), 14, mutedColor), 4)
            }
            if (busy) {
                progressView = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    isIndeterminate = !downloading
                    max = 100
                    progress = progressPercent
                    progressTintList = ColorStateList.valueOf(accentColor)
                    indeterminateTintList = ColorStateList.valueOf(accentColor)
                }
                addRow(progressView!!)
                if (downloading) {
                    progressText = label("$progressPercent%", 14, accentColor, true)
                    addRow(progressText!!, 4)
                }
            }
        }
        body.addRow(result, 20)
        val file = pendingApk?.takeIf { it.isFile }
        val release = availableRelease
        when {
            file != null -> body.addRow(button("Установить обновление", true, !busy) { install(file) })
            release != null && release.versionCode > version(installed) ->
                body.addRow(button("Скачать обновление", true, !busy) { download(release) })
        }
        body.addRow(button("Проверить обновления", file == null && (release == null || release.versionCode <= version(installed)), !busy) { check(true) })
        body.addRow(label("Установка выполняется через установщик Android. Данные приложения сохраняются при обычном обновлении.", 13, mutedColor))
    }

    private fun changeChannel(beta: Boolean) {
        if (busy || preferences.getBoolean("beta", true) == beta) return
        preferences.edit().putBoolean("beta", beta).apply()
        clearPending()
        availableRelease = null
        checkedAt = 0
        check(true)
    }

    private fun clearPending() {
        pendingApk?.delete()
        pendingApk = null
        pendingRelease = null
        preferences.edit().remove("pending_version").remove("pending_name").remove("pending_sha256")
            .remove("pending_size").remove("pending_url").apply()
    }

    init {
        val file = File(directory, "party-game.apk")
        val saved = runCatching {
            Release(preferences.getLong("pending_version", 0), preferences.getString("pending_name", "")!!,
                preferences.getString("pending_sha256", "")!!, preferences.getLong("pending_size", 0),
                preferences.getString("pending_url", "")!!)
        }.getOrNull()
        if (saved != null && saved.versionCode > installedVersion() && file.isFile && file.length() == saved.size &&
            saved.sha256.matches(Regex("[a-f0-9]{64}"))) {
            pendingApk = file
            pendingRelease = saved
        } else {
            file.delete()
            clearPending()
        }
    }

    fun checkAutomatically() {
        check(false)
    }

    fun checkManually() {
        if (closed || !canInstall()) return
        if (!busy && pendingApk?.isFile == true) status = "Обновление скачано. Готово к установке."
        openScreen()
        if (!busy && checkedAt == 0L && pendingApk?.isFile != true) check(true)
    }

    private fun check(manual: Boolean) {
        if (busy || closed) return
        busy = true
        status = "Проверяем доступные версии…"
        if (manual) availableRelease = null
        renderScreen()
        executor.execute {
            val result = runCatching { latest() }
            ui {
                busy = false
                checkedAt = System.currentTimeMillis()
                result.fold(onSuccess = { release ->
                    availableRelease = release
                    status = if (pendingApk?.isFile == true) "Обновление скачано. Готово к установке."
                        else if (release.versionCode <= installedVersion()) "Установлена последняя версия. Обновление не требуется."
                        else "Доступно обновление."
                    if (!manual && release.versionCode > installedVersion() && canInstall()) openScreen()
                }, onFailure = {
                    status = if (it is NoReleaseException) "В этом канале пока нет опубликованных версий."
                        else "Не удалось проверить обновления. Проверьте подключение к интернету и повторите попытку."
                })
                renderScreen()
            }
        }
    }

    private class NoReleaseException : Exception()
    private class HttpStatusException(val status: Int) : Exception("HTTP $status")

    private fun latest(): Release {
        val beta = preferences.getBoolean("beta", true)
        val releases = if (beta) JSONArray(read("$api/releases?per_page=30", "application/vnd.github+json", 2_000_000))
            else try {
                JSONArray().put(JSONObject(read("$api/releases/latest", "application/vnd.github+json", 2_000_000)))
            } catch (error: HttpStatusException) {
                if (error.status == 404) throw NoReleaseException()
                throw error
            }
        var newest: Release? = null
        for (index in 0 until releases.length()) {
            val item = releases.getJSONObject(index)
            val tag = item.optString("tag_name")
            if (item.optBoolean("draft") || item.optBoolean("prerelease") != beta || !tag.matches(Regex(if (beta) "beta-[0-9]{1,10}" else "stable-[0-9]{1,10}"))) continue
            val assets = item.getJSONArray("assets")
            var metadataUrl = ""
            var apkUrl = ""
            for (position in 0 until assets.length()) {
                val asset = assets.getJSONObject(position)
                when (asset.getString("name")) {
                    "update.json" -> metadataUrl = asset.getString("browser_download_url")
                    "party-game.apk" -> apkUrl = asset.getString("browser_download_url")
                }
            }
            if (metadataUrl.isBlank() || apkUrl.isBlank()) continue
            require(metadataUrl == "$browser/download/$tag/update.json" && apkUrl == "$browser/download/$tag/party-game.apk")
            val metadata = JSONObject(read(metadataUrl, "application/octet-stream", 16384))
            val release = Release(metadata.getLong("versionCode"), metadata.getString("versionName"),
                metadata.getString("sha256"), metadata.getLong("size"), apkUrl)
            require(metadata.optBoolean("signedForUpdates") && release.versionCode > 0 &&
                release.versionName.length in 1..80 && release.sha256.matches(Regex("[a-f0-9]{64}")) &&
                release.size in 1..100_000_000)
            if (newest == null || release.versionCode > newest.versionCode) newest = release
            // Select by build version rather than publication time.
            if (!beta) break
        }
        return newest ?: throw NoReleaseException()
    }

    private fun download(release: Release) {
        if (busy || !canInstall()) return
        busy = true
        downloading = true
        progressPercent = 0
        status = "Скачивание обновления…"
        renderScreen()
        executor.execute {
            val result = runCatching {
                check(directory.exists() || directory.mkdirs())
                val temporary = File(directory, "download.apk")
                val target = File(directory, "party-game.apk")
                temporary.delete()
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                var reportedPercent = -1
                val connection = connect(release.apkUrl, "application/octet-stream")
                try {
                    connection.inputStream.use { input ->
                        temporary.outputStream().use { output ->
                            val buffer = ByteArray(32768)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                received += count
                                require(received <= release.size)
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                                val percent = (received * 100 / release.size).toInt()
                                if (percent != reportedPercent) {
                                    reportedPercent = percent
                                    ui {
                                        progressPercent = percent
                                        progressView?.progress = percent
                                        progressText?.text = "$percent%"
                                    }
                                }
                            }
                        }
                    }
                    ui {
                        downloading = false
                        status = "Проверяем контрольную сумму и подпись APK…"
                        renderScreen()
                    }
                    val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                    require(received == release.size && actual == release.sha256) { "Invalid checksum" }
                    verifyPackage(temporary, release.versionCode)
                    target.delete()
                    check(temporary.renameTo(target))
                    target
                } finally { connection.disconnect(); temporary.delete() }
            }
            ui {
                busy = false
                downloading = false
                result.fold(onSuccess = {
                    pendingApk = it
                    pendingRelease = release
                    preferences.edit().putLong("pending_version", release.versionCode).putString("pending_name", release.versionName)
                        .putString("pending_sha256", release.sha256).putLong("pending_size", release.size)
                        .putString("pending_url", release.apkUrl).apply()
                    status = "Обновление скачано и проверено. Готово к установке."
                    if (screen?.isShowing != true) message(status)
                }, onFailure = {
                    status = "Не удалось скачать или проверить APK. Проверьте интернет и повторите попытку."
                    if (screen?.isShowing != true) message(status)
                })
                renderScreen()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyPackage(file: File, expectedVersion: Long) {
        val manager = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val current = manager.getPackageInfo(activity.packageName, flags)
        val candidate = manager.getPackageArchiveInfo(file.absolutePath, flags) ?: error("Invalid APK")
        require(candidate.packageName == activity.packageName)
        require(version(candidate) == expectedVersion && version(candidate) > version(current))
        fun signatures(info: PackageInfo): Set<String> =
            (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures)
                ?.map { it.toCharsString() }?.toSet().orEmpty()
        val trusted = signatures(current)
        require(trusted.isNotEmpty() && signatures(candidate) == trusted) { "Signing key mismatch" }
    }

    private fun install(file: File) {
        if (busy || closed || !canInstall()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            status = "Разрешите установку из Party Game в настройках Android, затем снова нажмите «Установить обновление»."
            renderScreen()
            runCatching {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)))
            }.onFailure { message("Не удалось открыть настройки разрешений.") }
            return
        }
        val release = pendingRelease ?: return
        busy = true
        status = "Повторная проверка APK перед установкой…"
        renderScreen()
        executor.execute {
            val valid = runCatching {
                require(file.length() == release.size)
                val digest = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buffer = ByteArray(32768)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                require(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == release.sha256)
                verifyPackage(file, release.versionCode)
            }.isSuccess
            ui {
                busy = false
                if (!valid) {
                    clearPending()
                    status = "Проверка обновления не пройдена. Скачайте его повторно."
                    if (screen?.isShowing != true) message(status)
                } else if (canInstall()) {
                    status = "Обновление готово. Подтвердите установку в Android."
                    runCatching {
                        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".updates", file)
                        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }.onFailure { status = "Не удалось открыть установщик. Повторите установку." }
                }
                renderScreen()
            }
        }
    }

    private fun read(url: String, accept: String, limit: Int): String {
        val connection = connect(url, accept)
        try {
            return connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= limit)
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }
        } finally { connection.disconnect() }
    }

    private fun connect(address: String, accept: String): HttpURLConnection {
        var url = URL(address)
        repeat(5) {
            require(url.protocol == "https" && url.userInfo == null && url.ref == null && (url.port == -1 || url.port == 443) && url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
            val connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("User-Agent", "PartyGame-Android")
            val status = try { connection.responseCode } catch (error: Exception) { connection.disconnect(); throw error }
            if (status in 200..299) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (status !in 300..399 || location == null) throw HttpStatusException(status)
            url = URL(url, location)
        }
        error("Too many redirects")
    }

    @Suppress("DEPRECATION")
    private fun version(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    private fun installedVersion(): Long = version(activity.packageManager.getPackageInfo(activity.packageName, 0))
    private fun message(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    private fun ui(action: () -> Unit) = activity.runOnUiThread { if (!closed && !activity.isFinishing && !activity.isDestroyed) action() }
    fun close() { closed = true; screen?.dismiss(); executor.shutdownNow() }
}
