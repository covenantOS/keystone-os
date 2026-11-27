package ai.keystoneos.daemon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON-RPC dispatcher for both local/Tailscale WebSocket clients and
 * outbound Keystone Reverse Tunnel sessions.
 */
class RpcBridge(
    private val context: Context,
    private val ghostDisplays: GhostDisplayManager
) {
    fun handleRequest(rawJson: String): String {
        val req = JSONObject(rawJson)
        val id = req.optString("id", "")
        val method = req.optString("method", "")
        val params = req.optJSONObject("params") ?: JSONObject()

        return try {
            val result: Any = when (method) {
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

            JSONObject().put("id", id).put("result", result).toString()
        } catch (e: Exception) {
            JSONObject()
                .put("id", id)
                .put("error", JSONObject().put("message", e.message ?: "Unknown daemon error"))
                .toString()
        }
    }
}
