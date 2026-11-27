package ai.keystoneos.daemon

import ai.keystoneos.daemon.ui.FluidPillOverlay
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Keeps the Local/Tailscale WebSocket RPC server, Keystone Reverse Tunnel,
 * Ghost Display manager, and ColorOS-inspired Fluid Pill overlay alive.
 */
class DaemonForegroundService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var ghostDisplayManager: GhostDisplayManager
    private lateinit var rpcBridge: RpcBridge
    private var localWsServer: LocalWsServer? = null
    private var keystoneTunnel: KeystoneTunnelClient? = null
    private var overlayView: ComposeView? = null

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        ghostDisplayManager = GhostDisplayManager(this)
        rpcBridge = RpcBridge(this, ghostDisplayManager)

        startForeground(NOTIFICATION_ID, buildNotification())
        attachFluidPillOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val port = prefs.getInt(KEY_WS_PORT, 8765)
        val daemonToken = prefs.getString(KEY_DAEMON_TOKEN, null)
        val tunnelUrl = prefs.getString(KEY_TUNNEL_URL, "").orEmpty()
        val tunnelToken = prefs.getString(KEY_TUNNEL_TOKEN, null)

        if (localWsServer == null) {
            localWsServer = LocalWsServer(port, daemonToken, rpcBridge).also { it.start() }
        }

        if (tunnelUrl.isNotBlank() && keystoneTunnel == null) {
            keystoneTunnel = KeystoneTunnelClient(tunnelUrl, tunnelToken, rpcBridge).also {
                it.start()
            }
        }

        DaemonState.setShizukuGranted(ShizukuExecutor.isAvailable())
        return START_STICKY
    }

    override fun onDestroy() {
        keystoneTunnel?.stop()
        keystoneTunnel = null
        try {
            localWsServer?.stop(1000)
        } catch (_: Throwable) {
        }
        localWsServer = null
        detachFluidPillOverlay()
        DaemonState.setServiceRunning(false)
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun attachFluidPillOverlay() {
        if (!Settings.canDrawOverlays(this) || overlayView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 48
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@DaemonForegroundService)
            setViewTreeSavedStateRegistryOwner(this@DaemonForegroundService)
            setContent {
                val state by DaemonState.state.collectAsState()
                FluidPillOverlay(
                    state = state.fluidPill,
                    onApprove = { DaemonState.resolveApproval(true) },
                    onDeny = { DaemonState.resolveApproval(false) },
                    onStopAgent = { DaemonState.hideFluidPill() }
                )
            }
        }
        wm.addView(view, params)
        overlayView = view
    }

    private fun detachFluidPillOverlay() {
        val view = overlayView ?: return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        try {
            wm.removeView(view)
        } catch (_: Throwable) {
        }
        overlayView = null
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "KeystoneOS Agent Daemon",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("KeystoneOS Daemon Active")
            .setContentText("MCP bridge & Fluid Pill ready for Keystone Code / Keystone Cloud")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "keystoneos_daemon"
        const val NOTIFICATION_ID = 7001
        const val PREFS_NAME = "keystoneos_prefs"
        const val KEY_WS_PORT = "ws_port"
        const val KEY_DAEMON_TOKEN = "daemon_token"
        const val KEY_TUNNEL_URL = "tunnel_url"
        const val KEY_TUNNEL_TOKEN = "tunnel_token"
    }
}
