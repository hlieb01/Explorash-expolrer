package com.explorash.app.feature.ftp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.DataConnectionConfigurationFactory
import org.apache.ftpserver.ftplet.FtpException
import org.apache.ftpserver.ftplet.UserManager
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.PropertiesUserManager
import org.apache.ftpserver.usermanager.impl.WritePermission
import org.apache.ftpserver.usermanager.ClearTextPasswordEncryptor
import org.apache.ftpserver.filesystem.nativefs.NativeFileSystemFactory
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

class FtpServerService : Service() {
    private var ftpServer: FtpServer? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var temporaryUserFile: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ftpServer != null) return START_STICKY

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification("Starting FTP server…"))
        try {
            startFtp()
        } catch (e: Exception) {
            FtpServerStatus.stopped(e.localizedMessage ?: "FTP server failed to start")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startFtp() {
        val password = generatePassword()
        val factory = FtpServerFactory()
        val dataConnection = DataConnectionConfigurationFactory().apply {
            passivePorts = PASSIVE_PORT_RANGE
            isActiveEnabled = false
        }
        val listener = ListenerFactory().apply {
            port = FTP_PORT
            dataConnectionConfiguration = dataConnection.createDataConnectionConfiguration()
        }
        factory.addListener("default", listener.createListener())

        // Register exactly one authenticated user; the server's default anonymous
        // account remains disabled unless explicitly configured otherwise.
        val user = BaseUser().apply {
            name = FTP_USERNAME
            this.password = password
            homeDirectory = FTP_HOME
            setEnabled(true)
            authorities = listOf(WritePermission())
        }
        val userFile = File(cacheDir, "ftp-user-${System.nanoTime()}.properties")
        temporaryUserFile = userFile
        check(userFile.createNewFile() || userFile.isFile) { "Unable to create FTP user data file" }
        val userManager = PropertiesUserManager(ClearTextPasswordEncryptor(), userFile, "ftp-admin")
        userManager.save(user)
        factory.userManager = userManager
        factory.fileSystem = NativeFileSystemFactory()

        val server = factory.createServer()
        server.start()
        ftpServer = server

        val ip = localIpv4()
        FtpServerStatus.update(FtpServerState(running = true, address = ip, username = FTP_USERNAME, password = password))
        acquireWifiLock()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIFICATION_ID, notification(if (ip != null) "FTP running at $ip:$FTP_PORT" else "FTP running; LAN IPv4 unavailable"))
    }

    private fun generatePassword(): String {
        // 192 bits from SecureRandom, encoded without ambiguous characters.
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789-_"
        val random = SecureRandom()
        return buildString(32) { repeat(32) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    private fun localIpv4(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .asSequence().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
    } catch (_: Exception) { null }

    @Suppress("DEPRECATION")
    private fun acquireWifiLock() {
        runCatching {
            val manager = getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiLock = manager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Explorash:FtpServer").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "FTP server", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Embedded FTP server controls"
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun notification(text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, FtpServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("Explorash FTP")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop", stopIntent).build())
            .build()
    }

    override fun onDestroy() {
        runCatching { ftpServer?.stop() }
        ftpServer = null
        runCatching { temporaryUserFile?.delete() }
        temporaryUserFile = null
        runCatching { wifiLock?.release() }
        wifiLock = null
        if (FtpServerStatus.state.value.running) FtpServerStatus.stopped()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }

    companion object {
        const val FTP_PORT = 2121
        const val FTP_HOME = "/storage/emulated/0/"
        const val FTP_USERNAME = "explorash"
        const val PASSIVE_PORT_RANGE = "50000-50020"
        const val ACTION_START = "com.explorash.app.feature.ftp.START"
        const val ACTION_STOP = "com.explorash.app.feature.ftp.STOP"
        private const val CHANNEL_ID = "explorash_ftp"
        private const val NOTIFICATION_ID = 2121

        fun start(context: Context) {
            val intent = Intent(context, FtpServerService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FtpServerService::class.java).setAction(ACTION_STOP))
        }
    }
}
