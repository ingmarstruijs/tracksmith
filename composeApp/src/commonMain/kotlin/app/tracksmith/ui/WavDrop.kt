package app.tracksmith.ui

import androidx.compose.ui.Modifier

expect fun Modifier.wavDrop(onWav: (name: String, bytes: ByteArray) -> Unit): Modifier
