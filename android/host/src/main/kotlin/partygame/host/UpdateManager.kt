package partygame.host

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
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
    private data class Release(val versionCode: Long, val versionName: String, val sha256: String, val size: Long, val assetId: Long)
    private val credentials = UpdateCredentials(activity)
    private val executor = Executors.newSingleThreadExecutor()
    private val directory = File(activity.cacheDir, "updates")
    private val api = "https://api.github.com/repos/minemax777702/party-game"
    private val browser = "https://github.com/minemax777702/party-game/releases"
    private var busy = false
    private var closed = false
    private var pendingApk: File? = null

    fun checkAutomatically() {
        val token = credentials.read()
        if (token.isNotBlank()) check(token, false)
    }

    fun checkManually() {
        if (busy || !canInstall()) return
        pendingApk?.takeIf { it.isFile }?.let { install(it); return }
        val input = EditText(activity).apply {
            hint = "Токен GitHub (необязательно)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setText(credentials.read())
        }
        AlertDialog.Builder(activity).setTitle("Обновления")
            .setMessage("Для приватного репозитория нужен токен GitHub только с правом Contents: Read. Он хранится зашифрованным на устройстве. Без токена можно открыть страницу загрузки в браузере.")
            .setView(input)
            .setPositiveButton("Проверить") { _, _ ->
                val token = input.text.toString().trim()
                try { credentials.save(token); check(token, true) }
                catch (_: Exception) { check(token, true) }
            }
            .setNeutralButton("GitHub") { _, _ -> activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browser))) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun check(token: String, manual: Boolean) {
        if (busy || closed) return
        busy = true
        executor.execute {
            val result = runCatching { latest(token) }
            ui {
                busy = false
                result.fold(onSuccess = { release ->
                    if (release.versionCode <= installedVersion()) {
                        if (manual) message("Установлена последняя версия")
                    } else if (canInstall()) {
                        AlertDialog.Builder(activity).setTitle("Доступна версия ${release.versionName}")
                            .setMessage("Размер: ${(release.size + 1048575) / 1048576} МБ. Установка выполняется через системный установщик Android.")
                            .setPositiveButton("Скачать") { _, _ -> download(release, token) }
                            .setNegativeButton("Позже", null).show()
                    }
                }, onFailure = {
                    if (manual) message("Не удалось проверить обновления. Проверьте интернет и доступ к репозиторию.")
                })
            }
        }
    }

    private fun latest(token: String): Release {
        val releases = JSONArray(read("$api/releases?per_page=30", token, "application/vnd.github+json", 2_000_000))
        var newest: Release? = null
        for (index in 0 until releases.length()) {
            val item = releases.getJSONObject(index)
            if (item.optBoolean("draft") || !item.optString("tag_name").startsWith("beta-")) continue
            val assets = item.getJSONArray("assets")
            var metadataId = 0L
            var apkId = 0L
            for (position in 0 until assets.length()) {
                val asset = assets.getJSONObject(position)
                when (asset.getString("name")) {
                    "update.json" -> metadataId = asset.getLong("id")
                    "party-game.apk" -> apkId = asset.getLong("id")
                }
            }
            if (metadataId == 0L || apkId == 0L) continue
            val metadata = JSONObject(read("$api/releases/assets/$metadataId", token, "application/octet-stream", 16384))
            val release = Release(metadata.getLong("versionCode"), metadata.getString("versionName"),
                metadata.getString("sha256"), metadata.getLong("size"), apkId)
            require(release.sha256.matches(Regex("[a-f0-9]{64}")) && release.size in 1..100_000_000)
            if (newest == null || release.versionCode > newest.versionCode) newest = release
            // Releases are published in descending run order by a serialized workflow.
            break
        }
        return newest ?: error("No update")
    }

    private fun download(release: Release, token: String) {
        if (busy || !canInstall()) return
        busy = true
        message("Загрузка обновления")
        executor.execute {
            val result = runCatching {
                check(directory.exists() || directory.mkdirs())
                val temporary = File(directory, "update.tmp")
                val target = File(directory, "party-game.apk")
                temporary.delete()
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                val connection = connect("$api/releases/assets/${release.assetId}", token, "application/octet-stream")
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
                result.fold(onSuccess = { pendingApk = it; if (canInstall()) install(it) },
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
        if (!canInstall()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity).setTitle("Разрешение на установку")
                .setMessage("Разрешите установку из Party Game, затем снова нажмите «Проверить обновления».")
                .setPositiveButton("Настройки") { _, _ -> activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))) }
                .setNegativeButton("Отмена", null).show()
            return
        }
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".updates", file)
        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    private fun read(url: String, token: String, accept: String, limit: Int): String {
        val connection = connect(url, token, accept)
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

    private fun connect(address: String, token: String, accept: String): HttpURLConnection {
        var url = URL(address)
        repeat(5) {
            require(url.protocol == "https")
            val connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("User-Agent", "PartyGame-Android")
            if (url.host == "api.github.com" && token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            val status = connection.responseCode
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
