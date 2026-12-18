package app.tracksmith.persist

import app.tracksmith.domain.Project

interface ProjectStore {
    /** Writes the current file. Asks for a place when the song has none yet. */
    fun save(project: Project): String?

    /** Always asks for a place, then that place becomes the current file. */
    fun saveAs(project: Project): String? = save(project)

    fun open(): Project?

    /** The next Save asks for a place again. */
    fun detach() {}

    /** Write the on-device bench file without a dialog. Desktop keeps the project in memory. */
    fun writeLocal(project: Project): String? = null
}
