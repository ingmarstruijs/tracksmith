package app.tracksmith.audio

internal expect fun persistSample(slot: Int, wav: ByteArray): String?

internal expect fun readPersistedSample(path: String): ByteArray?
