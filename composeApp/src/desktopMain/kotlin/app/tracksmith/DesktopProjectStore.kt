package app.tracksmith

import app.tracksmith.domain.Project
import app.tracksmith.persist.ProjectCodec
import app.tracksmith.persist.ProjectStore
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class DesktopProjectStore : ProjectStore {
    override fun save(project: Project): String? {
        val chooser = JFileChooser().apply {
            dialogTitle = "Save TRACKSMITH project"
            fileFilter = FileNameExtensionFilter("TRACKSMITH project (*.tsm)", "tsm")
            selectedFile = File("untitled.tsm")
        }
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return null
        var file = chooser.selectedFile ?: return null
        if (!file.name.endsWith(".tsm", ignoreCase = true)) {
            val parent = file.parentFile
            file = if (parent != null) File(parent, "${file.name}.tsm") else File("${file.name}.tsm")
        }
        file.writeText(ProjectCodec.encode(project))
        return file.absolutePath
    }

    override fun open(): Project? {
        val chooser = JFileChooser().apply {
            dialogTitle = "Open TRACKSMITH project"
            fileFilter = FileNameExtensionFilter("TRACKSMITH project (*.tsm)", "tsm")
        }
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return null
        val file = chooser.selectedFile ?: return null
        return ProjectCodec.decode(file.readText())
    }
}
