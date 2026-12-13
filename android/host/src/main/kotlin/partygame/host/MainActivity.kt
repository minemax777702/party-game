package partygame.host

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.text.InputFilter
import android.view.View
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var info: TextView
    private lateinit var start: Button
    private lateinit var name: EditText
    private lateinit var updates: Button
    private lateinit var restoreRoom: Button
    private lateinit var updateManager: UpdateManager
    private val handler = Handler(Looper.getMainLooper())
    private var starting = false
    private val update = object : Runnable {
        override fun run() {
            if (starting && (service?.server != null || service?.failure != null)) { starting = false; showServer() }
            handler.postDelayed(this, 250)
        }
    }
    private var web: WebView? = null
    private var bound = false
    private var service: HostService? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as HostService.LocalBinder).service
            showServer()
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null; showServer() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff11131b.toInt())
            val space = (16 * resources.displayMetrics.density).toInt()
            setPadding(space, space, space, space)
        }
        info = TextView(this).apply { textSize = 17f; setTextColor(0xffe6e9f4.toInt()); text = "Party Game\nПодключите телефон и телевизор к одной сети Wi-Fi." }
        start = Button(this).apply { text = "Создать игру"; isAllCaps = false; setTextColor(0xff11131b.toInt()); backgroundTintList = android.content.res.ColorStateList.valueOf(0xffb7f36a.toInt()); setOnClickListener { startGame() } }
        name = EditText(this).apply {
            hint = "Ваше имя"
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(24))
            setTextColor(Color.WHITE)
            setHintTextColor(0xffa9b0c1.toInt())
            setText(getPreferences(MODE_PRIVATE).getString("playerName", ""))
            val inset = (14 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            background = GradientDrawable().apply { setColor(0xff232838.toInt()); cornerRadius = inset.toFloat() }
        }
        root.addView(info)
        root.addView(name, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (20 * resources.displayMetrics.density).toInt(); bottomMargin = (12 * resources.displayMetrics.density).toInt() })
        root.addView(start)
        updateManager = UpdateManager(this) { !starting && service?.server == null }
        updates = Button(this).apply {
            text = "Проверить обновления"
            isAllCaps = false
            setOnClickListener { updateManager.checkManually() }
        }
        root.addView(updates)
        restoreRoom = Button(this).apply { text = "Восстановить комнату"; isAllCaps = false; setOnClickListener { startGame(true) } }
        root.addView(restoreRoom)
        restoreRoom.visibility = if (java.io.File(filesDir, "active-room.bin").exists()) View.VISIBLE else View.GONE
        setContentView(root)
        bindHost()
        handler.post(update)
        updateManager.checkAutomatically()
    }

    private fun bindHost() {
        if (!bound) bound = bindService(Intent(this, HostService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    private fun startGame(restore: Boolean = false) {
        if (starting) return
        val playerName = name.text.toString().trim()
        if (!restore && (playerName.isEmpty() || playerName.any { it.isISOControl() })) { name.error = "Введите имя"; return }
        getPreferences(MODE_PRIVATE).edit().putString("playerName", playerName).apply()
        val address = localAddress()
        if (address == null) { info.text = "Локальная сеть не найдена. Подключитесь к Wi-Fi или включите точку доступа."; return }
        val intent = Intent(this, HostService::class.java).putExtra("address", address).putExtra("name", playerName).putExtra("restore", restore)
        starting = true
        start.isEnabled = false
        info.text = "Создание комнаты…"
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        bindHost()

    }

    private fun showServer() {
        val server = service?.server
        if (server == null) {
            if (starting) return
            updates.visibility = View.VISIBLE
            restoreRoom.visibility = if (java.io.File(filesDir, "active-room.bin").exists()) View.VISIBLE else View.GONE
            name.visibility = View.VISIBLE
            start.isEnabled = true
            web?.let { root.removeView(it); it.destroy() }
            web = null
            info.text = service?.failure ?: "Party Game\nПодключите телефон и телевизор к одной сети Wi-Fi."
            start.text = "Создать игру"
            start.setOnClickListener { startGame() }
            return
        }
        updates.visibility = View.GONE
        restoreRoom.visibility = View.GONE
        name.visibility = View.GONE
        start.isEnabled = true
        info.text = "Party Game"
        start.text = "Закрыть лобби"
        start.setOnClickListener {
            service?.closeRoom()
            if (bound) { unbindService(connection); bound = false }
            stopService(Intent(this, HostService::class.java))
            service = null
            showServer()
        }
        if (web == null) {
            web = WebView(this).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest): Boolean =
                        request.url.host != server.address || request.url.port != 8080
                }
                val session = server.hostSession
                loadUrl("http://${server.address}:8080/host#${session.playerId}:${session.token}")
            }
            root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun localAddress(): String? {
        val manager = getSystemService(ConnectivityManager::class.java)
        for (network in manager.allNetworks) {
            val caps = manager.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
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
        updateManager.close()
        handler.removeCallbacks(update)
        if (bound) unbindService(connection)
        web?.destroy()
        super.onDestroy()
    }
}
