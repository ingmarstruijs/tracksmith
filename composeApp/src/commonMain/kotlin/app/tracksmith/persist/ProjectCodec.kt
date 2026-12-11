package app.tracksmith.persist

import app.tracksmith.domain.Project
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ProjectCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(project: Project): String = json.encodeToString(project.normalized())

    fun decode(text: String): Project = json.decodeFromString<Project>(text).normalized()
}
