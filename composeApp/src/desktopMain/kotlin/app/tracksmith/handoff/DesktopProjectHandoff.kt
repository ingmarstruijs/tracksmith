package app.tracksmith.handoff

import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

actual fun projectHandoff(): ProjectHandoff = DesktopProjectHandoff

private object DesktopProjectHandoff : ProjectHandoff {
    override fun carry(fileName: String, bytes: ByteArray): String {
        val chooser = JFileChooser().apply {
            dialogTitle = "Carry TRACKSMITH project"
            fileFilter = FileNameExtensionFilter("TRACKSMITH project (*.tsm)", "tsm")
            selectedFile = File(fileName)
        }
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return "Carry cancelled"
        var file = chooser.selectedFile ?: return "Carry cancelled"
        if (!file.name.endsWith(".tsm", ignoreCase = true)) {
            val parent = file.parentFile
            file = if (parent != null) File(parent, "${file.name}.tsm") else File("${file.name}.tsm")
        }
        file.writeBytes(bytes)
        return "File ${file.absolutePath}. Move that file yourself. TRACKSMITH uploads nothing."
    }
}
