package ai.keystoneos.daemon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * JSON-RPC dispatcher for both local/Tailscale WebSocket clients and
 * outbound Keystone Reverse Tunnel sessions.
 */
class RpcBridge(
    private val context: Context,
    private val ghostDisplays: GhostDisplayManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun handleRequest(rawJson: String): String {
        val req = JSONObject(rawJson)
        val id = req.optString("id", "")
        val method = req.optString("method", "")
        val params = req.optJSONObject("params") ?: JSONObject()

        return try {
            DaemonState.showFluidPill("KeystoneOS Agent", "Running $method")
            val result: Any = when (method) {
                "device.state" -> {
                    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    JSONObject()
                        .put("batteryLevel", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
                        .put("charging", bm.isCharging)
                        .put("screenOn", pm.isInteractive)
                        .put("foregroundPackage", AgentAccessibilityService.instance?.foregroundPackage())
                        .put("foregroundActivity", JSONObject.NULL)
                        .put("driver", "daemon-ws")
                        .put("timestamp", Instant.now().toString())
                }

                "ui.tree" -> {
                    val nodes = AgentAccessibilityService.instance?.dumpSemanticTree().orEmpty()
                    JSONArray().apply {
                        nodes.forEach { n ->
                            put(
                                JSONObject()
                                    .put("ref", n.ref)
                                    .put("text", n.text)
                                    .put("contentDesc", n.contentDesc)
                                    .put("resourceId", n.resourceId)
                                    .put("className", n.className)
                                    .put("packageName", n.packageName)
                                    .put("clickable", n.clickable)
                                    .put("editable", n.editable)
                                    .put("scrollable", n.scrollable)
                                    .put("enabled", n.enabled)
                                    .put(
                                        "bounds",
                                        JSONObject()
                                            .put("left", n.left)
                                            .put("top", n.top)
                                            .put("right", n.right)
                                            .put("bottom", n.bottom)
                                            .put("centerX", (n.left + n.right) / 2)
                                            .put("centerY", (n.top + n.bottom) / 2)
                                    )
                            )
                        }
                    }
                }

                "apps.list" -> {
                    val includeSystem = params.optBoolean("includeSystem", false)
                    val pm = context.packageManager
                    val apps = pm.getInstalledApplications(0)
                    JSONArray().apply {
                        apps.forEach { app ->
                            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                            if (includeSystem || !isSystem) {
                                put(
                                    JSONObject()
                                        .put("packageName", app.packageName)
                                        .put("label", pm.getApplicationLabel(app).toString())
                                )
                            }
                        }
                    }
                }

                "apps.launch" -> {
                    val pkg = params.getString("packageName")
                    val displayId = if (params.has("displayId") && !params.isNull("displayId")) {
                        params.getInt("displayId")
                    } else null

                    if (displayId != null && ShizukuExecutor.isAvailable()) {
                        ShizukuExecutor.exec(
                            "cmd", "activity", "start-activity",
                            "--display", displayId.toString(),
                            "-p", pkg
                        )
                    } else {
                        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                            ?: throw IllegalArgumentException("No launchable intent for $pkg")
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                    JSONObject().put("launched", pkg)
                }

                "input.tap" -> {
                    val ref = params.optString("ref", "")
                    val displayId = if (params.has("displayId") && !params.isNull("displayId")) {
                        params.getInt("displayId")
                    } else null
                    val coords = if (ref.isNotEmpty()) {
                        val node = AgentAccessibilityService.instance?.findCachedNode(ref)
                            ?: throw IllegalArgumentException("Unknown ref $ref; call ui.tree first")
                        ((node.left + node.right) / 2f) to ((node.top + node.bottom) / 2f)
                    } else {
                        params.getDouble("x").toFloat() to params.getDouble("y").toFloat()
                    }
                    if (ShizukuExecutor.isAvailable()) {
                        val cmd = buildList {
                            add("input")
                            if (displayId != null) {
                                add("-d")
                                add(displayId.toString())
                            }
                            add("tap")
                            add(coords.first.toInt().toString())
                            add(coords.second.toInt().toString())
                        }
                        ShizukuExecutor.exec(*cmd.toTypedArray())
                    } else {
                        AgentAccessibilityService.instance?.tapCoordinates(coords.first, coords.second)
                            ?: throw IllegalStateException("Enable Accessibility Service or Shizuku")
                    }
                    JSONObject().put("tapped", true)
                }

                "input.swipe" -> {
                    val sx = params.getDouble("startX").toFloat()
                    val sy = params.getDouble("startY").toFloat()
                    val ex = params.getDouble("endX").toFloat()
                    val ey = params.getDouble("endY").toFloat()
                    val dur = params.optLong("durationMs", 300L)
                    if (ShizukuExecutor.isAvailable()) {
                        ShizukuExecutor.exec(
                            "input", "swipe",
                            sx.toInt().toString(), sy.toInt().toString(),
                            ex.toInt().toString(), ey.toInt().toString(),
                            dur.toString()
                        )
                    } else {
                        AgentAccessibilityService.instance?.swipeCoordinates(sx, sy, ex, ey, dur)
                            ?: throw IllegalStateException("Enable Accessibility Service or Shizuku")
                    }
                    JSONObject().put("swiped", true)
                }

                "input.typeText" -> {
                    val text = params.getString("text")
                    val ok = AgentAccessibilityService.instance?.typeIntoFocused(text) ?: false
                    if (!ok && ShizukuExecutor.isAvailable()) {
                        ShizukuExecutor.exec("input", "text", text.replace(" ", "%s"))
                    }
                    JSONObject().put("typed", true)
                }

                "input.keyEvent" -> {
                    val keycode = params.getString("keycode")
                    if (ShizukuExecutor.isAvailable()) {
                        ShizukuExecutor.exec("input", "keyevent", keycode)
                    } else {
                        AgentAccessibilityService.instance?.sendGlobalKey(keycode)
                    }
                    JSONObject().put("keycode", keycode)
                }

                "ghost.create" -> {
                    val handle = ghostDisplays.create(
                        name = params.optString("name", "keystone-ghost"),
                        width = params.optInt("width", 1080),
                        height = params.optInt("height", 2400),
                        dpi = params.optInt("dpi", 420)
                    )
                    JSONObject()
                        .put("displayId", handle.displayId)
                        .put("name", handle.name)
                        .put("width", handle.width)
                        .put("height", handle.height)
                        .put("dpi", handle.dpi)
                }

                "ghost.destroy" -> {
                    val destroyed = ghostDisplays.destroy(params.getInt("displayId"))
                    JSONObject().put("destroyed", destroyed)
                }

                "notifications.list" -> {
                    val items = AgentNotificationListener.instance?.listActive().orEmpty()
                    JSONArray().apply {
                        items.forEach { n ->
                            put(
                                JSONObject()
                                    .put("id", n.id)
                                    .put("packageName", n.packageName)
                                    .put("title", n.title)
                                    .put("text", n.text)
                                    .put("timestamp", n.timestamp)
                                    .put("replyable", n.replyable)
                            )
                        }
                    }
                }

                "notifications.reply" -> {
                    val ok = AgentNotificationListener.instance?.reply(
                        params.getString("id"),
                        params.getString("text")
                    ) ?: false
                    JSONObject().put("replied", ok)
                }

                "clipboard.get" -> {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    text
                }

                "clipboard.set" -> {
                    val text = params.getString("text")
                    mainHandler.post {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("KeystoneOS", text))
                    }
                    JSONObject().put("updated", true)
                }

                "skills.recordStart" -> {
                    AgentAccessibilityService.instance?.startRecording()
                    JSONObject().put("recordingId", "rec-${System.currentTimeMillis()}")
                }

                "skills.recordStop" -> {
                    val steps = AgentAccessibilityService.instance?.stopRecording().orEmpty()
                    val arr = JSONArray().apply {
                        steps.forEach { s ->
                            put(
                                JSONObject()
                                    .put("index", s.index)
                                    .put("action", s.action)
                                    .put("packageName", s.packageName)
                                    .put(
                                        "selector",
                                        JSONObject()
                                            .put("text", s.text)
                                            .put("contentDesc", s.contentDesc)
                                            .put("resourceId", s.resourceId)
                                    )
                            )
                        }
                    }
                    JSONObject()
                        .put("id", "skill-${System.currentTimeMillis()}")
                        .put("name", params.optString("name", "recorded-skill"))
                        .put("steps", arr)
                }

                else -> throw IllegalArgumentException("Unsupported RPC method: $method")
            }

            DaemonState.addReceipt(method, "OK", true)
            JSONObject().put("id", id).put("result", result).toString()
        } catch (e: Exception) {
            val msg = e.message ?: "Unknown daemon error"
            DaemonState.addReceipt(method, msg, false)
            JSONObject()
                .put("id", id)
                .put("error", JSONObject().put("message", msg))
                .toString()
        }
    }
}
