package app.tracksmith.midi

class UniversalMidiManager(
    private val port: MidiPort,
    private val store: ProfileStore,
    private val onPad: (Int, Int) -> Unit,
    private val onNote: (Int, Int) -> Unit,
    private val onTransport: (String) -> Unit,
    private val onCutoff: (Int) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onLearned: (String) -> Unit,
    private val onDevice: (String) -> Unit = {},
    private val onPattern: (Int) -> Unit = {},
    private val onControl: (String, Int) -> Unit = { _, _ -> },
) {
    var profile: HardwareProfile = store.load() ?: HardwareProfile()
        private set

    private var learnTarget: String? = null
    private var inputIndex = -1
    private var ramProgram: ByteArray? = null
    private var pendingSync = false
    private var wantedBpm = 120
    private var wantedOctave = 4
    private val transportArmed = mutableMapOf<String, Boolean>()

    fun start() {
        port.setListener(::handle)
        val inputs = port.inputs()
        if (inputs.isEmpty()) {
            report("No MIDI input")
            return
        }
        openIndex(preferredInput(inputs, profile.device))
    }

    fun cycleInput() {
        val inputs = port.inputs()
        if (inputs.isEmpty()) {
            report("No MIDI input")
            return
        }
        openIndex((inputIndex + 1) % inputs.size)
    }

    fun learn(target: String) {
        learnTarget = target
    }

    fun syncHardware() {
        if (!AkaiMpkMiniDriver.matches(currentDevice())) {
            onStatus("Sync wants an MPK Mini")
            return
        }
        val base = ramProgram
        if (base == null) {
            pendingSync = true
            port.send(sysex(AkaiMpkMiniDriver.queryRam()))
            onStatus("Reading MPK")
            return
        }
        writeRam(base, announce = true)
    }

    fun follow(bpm: Int, octave: Int) {
        wantedBpm = bpm
        wantedOctave = octave
        val base = ramProgram ?: return
        if (!AkaiMpkMiniDriver.isMk3(currentDevice())) return
        if (AkaiMpkMiniDriver.hardwareMatches(base, bpm, octave, controlNumbers())) return
        writeRam(base, announce = false)
    }

    fun close() {
        port.close()
    }

    private fun openIndex(index: Int) {
        val inputs = port.inputs()
        if (index !in inputs.indices) return
        inputIndex = index
        val name = inputs[index]
        val output = port.outputs().firstOrNull { it == name } ?: port.outputs().firstOrNull()
        port.open(name, output)
        val mpk = AkaiMpkMiniDriver.matches(name)
        if (mpk) {
            var next = profile
            if (next.bindings.isEmpty() || !AkaiMpkMiniDriver.matches(next.device)) {
                next = AkaiMpkMiniDriver.factoryProfile(name)
            } else if (next.device != name) {
                next = next.copy(device = name)
            }
            next = AkaiMpkMiniDriver.withFactoryKnobs(next)
            if (next != profile) {
                profile = next
                store.save(profile)
            }
        } else if (profile.device != name) {
            profile = profile.copy(device = name)
            store.save(profile)
        }
        if (mpk && AkaiMpkMiniDriver.isMk3(name) && port.isOpen()) {
            ramProgram = null
            port.send(sysex(AkaiMpkMiniDriver.queryRam()))
        }
        report(port.connectionLabel())
    }

    private fun report(label: String) {
        onDevice(label)
        onStatus(label)
    }

    private fun handle(message: MidiMessage) {
        if (message.kind == MidiKind.SYSEX) {
            val data = message.sysex ?: return
            if (AkaiMpkMiniDriver.isProgramDump(data)) {
                ramProgram = data
                val announce = pendingSync
                val push = pendingSync || (
                    AkaiMpkMiniDriver.isMk3(currentDevice()) &&
                        !AkaiMpkMiniDriver.hardwareMatches(data, wantedBpm, wantedOctave, controlNumbers())
                    )
                pendingSync = false
                if (push) writeRam(data, announce)
            }
            return
        }
        val learning = learnTarget
        if (learning != null && message.kind == MidiKind.NOTE_ON && message.data2 > 0) {
            bind(learning, "note", message.channel, message.data1)
            return
        }
        if (learning != null && message.kind == MidiKind.CC) {
            bind(learning, "cc", message.channel, message.data1)
            return
        }
        if (message.kind == MidiKind.NOTE_ON && message.data2 > 0) {
            val slot = AkaiMpkMiniDriver.slotFor(message.channel, message.data1)
            if (slot != null) {
                onPattern(slot)
                return
            }
        }
        val binding = profile.bindings.find { it.matches(message) }
        if (binding == null) {
            if (message.kind == MidiKind.CC && AkaiMpkMiniDriver.matches(currentDevice())) {
                val target = profile.bindings.find { it.kind == "cc" && it.number == message.data1 }?.target
                    ?: AkaiMpkMiniDriver.KNOBS.find { it.cc == message.data1 }?.target
                if (target == "cutoff") {
                    onCutoff(message.data2)
                    return
                }
                if (target != null) {
                    onControl(target, message.data2)
                    return
                }
            }
            if (message.kind == MidiKind.NOTE_ON && message.data2 > 0) {
                val pad = AkaiMpkMiniDriver.padFor(message.channel, message.data1)
                if (pad != null) onPad(pad, message.data2) else onNote(message.data1, message.data2)
            }
            return
        }
        when {
            binding.target.startsWith("pad:") && message.data2 > 0 &&
                (message.kind == MidiKind.NOTE_ON || message.kind == MidiKind.CC) -> {
                val pad = binding.target.substringAfter(":").toIntOrNull() ?: return
                onPad(pad, message.data2)
            }
            binding.target == "cutoff" && message.kind == MidiKind.CC -> onCutoff(message.data2)
            binding.kind == "cc" && message.kind == MidiKind.CC -> onControl(binding.target, message.data2)
            binding.target in TRANSPORT && rising(binding.target, message) -> onTransport(binding.target)
        }
    }

    private fun bind(target: String, kind: String, channel: Int, number: Int) {
        learnTarget = null
        profile = profile.withBinding(target, kind, channel, number)
        store.save(profile)
        onLearned(target)
    }

    private fun rising(target: String, message: MidiMessage): Boolean {
        val high = message.data2 > 0 && (message.kind == MidiKind.NOTE_ON || message.kind == MidiKind.CC)
        val was = transportArmed[target] == true
        transportArmed[target] = high
        return high && !was
    }

    private fun writeRam(base: ByteArray, announce: Boolean) {
        val notes = IntArray(8) { pad ->
            profile.bindings.find { it.target == "pad:$pad" && it.kind == "note" }?.number ?: (36 + pad)
        }
        val controls = controlNumbers()
        val program = AkaiMpkMiniDriver.ramProgram(
            base,
            notes,
            controls[0],
            wantedBpm,
            wantedOctave,
            controls,
        ) ?: return
        port.send(sysex(program))
        ramProgram = program
        if (announce) onStatus("Synced MPK RAM")
    }

    private fun controlNumbers(): IntArray = IntArray(AkaiMpkMiniDriver.KNOBS.size) { index ->
        val knob = AkaiMpkMiniDriver.KNOBS[index]
        profile.bindings.find { it.target == knob.target && it.kind == "cc" }?.number ?: knob.cc
    }

    private fun currentDevice(): String = port.inputs().getOrNull(inputIndex) ?: profile.device

    private fun sysex(data: ByteArray) = MidiMessage(MidiKind.SYSEX, sysex = data)

    private companion object {
        val TRANSPORT = setOf("play", "stop", "rec")
    }
}
