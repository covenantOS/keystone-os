package ai.keystoneos.daemon

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import java.util.concurrent.ConcurrentHashMap

data class GhostDisplayHandle(
    val displayId: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
    val virtualDisplay: VirtualDisplay,
    val imageReader: ImageReader
)

/**
 * Ghost Display: creates off-screen VirtualDisplays so AI agents can launch
 * and drive Android apps in the background without hijacking the user's screen.
 */
class GhostDisplayManager(context: Context) {

    private val displayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val displays = ConcurrentHashMap<Int, GhostDisplayHandle>()

    fun create(
        name: String = "agent-ghost",
        width: Int = 1080,
        height: Int = 2400,
        dpi: Int = 420
    ): GhostDisplayHandle {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        val vd = displayManager.createVirtualDisplay(
            name,
            width,
            height,
            dpi,
            reader.surface,
            flags
        )
        val displayId = vd.display.displayId
        val handle = GhostDisplayHandle(
            displayId = displayId,
            name = name,
            width = width,
            height = height,
            dpi = dpi,
            virtualDisplay = vd,
            imageReader = reader
        )
        displays[displayId] = handle
        return handle
    }

    fun destroy(displayId: Int): Boolean {
        val handle = displays.remove(displayId) ?: return false
        handle.virtualDisplay.release()
        handle.imageReader.close()
        return true
    }

    fun listActive(): List<GhostDisplayHandle> = displays.values.toList()
}
