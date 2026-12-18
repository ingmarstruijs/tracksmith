package app.tracksmith.ui

import androidx.compose.ui.Modifier

actual fun Modifier.wavDrop(onWav: (name: String, bytes: ByteArray) -> Unit): Modifier = this
