package partygame.host

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.ConnectivityManager
import android.net.Uri
import partygame.game.GamePackageLimits
import android.os.Process
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.text.InputFilter
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity() {
    private val backgroundColor = 0xff11131b.toInt()
    private val panelColor = 0xff1a1e29.toInt()
    private val surfaceColor = 0xff242a38.toInt()
    private val strokeColor = 0xff343a48.toInt()
    private val accentColor = 0xffc5f477.toInt()
    private val textColor = 0xfff4f5f7.toInt()
    private val mutedColor = 0xffa9b0c1.toInt()

    private lateinit var root: FrameLayout
    private lateinit var landing: ScrollView
    private lateinit var name: EditText
    private lateinit var status: TextView
    private lateinit var create: Button
    private lateinit var restore: Button
    private lateinit var updates: Button
    private lateinit var progress: ProgressBar
    private lateinit var updateManager: UpdateManager

    private val packagePickerRequest = 7104
    private var packagePickerCallback: ValueCallback<Array<Uri>>? = null
    private var packagePickerInFlight = false
    private var web: WebView? = null
    private var currentRoomUrl: String? = null
    private var isActivityResumed = false
    private var starting = false
    private var bound = false
    private var service: HostService? = null
    private var closingDialog: AlertDialog? = null
    private var observed = false
    private var initialUpdateChecked = false

    private val stateObserver: () -> Unit = {
        val active = service?.server
        if (active != null) {
            starting = false
            showRoom(active.address, active.hostSession.playerId, active.hostSession.token)
        } else {
            val failure = service?.failure
            if (failure != null || !starting) {
                starting = false
                showLanding(failure)
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as HostService.LocalBinder).service
            observed = true
            service?.observe(stateObserver)
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            observed = false
            service = null
            starting = false
            showLanding("Соединение с игровой комнатой потеряно.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        root = FrameLayout(this).apply { setBackgroundColor(backgroundColor) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            insets
        }
        updateManager = UpdateManager(this) { !starting && service?.server == null }
        landing = buildLanding()
        root.addView(landing, FrameLayout.LayoutParams(-1, -1))
        landing.visibility = View.INVISIBLE
        progress = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(accentColor)
        }
        root.addView(progress, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER))
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        bindHost()
        if (!bound) showLanding(null)
    }

    private fun buildLanding(): ScrollView {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(32), dp(24), dp(28))
        }
        val mark = ImageView(this).apply { setImageResource(partygame.host.R.drawable.ic_party_game) }
        content.addView(mark, LinearLayout.LayoutParams(dp(86), dp(86)).apply { bottomMargin = dp(18) })
        content.addView(label("Party Game", 34, textColor, true).apply {
            gravity = Gravity.CENTER
            text = SpannableString("Party Game").apply {
                setSpan(ForegroundColorSpan(accentColor), 6, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        })
        content.addView(label("Игровая комната для компании", 16, mutedColor).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(30) })

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(panelColor, 22, strokeColor)
            setPadding(dp(18), dp(20), dp(18), dp(18))
        }
        card.addView(label("Ваше имя", 14, mutedColor, true))
        name = EditText(this).apply {
            hint = "Введите имя игрока"
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(24))
            setTextColor(textColor)
            setHintTextColor(mutedColor)
            textSize = 16f
            setText(getPreferences(MODE_PRIVATE).getString("playerName", ""))
            background = shape(backgroundColor, 13, strokeColor)
            setPadding(dp(14), 0, dp(14), 0)
        }
        card.addView(name, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(9); bottomMargin = dp(14) })
        create = actionButton("Создать комнату", true) { startGame(false) }
        card.addView(create, LinearLayout.LayoutParams(-1, dp(54)))
        restore = actionButton("Восстановить комнату", false) { startGame(true) }
        card.addView(restore, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        content.addView(card, LinearLayout.LayoutParams(-1, -2))

        status = label("Подключите телевизор и смартфоны к одной сети Wi-Fi.", 14, mutedColor).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18); bottomMargin = dp(22) })
        updates = actionButton("Проверить обновления", false) { updateManager.checkManually() }
        content.addView(updates, LinearLayout.LayoutParams(-1, dp(48)))
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun shape(color: Int, radius: Int, stroke: Int? = null) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun actionButton(title: String, primary: Boolean, action: () -> Unit) =
        Button(this).apply {
            text = title
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            isAllCaps = false
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(if (primary) 0xff34402a.toInt() else mutedColor, if (primary) 0xff17210e.toInt() else textColor)
            ))
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), 0, dp(12), 0)
            background = RippleDrawable(
                ColorStateList.valueOf(if (primary) 0x22111111 else 0x22ffffff),
                shape(if (primary) accentColor else surfaceColor, 13, if (primary) accentColor else strokeColor),
                null
            )
            stateListAnimator = null
            setOnClickListener { action() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    private fun bindHost() {
        if (!bound) bound = bindService(Intent(this, HostService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    private fun detachService() {
        if (observed) service?.removeObserver(stateObserver)
        observed = false
        if (bound) unbindService(connection)
        bound = false
        service = null
    }

    private fun startGame(recover: Boolean) {
        if (starting) return
        val playerName = name.text.toString().trim()
        if (!recover && (playerName.isEmpty() || playerName.any { it.isISOControl() })) {
            name.error = "Введите имя"
            name.requestFocus()
            return
        }
        val address = localAddress()
        if (address == null) {
            status.text = "Локальная сеть не найдена. Подключитесь к Wi-Fi или включите точку доступа."
            return
        }
        getPreferences(MODE_PRIVATE).edit().putString("playerName", playerName).apply()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(name.windowToken, 0)
        name.clearFocus()
        starting = true
        create.isEnabled = false
        restore.isEnabled = false
        updates.isEnabled = false
        status.text = if (recover) "Восстановление комнаты…" else "Создание комнаты…"
        val intent = Intent(this, HostService::class.java).putExtra("address", address)
            .putExtra("name", playerName).putExtra("restore", recover)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            bindHost()
        } catch (error: Exception) {
            starting = false
            showLanding(error.message ?: "Не удалось создать комнату")
        }
    }

    private fun showLanding(failure: String?) {
        if (isFinishing || isDestroyed) return
        destroyWeb()
        progress.visibility = View.GONE
        landing.visibility = View.VISIBLE
        create.isEnabled = true
        restore.isEnabled = true
        updates.isEnabled = true
        restore.visibility = if (java.io.File(filesDir, "active-room-v2.bin").exists()) View.VISIBLE else View.GONE
        status.text = failure ?: "Подключите телевизор и смартфоны к одной сети Wi-Fi."
        if (!initialUpdateChecked) {
            initialUpdateChecked = true
            val skipAutomaticUpdates = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                intent.getBooleanExtra("partygame.host.SKIP_AUTOMATIC_UPDATES", false)
            if (!skipAutomaticUpdates) updateManager.checkAutomatically()
        }
    }

    private fun showRoom(address: String, playerId: String, token: String) {
        if (isFinishing || isDestroyed) return
        val origin = "http://$address:8080"
        val roomUrl = "$origin/host"
        if (web != null && currentRoomUrl == roomUrl) return
        destroyWeb()
        landing.visibility = View.GONE
        progress.visibility = View.GONE
        currentRoomUrl = roomUrl
        val view = WebView(this).apply {
            setBackgroundColor(backgroundColor)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean {
                    if (webView !== web || webView.url?.substringBefore('#') != roomUrl ||
                        fileChooserParams.mode != FileChooserParams.MODE_OPEN || fileChooserParams.isCaptureEnabled ||
                        packagePickerInFlight) {
                        filePathCallback.onReceiveValue(null)
                        return true
                    }
                    packagePickerCallback = filePathCallback
                    packagePickerInFlight = true
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                    }
                    try {
                        startActivityForResult(intent, packagePickerRequest)
                    } catch (_: android.content.ActivityNotFoundException) {
                        packagePickerInFlight = false
                        finishPackagePicker(null)
                        Toast.makeText(this@MainActivity, "Не найдено приложение для выбора файла", Toast.LENGTH_LONG).show()
                    } catch (_: SecurityException) {
                        packagePickerInFlight = false
                        finishPackagePicker(null)
                        Toast.makeText(this@MainActivity, "Не удалось открыть файлы", Toast.LENGTH_LONG).show()
                    }
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    if (url.scheme == "partygame") {
                        if (request.isForMainFrame && view.url?.substringBefore('#') == roomUrl) {
                            when (url.host) {
                                "close-room" -> confirmClose()
                            }
                        }
                        return true
                    }
                    return url.scheme != "http" || url.host != address || url.port != 8080
                }
            }
        }
        web = view
        if (!isActivityResumed) view.onPause()
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        view.loadUrl("$roomUrl#$playerId:$token")
    }

    private fun confirmClose() {
        if (closingDialog?.isShowing == true) return
        closingDialog = AlertDialog.Builder(this)
            .setTitle("Закрыть комнату?")
            .setMessage("Все игроки будут отключены. Незавершённая партия не сохранится.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Закрыть") { _, _ ->
                service?.closeRoom()
                detachService()
                stopService(Intent(this, HostService::class.java))
                starting = false
                showLanding(null)
            }.create()
        closingDialog?.show()
    }

    @Deprecated("Android back navigation")
    override fun onBackPressed() {
        if (web != null) confirmClose() else super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        web?.onResume()
    }

    override fun onPause() {
        isActivityResumed = false
        web?.onPause()
        super.onPause()
    }

    private fun finishPackagePicker(uri: Uri?) {
        val callback = packagePickerCallback
        packagePickerCallback = null
        callback?.onReceiveValue(uri?.let { arrayOf(it) })
    }

    private fun validPackageUri(uri: Uri): Boolean {
        if (uri.scheme != "content" || !DocumentsContract.isDocumentUri(this, uri) ||
            checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED) return false
        val provider = packageManager.resolveContentProvider(uri.authority ?: return false, 0)
        if (provider?.packageName == packageName) return false
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use false
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                name?.endsWith(".siq", ignoreCase = true) == true &&
                    (size == null || size in 1L..GamePackageLimits.MAX_ARCHIVE_BYTES)
            } == true
        }.getOrDefault(false)
    }

    @Deprecated("Storage Access Framework result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != packagePickerRequest) return
        packagePickerInFlight = false
        if (packagePickerCallback == null) return
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            finishPackagePicker(null)
            return
        }
        if (!validPackageUri(uri)) {
            finishPackagePicker(null)
            Toast.makeText(this, "Выберите файл .siq размером до 512 МБ", Toast.LENGTH_LONG).show()
            return
        }
        finishPackagePicker(uri)
    }

    private fun destroyWeb() {
        finishPackagePicker(null)
        web?.let { view ->
            view.onPause()
            view.stopLoading()
            root.removeView(view)
            view.webChromeClient = null
            view.webViewClient = WebViewClient()
            view.removeAllViews()
            view.destroy()
        }
        web = null
        currentRoomUrl = null
    }

    private fun localAddress(): String? {
        val manager = getSystemService(ConnectivityManager::class.java)
        for (network in manager.allNetworks) {
            val capabilities = manager.getNetworkCapabilities(network) ?: continue
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
            manager.getLinkProperties(network)?.linkAddresses?.map { it.address }
                ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress?.let { return it }
        }
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && (it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("swlan")) }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }

    override fun onDestroy() {
        closingDialog?.dismiss()
        updateManager.close()
        detachService()
        destroyWeb()
        super.onDestroy()
    }
}
