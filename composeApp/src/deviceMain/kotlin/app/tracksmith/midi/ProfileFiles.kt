package app.tracksmith.midi

import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal class FileProfileStore(private val file: File) : ProfileStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    override fun load(): HardwareProfile? = try {
        if (!file.isFile) null else json.decodeFromString(HardwareProfile.serializer(), file.readText())
    } catch (_: Exception) {
        null
    }

    override fun save(profile: HardwareProfile) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(profile))
        } catch (_: Exception) {
        }
    }
}
