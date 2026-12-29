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
        if (server == null) {
            val preferences = getSharedPreferences("host-recovery", MODE_PRIVATE)
            val address = intent?.getStringExtra("address") ?: preferences.getString("address", null)
            if (address == null) { stopSelf(); return START_NOT_STICKY }
            failure = null
            try {
                server = GameServer(assets, address, intent?.getStringExtra("name") ?: preferences.getString("name", "Игрок 1") ?: "Игрок 1", java.io.File(filesDir, "game-history-v2.json"), java.io.File(filesDir, "active-room-v2.bin"), intent?.getBooleanExtra("restore", false) ?: true, PartyGameHostFactory).also { it.launch() }
                wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PartyGame:Host").also { it.acquire() }
                preferences.edit().putString("address", address).putString("name", intent?.getStringExtra("name") ?: preferences.getString("name", "Игрок 1")).apply()
                failure = null
            } catch (error: Exception) {
                failure = error.message ?: "Не удалось запустить сервер"
                server?.shutdown()
                server = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        notifyState()
        return if (server != null) START_STICKY else START_NOT_STICKY
    }

    fun closeRoom() {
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
        server?.shutdown()
        server = null
        wakeLock?.let { if (it.isHeld) it.release() }
        listeners.clear()
        super.onDestroy()
    }
}
