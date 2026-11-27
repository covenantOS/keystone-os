package ai.keystoneos.daemon

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class ActiveNotification(
    val id: String,
    val packageName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val replyable: Boolean
)

/**
 * Exposes structured status-bar notifications and inline RemoteInput replies
 * (gated by the KeystoneOS approval firewall).
 */
class AgentNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    fun listActive(): List<ActiveNotification> {
        return activeNotifications.orEmpty().map { sbn ->
            val extras = sbn.notification.extras
            ActiveNotification(
                id = sbn.key,
                packageName = sbn.packageName,
                title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                timestamp = sbn.postTime,
                replyable = findReplyAction(sbn) != null
            )
        }
    }

    fun reply(notificationKey: String, message: String): Boolean {
        val sbn = activeNotifications?.firstOrNull { it.key == notificationKey } ?: return false
        val action = findReplyAction(sbn) ?: return false
        val remoteInput = action.remoteInputs?.firstOrNull() ?: return false

        val intent = Intent()
        val bundle = Bundle().apply {
            putCharSequence(remoteInput.resultKey, message)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
        action.actionIntent.send(this, 0, intent)
        return true
    }

    private fun findReplyAction(sbn: StatusBarNotification): Notification.Action? {
        return sbn.notification.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true
        }
    }

    companion object {
        @Volatile
        var instance: AgentNotificationListener? = null
            private set
    }
}
