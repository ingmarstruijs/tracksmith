package app.tracksmith.handoff

import android.content.Intent
import androidx.core.content.FileProvider
import app.tracksmith.AndroidContext
import java.io.File

actual fun projectHandoff(): ProjectHandoff = AndroidProjectHandoff

private object AndroidProjectHandoff : ProjectHandoff {
    override fun carry(fileName: String, bytes: ByteArray): String {
        val context = AndroidContext.context
        val dir = File(context.cacheDir, "carry").apply { mkdirs() }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "project.tsm" }
        val file = File(dir, safeName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, safeName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Carry project").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(chooser)
            "Share sheet open. TRACKSMITH uploads nothing."
        } catch (error: Exception) {
            error.message ?: "Carry failed"
        }
    }
}
