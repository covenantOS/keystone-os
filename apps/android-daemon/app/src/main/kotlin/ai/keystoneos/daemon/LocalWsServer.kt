package ai.keystoneos.daemon

import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import java.net.InetSocketAddress

/**
 * Lightweight local / Tailscale WebSocket RPC server.
 * Validates Bearer token when configured so only authorized Keystone Code / MCP clients connect.
 */
class LocalWsServer(
    port: Int,
    private val expectedToken: String?,
    private val rpcBridge: RpcBridge
) : WebSocketServer(InetSocketAddress(port)) {

    init {
        isReuseAddr = true
    }

    override fun onStart() {
        DaemonState.setServiceRunning(true, port)
        DaemonState.addReceipt("daemon.ws", "Listening on ws://0.0.0.0:$port/rpc", true)
    }

    override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
        if (!expectedToken.isNullOrBlank()) {
            val auth = handshake.getFieldValue("Authorization")
            if (auth != "Bearer $expectedToken") {
                conn.close(4001, "Unauthorized")
                DaemonState.addReceipt("daemon.auth", "Rejected unauthorized WS client", false)
                return
            }
        }
        DaemonState.setWsClientCount(connections.size)
        DaemonState.addReceipt("daemon.connect", "MCP client connected", true)
    }

    override fun onMessage(conn: WebSocket, message: String) {
        val response = rpcBridge.handleRequest(message)
        conn.send(response)
    }

    override fun onClose(conn: WebSocket, code: Int, reason: String?, remote: Boolean) {
        DaemonState.setWsClientCount(connections.size)
    }

    override fun onError(conn: WebSocket?, ex: Exception) {
        DaemonState.addReceipt("daemon.error", ex.message ?: "WebSocket error", false)
    }
}
