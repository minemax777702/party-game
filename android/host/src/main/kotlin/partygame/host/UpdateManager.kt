package partygame.host

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
        if (busy || !canInstall()) return
        val channels = arrayOf("Stable", "Beta")
        val selected = if (preferences.getBoolean("beta", true)) 1 else 0
        AlertDialog.Builder(activity).setTitle("Канал обновлений")
            .setSingleChoiceItems(channels, selected) { dialog, index ->
                dialog.dismiss()
                if (index != selected) {
                    preferences.edit().putBoolean("beta", index == 1).apply()
                    clearPending()
                }
                pendingApk?.takeIf { it.isFile }?.let { install(it) } ?: check(true)
            }.setNegativeButton("Отмена", null).show()
    }

    private fun check(manual: Boolean) {
        if (busy || closed) return
        busy = true
        executor.execute {
            val result = runCatching { latest() }
            ui {
                busy = false
                result.fold(onSuccess = { release ->
                    if (release.versionCode <= installedVersion()) {
                        if (manual) message("Установлена последняя версия")
                    } else if (canInstall()) {
                        AlertDialog.Builder(activity).setTitle("Доступна версия ${release.versionName}")
                            .setMessage("Размер: ${(release.size + 1048575) / 1048576} МБ. Установка выполняется через системный установщик Android.")
                            .setPositiveButton("Скачать") { _, _ -> download(release) }
                            .setNegativeButton("Позже", null).show()
                    }
                }, onFailure = {
                    if (manual) message("Не удалось проверить обновления. Проверьте интернет и доступ к репозиторию.")
                })
            }
        }
    }

    private fun latest(): Release {
        val beta = preferences.getBoolean("beta", true)
        val releases = if (beta) JSONArray(read("$api/releases?per_page=30", "application/vnd.github+json", 2_000_000))
            else JSONArray().put(JSONObject(read("$api/releases/latest", "application/vnd.github+json", 2_000_000)))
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
        return newest ?: error("No update")
    }

    private fun download(release: Release) {
        if (busy || !canInstall()) return
        busy = true
        message("Загрузка обновления")
        executor.execute {
            val result = runCatching {
                check(directory.exists() || directory.mkdirs())
                val temporary = File(directory, "download.apk")
                val target = File(directory, "party-game.apk")
                temporary.delete()
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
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
                            }
                        }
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
                result.fold(onSuccess = {
                    pendingApk = it
                    pendingRelease = release
                    preferences.edit().putLong("pending_version", release.versionCode).putString("pending_name", release.versionName)
                        .putString("pending_sha256", release.sha256).putLong("pending_size", release.size)
                        .putString("pending_url", release.apkUrl).apply()
                    if (canInstall()) install(it)
                },
                    onFailure = { message("Обновление не установлено. Проверьте доступ и совпадение подписи APK. Для старой отладочной версии может потребоваться переустановка.") })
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
            AlertDialog.Builder(activity).setTitle("Разрешение на установку")
                .setMessage("Разрешите установку из Party Game, затем снова нажмите «Проверить обновления».")
                .setPositiveButton("Настройки") { _, _ -> activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))) }
                .setNegativeButton("Отмена", null).show()
            return
        }
        val release = pendingRelease ?: return
        busy = true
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
                    message("Проверка обновления не пройдена. Скачайте его повторно.")
                } else if (canInstall()) {
                    val uri = FileProvider.getUriForFile(activity, activity.packageName + ".updates", file)
                    runCatching {
                        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }.onFailure { message("Не удалось открыть установщик. Повторите проверку обновлений.") }
                }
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
            require(status in 300..399 && location != null) { "HTTP $status" }
            url = URL(url, location)
        }
        error("Too many redirects")
    }

    @Suppress("DEPRECATION")
    private fun version(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    private fun installedVersion(): Long = version(activity.packageManager.getPackageInfo(activity.packageName, 0))
    private fun message(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    private fun ui(action: () -> Unit) = activity.runOnUiThread { if (!closed && !activity.isFinishing && !activity.isDestroyed) action() }
    fun close() { closed = true; executor.shutdownNow() }
}
