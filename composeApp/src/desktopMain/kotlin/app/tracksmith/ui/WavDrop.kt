@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package app.tracksmith.ui

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import java.io.File
import java.net.URI

actual fun Modifier.wavDrop(onWav: (name: String, bytes: ByteArray) -> Unit): Modifier =
    dragAndDropTarget(
        shouldStartDragAndDrop = { event -> event.dragData() is DragData.FilesList },
        target = object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                val token = files.firstOrNull { it.lowercase().endsWith(".wav") } ?: return false
                val file = wavFile(token) ?: return false
                if (!file.isFile) return false
                onWav(file.name, file.readBytes())
                return true
            }
        },
    )

private fun wavFile(token: String): File? = try {
    if (token.startsWith("file:")) File(URI(token)) else File(token)
} catch (_: Exception) {
    null
}
