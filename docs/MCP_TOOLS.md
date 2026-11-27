# `phone.*` MCP Tool Specification

All tools are exposed by `packages/phone-mcp` and enforced by the Policy Firewall + Receipt Logger.

## Perception & State
| Tool | Description | Default Policy |
| :--- | :--- | :--- |
| `phone_device_state` | Battery, charging, network, screen on/off, foreground app package & activity | `allow` |
| `phone_ui_tree` | Returns semantic Accessibility node tree (element `ref`, text, contentDesc, className, bounds, clickable/editable flags) | `allow` (blocked on `deny` packages) |
| `phone_screenshot` | Captures current display (or Ghost Display) as base64 PNG | `allow` (blocked on `deny` packages) |
| `phone_list_apps` | Lists installed user/system apps with package names and labels | `allow` |

## Interaction & Navigation
| Tool | Description | Default Policy |
| :--- | :--- | :--- |
| `phone_launch_app` | Launches an app by package name (optionally on a Ghost Display) | `allow` (blocked on `deny` packages) |
| `phone_tap` | Taps an element by semantic `ref` (preferred) or `(x, y)` coordinates | `allow` / `approve` on sensitive labels |
| `phone_swipe` | Performs a directional or coordinate swipe gesture | `allow` |
| `phone_type_text` | Inputs text into the focused field or a specific `ref` | `allow` |
| `phone_key_event` | Sends Android keycode (`HOME`, `BACK`, `ENTER`, `RECENTS`, etc.) | `allow` |

## Ghost Display (Off-Screen Execution)
| Tool | Description | Default Policy |
| :--- | :--- | :--- |
| `phone_ghost_create` | Creates an invisible Android `VirtualDisplay` (returns `displayId`) | `allow` |
| `phone_ghost_destroy` | Tears down a `VirtualDisplay` and cleans up its tasks | `allow` |

## Notifications & Clipboard
| Tool | Description | Default Policy |
| :--- | :--- | :--- |
| `phone_notifications_list` | Lists active status-bar notifications (title, text, package, replyable) | `allow` (filters `deny` packages) |
| `phone_notifications_reply` | Sends a `RemoteInput` inline reply to a notification | `approve` |
| `phone_clipboard_get` | Reads current clipboard text | `approve` |
| `phone_clipboard_set` | Writes text to clipboard | `allow` |

## Skills ("Show It Once") & Receipts
| Tool | Description | Default Policy |
| :--- | :--- | :--- |
| `phone_skill_record_start` | Starts recording user UI interactions into a semantic Skill | `allow` |
| `phone_skill_record_stop` | Stops recording and returns the compiled portable Skill JSON | `allow` |
| `phone_receipts_list` | Returns recent immutable action receipts for audit/undo | `allow` |
