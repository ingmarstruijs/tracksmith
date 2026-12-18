package app.tracksmith.ui

import app.tracksmith.coproducer.CoproducerDrafts
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Track
import app.tracksmith.sequencer.Workstation

sealed interface AcceleratorCommand {
    data object Play : AcceleratorCommand
    data object Stop : AcceleratorCommand
    data object Record : AcceleratorCommand
    data class Bpm(val value: Int) : AcceleratorCommand
    data class Length(val rows: Int) : AcceleratorCommand
    data class Pattern(val index: Int) : AcceleratorCommand
    data class Mode(val mode: PadMode) : AcceleratorCommand
    data class HitPad(val index: Int) : AcceleratorCommand
    data class Octave(val value: Int) : AcceleratorCommand
    data class NudgeOctave(val delta: Int) : AcceleratorCommand
    data class Channel(val index: Int) : AcceleratorCommand
    data class Row(val index: Int) : AcceleratorCommand
    data class Learn(val target: String) : AcceleratorCommand
    data object Midi : AcceleratorCommand
    data object Sync : AcceleratorCommand
    data class Cutoff(val value: Int) : AcceleratorCommand
    data object Save : AcceleratorCommand
    data object Open : AcceleratorCommand
    data object Carry : AcceleratorCommand
    data object Catch : AcceleratorCommand
    data object Wav : AcceleratorCommand
    data class Theme(val look: ChassisLook) : AcceleratorCommand
    data class Touch(val enabled: Boolean) : AcceleratorCommand
    data class Page(val page: PhonePage) : AcceleratorCommand
    data class Rename(val name: String) : AcceleratorCommand
    data object Vocal : AcceleratorCommand
    data object Undo : AcceleratorCommand
    data object Humanize : AcceleratorCommand
    data object Extend : AcceleratorCommand
    data class Lyric(val text: String) : AcceleratorCommand
    data object Help : AcceleratorCommand
    data object NewSong : AcceleratorCommand
    data object Rhythm : AcceleratorCommand
    data object ClearRow : AcceleratorCommand
    data object ClearColumn : AcceleratorCommand
    data object Copy : AcceleratorCommand
    data object Paste : AcceleratorCommand
    data object Duplicate : AcceleratorCommand
}

class AcceleratorEffects(
    val setLook: (ChassisLook) -> Unit,
    val setTouch: (Boolean) -> Unit,
    val setPage: (PhonePage) -> Unit,
    val save: () -> Unit,
    val open: () -> Unit,
    val newSong: () -> Unit = {},
    val carry: () -> Unit,
    val catch: () -> Unit,
    val wav: () -> Unit,
)

object Accelerator {
    val examples = listOf(
        "play",
        "stop",
        "rec",
        "bpm 120",
        "len 32",
        "ptn 2",
        "mode drum",
        "pad 1",
        "humanize",
        "vocal",
        "undo",
        "extend",
        "lyric walk the line",
        "carry",
        "catch",
        "save",
        "open",
        "theme signal",
        "touch on",
        "page pads",
        "page grid",
        "page song",
        "learn cutoff",
        "midi",
        "sync",
        "wav",
        "cut 80",
        "oct 5",
        "name night bus",
        "new",
        "rhythm",
        "clear row",
        "clear column",
        "copy",
        "paste",
        "duplicate",
    )

    fun hints(query: String): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return examples.take(8)
        return examples.filter { q in it }.take(8)
    }
}

fun parseAccelerator(raw: String): AcceleratorCommand? {
    val line = raw.trim()
    if (line.isEmpty()) return null
    val head = line.substringBefore(' ').lowercase()
    val rest = line.substringAfter(' ', "").trim()
    return when (head) {
        "play" -> AcceleratorCommand.Play
        "stop" -> AcceleratorCommand.Stop
        "rec", "record" -> AcceleratorCommand.Record
        "bpm" -> rest.toIntOrNull()?.let { AcceleratorCommand.Bpm(it) }
        "len", "length" -> rest.toIntOrNull()?.let { AcceleratorCommand.Length(it) }
        "ptn", "pattern" -> rest.toIntOrNull()?.let { number ->
            if (number in 1..Track.PATTERNS) AcceleratorCommand.Pattern(number - 1) else null
        }
        "mode" -> modeOf(rest)?.let { AcceleratorCommand.Mode(it) }
        "pad" -> rest.toIntOrNull()?.let { number ->
            if (number in 1..Track.PADS) AcceleratorCommand.HitPad(number - 1) else null
        }
        "oct", "octave" -> octaveOf(rest)
        "ch", "channel" -> rest.toIntOrNull()?.let { number ->
            if (number in 1..Track.CHANNELS) AcceleratorCommand.Channel(number - 1) else null
        }
        "row" -> rest.toIntOrNull()?.let { AcceleratorCommand.Row(it) }
        "learn" -> learnOf(rest)
        "midi" -> AcceleratorCommand.Midi
        "sync" -> AcceleratorCommand.Sync
        "cut", "cutoff" -> rest.toIntOrNull()?.let { AcceleratorCommand.Cutoff(it) }
        "save" -> AcceleratorCommand.Save
        "open" -> AcceleratorCommand.Open
        "carry" -> AcceleratorCommand.Carry
        "catch" -> AcceleratorCommand.Catch
        "wav" -> AcceleratorCommand.Wav
        "theme" -> lookOf(rest)?.let { AcceleratorCommand.Theme(it) }
        "touch" -> touchOf(rest)?.let { AcceleratorCommand.Touch(it) }
        "page" -> pageOf(rest)?.let { AcceleratorCommand.Page(it) }
        "name" -> rest.takeIf { it.isNotBlank() }?.let { AcceleratorCommand.Rename(it) }
        "vocal" -> AcceleratorCommand.Vocal
        "undo" -> AcceleratorCommand.Undo
        "humanize", "groove" -> AcceleratorCommand.Humanize
        "extend" -> AcceleratorCommand.Extend
        "lyric" -> AcceleratorCommand.Lyric(rest)
        "help", "go", "?" -> AcceleratorCommand.Help
        "new" -> AcceleratorCommand.NewSong
        "rhythm" -> AcceleratorCommand.Rhythm
        "clear" -> when (rest.lowercase()) {
            "row" -> AcceleratorCommand.ClearRow
            "col", "column" -> AcceleratorCommand.ClearColumn
            else -> null
        }
        "copy" -> AcceleratorCommand.Copy
        "paste" -> AcceleratorCommand.Paste
        "duplicate", "dup" -> AcceleratorCommand.Duplicate
        else -> null
    }
}

fun applyAccelerator(
    line: String,
    workstation: Workstation,
    effects: AcceleratorEffects,
): Boolean {
    when (val command = parseAccelerator(line) ?: return false) {
        AcceleratorCommand.Play -> workstation.play()
        AcceleratorCommand.Stop -> workstation.stop()
        AcceleratorCommand.Record -> workstation.toggleRecord()
        is AcceleratorCommand.Bpm -> workstation.setBpm(command.value)
        is AcceleratorCommand.Length -> {
            if (command.rows !in Track.LENGTHS) {
                workstation.setStatus("Length is 16, 32, or 64")
            } else {
                workstation.setPatternLength(command.rows)
            }
        }
        is AcceleratorCommand.Pattern -> workstation.requestPattern(command.index)
        is AcceleratorCommand.Mode -> workstation.setPadMode(command.mode)
        is AcceleratorCommand.HitPad -> workstation.hitPad(command.index, Track.DEFAULT_VOLUME)
        is AcceleratorCommand.Octave -> workstation.setOctave(command.value)
        is AcceleratorCommand.NudgeOctave -> workstation.nudgeOctave(command.delta)
        is AcceleratorCommand.Channel -> {
            val row = workstation.state.value.cursorRow
            workstation.setCursor(command.index, row)
            workstation.setStatus("Channel ${command.index + 1}")
        }
        is AcceleratorCommand.Row -> workstation.jumpToRow(command.index)
        is AcceleratorCommand.Learn -> {
            if (command.target.startsWith("pad:")) {
                workstation.learnPad(command.target.removePrefix("pad:").toInt())
            } else {
                workstation.learn(command.target)
            }
        }
        AcceleratorCommand.Midi -> workstation.cycleMidi()
        AcceleratorCommand.Sync -> workstation.syncHardware()
        is AcceleratorCommand.Cutoff -> workstation.setCutoff(command.value)
        AcceleratorCommand.Save -> effects.save()
        AcceleratorCommand.Open -> effects.open()
        AcceleratorCommand.Carry -> effects.carry()
        AcceleratorCommand.Catch -> effects.catch()
        AcceleratorCommand.Wav -> effects.wav()
        is AcceleratorCommand.Theme -> {
            effects.setLook(command.look)
            workstation.setStatus("Theme ${command.look.name.lowercase()}")
        }
        is AcceleratorCommand.Touch -> {
            effects.setTouch(command.enabled)
            workstation.setStatus(if (command.enabled) "Touch targets" else "Pointer targets")
        }
        is AcceleratorCommand.Page -> {
            effects.setPage(command.page)
            workstation.setStatus(command.page.name)
        }
        is AcceleratorCommand.Rename -> {
            val named = workstation.state.value.project.copy(name = command.name).normalized()
            workstation.revise(named, "Name ${named.name}")
        }
        AcceleratorCommand.Vocal -> workstation.accompanyVocal()
        AcceleratorCommand.Undo -> workstation.undo()
        AcceleratorCommand.Humanize -> reviseDraft(workstation, CoproducerDrafts.humanize(workstation.state.value.project))
        AcceleratorCommand.Extend -> reviseDraft(workstation, CoproducerDrafts.extend(workstation.state.value.project))
        is AcceleratorCommand.Lyric -> {
            val state = workstation.state.value
            val draft = CoproducerDrafts.lyric(state.project, state.cursorChannel, state.cursorRow, command.text)
            reviseDraft(workstation, draft)
        }
        AcceleratorCommand.Help -> workstation.setStatus("play, slot, vocal, rhythm, new, clear row, duplicate")
        AcceleratorCommand.NewSong -> effects.newSong()
        AcceleratorCommand.Rhythm -> workstation.pullRhythm()
        AcceleratorCommand.ClearRow -> workstation.clearRow()
        AcceleratorCommand.ClearColumn -> workstation.clearColumn()
        AcceleratorCommand.Copy -> workstation.copySelection()
        AcceleratorCommand.Paste -> workstation.pasteSelection()
        AcceleratorCommand.Duplicate -> workstation.duplicateSelection()
    }
    return true
}

private fun reviseDraft(workstation: Workstation, draft: app.tracksmith.coproducer.Draft) {
    val status = "${draft.detail} ${CoproducerDrafts.MODEL_MISSING}"
    if (draft.changed) workstation.revise(draft.project, status) else workstation.setStatus(status)
}

private fun modeOf(token: String): PadMode? = when (token.lowercase()) {
    "drum", "kit" -> PadMode.DRUM_KIT
    "levels", "16" -> PadMode.SIXTEEN_LEVELS
    "trig", "pattern" -> PadMode.PATTERN_TRIG
    "mic" -> PadMode.MIC_SAMPLE
    else -> null
}

private fun octaveOf(token: String): AcceleratorCommand? {
    if (token.startsWith("+") || token.startsWith("-")) {
        return token.toIntOrNull()?.let { AcceleratorCommand.NudgeOctave(it) }
    }
    return token.toIntOrNull()?.let { AcceleratorCommand.Octave(it) }
}

private fun learnOf(token: String): AcceleratorCommand? {
    val parts = token.lowercase().split(' ').filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> AcceleratorCommand.Learn("cutoff")
        parts[0] == "cutoff" -> AcceleratorCommand.Learn("cutoff")
        parts[0] == "pad" -> parts.getOrNull(1)?.toIntOrNull()?.let { number ->
            if (number in 1..Track.PADS) AcceleratorCommand.Learn("pad:${number - 1}") else null
        }
        else -> null
    }
}

private fun lookOf(token: String): ChassisLook? = when (token.lowercase()) {
    "amber" -> ChassisLook.Amber
    "signal" -> ChassisLook.Signal
    else -> null
}

private fun touchOf(token: String): Boolean? = when (token.lowercase()) {
    "on", "1" -> true
    "off", "0" -> false
    else -> null
}

private fun pageOf(token: String): PhonePage? = when (token.lowercase()) {
    "pads", "pad" -> PhonePage.Pads
    "grid", "track" -> PhonePage.Grid
    "song" -> PhonePage.Song
    else -> null
}
