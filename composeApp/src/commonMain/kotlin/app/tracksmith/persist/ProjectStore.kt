package app.tracksmith.persist

import app.tracksmith.domain.Project

interface ProjectStore {
    fun save(project: Project): String?
    fun open(): Project?
}
