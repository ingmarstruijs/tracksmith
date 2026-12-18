package app.tracksmith.handoff

interface ProjectHandoff {
    fun carry(fileName: String, bytes: ByteArray): String
}

expect fun projectHandoff(): ProjectHandoff
