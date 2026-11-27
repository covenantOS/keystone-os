package ai.keystoneos.daemon

import ai.keystoneos.daemon.ui.FluidPillState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

data class LocalReceipt(
    val timestamp: String,
    val method: String,
    val summary: String,
    val ok: Boolean
)

data class DaemonRuntimeState(
    val serviceRunning: Boolean = false,
    val wsPort: Int = 8765,
    val wsClientCount: Int = 0,
    val keystoneTunnelConnected: Boolean = false,
    val keystoneTunnelUrl: String = "",
    val shizukuGranted: Boolean = false,
    val fluidPill: FluidPillState = FluidPillState(),
    val receipts: List<LocalReceipt> = emptyList()
)

object DaemonState {
    private val _state = MutableStateFlow(DaemonRuntimeState())
    val state: StateFlow<DaemonRuntimeState> = _state.asStateFlow()

    @Volatile
    private var pendingApprovalCallback: ((Boolean) -> Unit)? = null

    fun setServiceRunning(running: Boolean, port: Int = 8765) {
        _state.update { it.copy(serviceRunning = running, wsPort = port) }
    }

    fun setWsClientCount(count: Int) {
        _state.update { it.copy(wsClientCount = count) }
    }

    fun setKeystoneTunnel(connected: Boolean, url: String = _state.value.keystoneTunnelUrl) {
        _state.update { it.copy(keystoneTunnelConnected = connected, keystoneTunnelUrl = url) }
    }

    fun setShizukuGranted(granted: Boolean) {
        _state.update { it.copy(shizukuGranted = granted) }
    }

    fun showFluidPill(
        agentLabel: String,
        statusText: String,
        approvalTitle: String? = null,
        approvalDetail: String? = null,
        onDecision: ((Boolean) -> Unit)? = null
    ) {
        pendingApprovalCallback = onDecision
        _state.update {
            it.copy(
                fluidPill = FluidPillState(
                    visible = true,
                    agentLabel = agentLabel,
                    statusText = statusText,
                    pendingApprovalTitle = approvalTitle,
                    pendingApprovalDetail = approvalDetail
                )
            )
        }
    }

    fun resolveApproval(approved: Boolean) {
        val cb = pendingApprovalCallback
        pendingApprovalCallback = null
        _state.update {
            it.copy(
                fluidPill = it.fluidPill.copy(
                    pendingApprovalTitle = null,
                    pendingApprovalDetail = null,
                    statusText = if (approved) "Approved" else "Denied"
                )
            )
        }
        cb?.invoke(approved)
    }

    fun hideFluidPill() {
        pendingApprovalCallback?.invoke(false)
        pendingApprovalCallback = null
        _state.update { it.copy(fluidPill = it.fluidPill.copy(visible = false)) }
    }

    fun addReceipt(method: String, summary: String, ok: Boolean) {
        val entry = LocalReceipt(
            timestamp = Instant.now().toString(),
            method = method,
            summary = summary,
            ok = ok
        )
        _state.update { current ->
            current.copy(receipts = (listOf(entry) + current.receipts).take(50))
        }
    }
}
