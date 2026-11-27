package ai.keystoneos.daemon

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Outbound authenticated WSS reverse tunnel to Keystone Cloud / Keystone Computers.
 * Works cleanly behind carrier CGNAT and survives Wi-Fi <-> 5G handoffs with no open ports.
 */
class KeystoneTunnelClient(
    private val tunnelUrl: String,
    private val bearerToken: String?,
    private val rpcBridge: RpcBridge
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private var socket: WebSocket? = null
    private var backoffMs = 2_000L

    fun start() {
        if (tunnelUrl.isBlank()) return
        if (!running.compareAndSet(false, true)) return
        connect()
    }

    fun stop() {
        running.set(false)
        mainHandler.removeCallbacksAndMessages(null)
        socket?.close(1000, "Daemon stopped")
        socket = null
        DaemonState.setKeystoneTunnel(false, tunnelUrl)
    }

    private fun connect() {
        if (!running.get()) return
        val reqBuilder = Request.Builder().url(tunnelUrl)
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }

        socket = client.newWebSocket(
            reqBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    backoffMs = 2_000L
                    DaemonState.setKeystoneTunnel(true, tunnelUrl)
                    DaemonState.addReceipt("keystone.tunnel", "Connected to Keystone tunnel", true)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val reply = rpcBridge.handleRequest(text)
                    webSocket.send(reply)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    DaemonState.setKeystoneTunnel(false, tunnelUrl)
                    scheduleReconnect()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    DaemonState.setKeystoneTunnel(false, tunnelUrl)
                    scheduleReconnect()
                }
            }
        )
    }

    private fun scheduleReconnect() {
        if (!running.get()) return
        val delay = backoffMs
        backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
        mainHandler.postDelayed({ connect() }, delay)
    }
}
