package app.tracksmith.persist

import app.tracksmith.domain.Project

interface ProjectStore {
    fun save(project: Project): String?
    fun open(): Project?

    /** Write the on-device bench file without a dialog. Desktop keeps the project in memory. */
    fun writeLocal(project: Project): String? = null
}
