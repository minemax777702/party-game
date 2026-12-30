package partygame.host

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import partygame.server.GameServer
import partygame.server.PartyGameHostFactory

class HostService : Service() {
    inner class LocalBinder : Binder() { val service get() = this@HostService }
    private val binder = LocalBinder()
    var server: GameServer? = null
        private set
    var failure: String? = null
        private set
    private var wakeLock: PowerManager.WakeLock? = null
    private val networkHandler = Handler(Looper.getMainLooper())
    var recoveryPending = false
        private set
    private var retryDelay = 3000L
    private val networkCheck = object : Runnable {
        override fun run() {
            val current = server
            val address = localAddress()
            if (address == null && current != null) {
                recoveryPending = true
            }
            if (address != null && (recoveryPending || current != null && address != current.address)) {
                try {
                    if (current != null) {
                        recoveryPending = true
                        current.flushCheckpoint()
                        server = null
                        current.shutdown()
                    }
                    val preferences = getSharedPreferences("host-recovery", MODE_PRIVATE)
                    startRoom(address, preferences.getString("name", "Игрок 1") ?: "Игрок 1", true)
                    preferences.edit().putString("address", address).apply()
                    recoveryPending = false
                    retryDelay = 3000L
                    failure = null
                } catch (error: Exception) {
                    recoveryPending = true
                    failure = error.message ?: "Не удалось восстановить сервер"
                    retryDelay = (retryDelay * 2).coerceAtMost(30000L)
                }
                notifyState()
            }
            networkHandler.postDelayed(this, retryDelay)
        }
    }

    private fun localAddress(): String? {
        val manager = getSystemService(ConnectivityManager::class.java)
        for (network in manager.allNetworks) {
            val capabilities = manager.getNetworkCapabilities(network) ?: continue
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
            manager.getLinkProperties(network)?.linkAddresses?.firstOrNull {
                it.address is Inet4Address && !it.address.isLoopbackAddress
            }?.address?.hostAddress?.let { return it }
        }
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && (it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("swlan")) }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }

    private fun startRoom(address: String, name: String, restore: Boolean) {
        val candidate = GameServer(assets, address, name, java.io.File(filesDir, "game-history-v2.json"), java.io.File(filesDir, "active-room-v2.bin"), restore, PartyGameHostFactory)
        try {
            candidate.launch()
            server = candidate
        } catch (error: Exception) {
            runCatching { candidate.shutdown() }
            throw error
        }
    }

    private val listeners = linkedSetOf<() -> Unit>()

    fun observe(listener: () -> Unit) { listeners.add(listener); listener() }
    fun removeObserver(listener: () -> Unit) { listeners.remove(listener) }
    private fun notifyState() { listeners.toList().forEach { it() } }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { closeRoom(); return START_NOT_STICKY }
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("game", "Локальная комната", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "game") else Notification.Builder(this)
        startForeground(1, notification.setContentTitle("Party Game").setContentText("Комната запущена")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentIntent(open).setOngoing(true).build())
        if (server == null && !recoveryPending) {
            val preferences = getSharedPreferences("host-recovery", MODE_PRIVATE)
            val address = localAddress() ?: intent?.getStringExtra("address") ?: preferences.getString("address", null)
            if (intent == null && preferences.getString("address", null) != null && localAddress() == null) {
                recoveryPending = true
                acquireWakeLock()
                networkHandler.removeCallbacks(networkCheck)
                networkHandler.postDelayed(networkCheck, 3000)
                notifyState()
                return START_STICKY
            }
            if (address == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
            failure = null
            try {
                startRoom(address, intent?.getStringExtra("name") ?: preferences.getString("name", "Игрок 1") ?: "Игрок 1", intent?.getBooleanExtra("restore", false) ?: true)
                acquireWakeLock()
                preferences.edit().putString("address", address).putString("name", intent?.getStringExtra("name") ?: preferences.getString("name", "Игрок 1")).apply()
                failure = null
            } catch (error: Exception) {
                failure = error.message ?: "Не удалось запустить сервер"
                server?.shutdown()
                server = null
                if (intent == null && preferences.getString("address", null) != null) {
                    recoveryPending = true
                    acquireWakeLock()
                } else {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        networkHandler.removeCallbacks(networkCheck)
        if (server != null || recoveryPending) networkHandler.postDelayed(networkCheck, 3000)
        notifyState()
        return if (server != null || recoveryPending) START_STICKY else START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PartyGame:Host").also { it.acquire() }
    }

    fun closeRoom() {
        recoveryPending = false
        networkHandler.removeCallbacks(networkCheck)
        if (server == null) {
            android.util.AtomicFile(java.io.File(filesDir, "active-room-v2.bin")).delete()
            android.util.AtomicFile(java.io.File(filesDir, "active-room-v2.bin.previous")).delete()
        }
        getSharedPreferences("host-recovery", MODE_PRIVATE).edit().clear().commit()
        server?.discardRoom()
        server?.shutdown()
        server = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        networkHandler.removeCallbacks(networkCheck)
        server?.shutdown()
        server = null
        wakeLock?.let { if (it.isHeld) it.release() }
        listeners.clear()
        super.onDestroy()
    }
}
