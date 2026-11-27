package ai.keystoneos.daemon

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0B0D11),
                    surface = Color(0xFF151820),
                    primary = Color(0xFF3B82F6)
                )
            ) {
                KeystoneDashboard(
                    context = this,
                    onStartDaemon = {
                        startForegroundService(Intent(this, DaemonForegroundService::class.java))
                    },
                    onStopDaemon = {
                        stopService(Intent(this, DaemonForegroundService::class.java))
                    }
                )
            }
        }
    }
}

@Composable
private fun KeystoneDashboard(
    context: Context,
    onStartDaemon: () -> Unit,
    onStopDaemon: () -> Unit
) {
    val state by DaemonState.state.collectAsState()
    val prefs = remember {
        context.getSharedPreferences(DaemonForegroundService.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var tunnelUrl by remember {
        mutableStateOf(prefs.getString(DaemonForegroundService.KEY_TUNNEL_URL, "").orEmpty())
    }
    var daemonToken by remember {
        mutableStateOf(prefs.getString(DaemonForegroundService.KEY_DAEMON_TOKEN, "").orEmpty())
    }

    val accessibilityReady = AgentAccessibilityService.instance != null
    val notificationsReady = AgentNotificationListener.instance != null
    val overlayReady = Settings.canDrawOverlays(context)
    val shizukuReady = ShizukuExecutor.isAvailable()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D11))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "KeystoneOS",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "AI-native Android bridge for Keystone Code, official CLIs & Keystone Computers",
            color = Color(0xFF9AA2B1),
            fontSize = 13.sp
        )

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151820),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (state.serviceRunning) "Daemon Online" else "Daemon Offline",
                            color = if (state.serviceRunning) Color(0xFF4ADE80) else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Local/Tailscale WS :${state.wsPort} • ${state.wsClientCount} clients",
                            color = Color(0xFF9AA2B1),
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = { if (state.serviceRunning) onStopDaemon() else onStartDaemon() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.serviceRunning) Color(0xFFEF4444) else Color(0xFF3B82F6)
                        )
                    ) {
                        Text(if (state.serviceRunning) "Stop" else "Start")
                    }
                }

                OutlinedButton(
                    onClick = {
                        DaemonState.showFluidPill(
                            agentLabel = "Claude Code (Keystone Code)",
                            statusText = "Waiting for confirmation",
                            approvalTitle = "Send SMS reply to Mike?",
                            approvalDetail = "“On my way, be there in 10 minutes.”"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Preview Fluid Pill Approval")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151820),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Permissions", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                PermissionRow("Accessibility (UI Tree + Skills)", accessibilityReady) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                PermissionRow("Notification Access", notificationsReady) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                PermissionRow("Fluid Pill Overlay", overlayReady) {
                    val uri = Uri.parse("package:${context.packageName}")
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri))
                }
                PermissionRow("Shizuku (No-Root Shell)", shizukuReady) {
                    ShizukuExecutor.requestPermission()
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151820),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Keystone Tunnel & Auth", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                OutlinedTextField(
                    value = tunnelUrl,
                    onValueChange = { tunnelUrl = it },
                    label = { Text("Keystone WSS Tunnel URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = daemonToken,
                    onValueChange = { daemonToken = it },
                    label = { Text("Local / Tailscale Bearer Token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        prefs.edit()
                            .putString(DaemonForegroundService.KEY_TUNNEL_URL, tunnelUrl.trim())
                            .putString(DaemonForegroundService.KEY_DAEMON_TOKEN, daemonToken.trim())
                            .apply()
                        DaemonState.addReceipt("config.save", "Saved tunnel & token locally", true)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Configuration")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151820),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Action Receipts", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (state.receipts.isEmpty()) {
                    Text("No agent actions recorded yet.", color = Color(0xFF9AA2B1), fontSize = 12.sp)
                } else {
                    state.receipts.take(10).forEach { r ->
                        Text(
                            text = "${if (r.ok) "✓" else "✕"} ${r.method} — ${r.summary}",
                            color = if (r.ok) Color(0xFFD5D9E0) else Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onConfigure: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${if (granted) "●" else "○"} $label",
            color = if (granted) Color(0xFF4ADE80) else Color(0xFFD5D9E0),
            fontSize = 13.sp
        )
        if (!granted) {
            OutlinedButton(onClick = onConfigure) {
                Text("Enable", fontSize = 12.sp)
            }
        }
    }
}
