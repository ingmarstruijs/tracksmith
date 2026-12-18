package app.tracksmith

import app.tracksmith.domain.Project
import app.tracksmith.persist.ProjectCodec
import app.tracksmith.persist.ProjectStore
import java.io.File

class AndroidProjectStore(directory: File) : ProjectStore {
    private val file = File(directory, "project.tsm")

    override fun save(project: Project): String {
        file.parentFile?.mkdirs()
        file.writeText(ProjectCodec.encode(project))
        return file.absolutePath
    }

    override fun open(): Project? {
        if (!file.exists()) return null
        return ProjectCodec.decode(file.readText())
    }

    override fun writeLocal(project: Project): String = save(project)
}
