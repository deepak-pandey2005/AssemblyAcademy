package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.database.AppDatabase
import com.example.database.CompletedLesson
import com.example.database.UserProgram
import com.example.database.UserProgressRepository
import com.example.database.UserStats
import com.example.model.Architecture
import com.example.model.Syllabus
import com.example.model.Topic
import com.example.network.GeminiService
import com.example.simulator.AssemblySimulator
import com.example.simulator.CpuState
import com.example.simulator.DebugSnapshot
import com.example.simulator.NativeX86Bridge
import com.example.simulator.RegisterDelta
import com.example.simulator.TimeTravelDebugger
import com.example.simulator.WatchCondition
import com.example.simulator.Watchpoint
import com.example.simulator.X86RegisterStateManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AssemblyViewModel(application: Application) : AndroidViewModel(application) {

    val x86StateManager = X86RegisterStateManager()

    private val repository: UserProgressRepository

    init {
        val database = AppDatabase.getDatabase(application)
        repository = UserProgressRepository(database.userProgressDao())
        
        // Initialize UserStats if empty in database
        viewModelScope.launch {
            val stats = repository.userStats.firstOrNull()
            if (stats == null) {
                repository.updateStats(UserStats())
            }
        }
    }

    // --- database flows ---
    val completedLessons: StateFlow<List<CompletedLesson>> = repository.completedLessons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPrograms: StateFlow<List<UserProgram>> = repository.userPrograms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userStats: StateFlow<UserStats?> = repository.userStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // --- UI State managers ---
    private val _selectedArchitecture = MutableStateFlow(Architecture.X86)
    val selectedArchitecture: StateFlow<Architecture> = _selectedArchitecture.asStateFlow()

    private val _selectedTopic = MutableStateFlow<Topic?>(null)
    val selectedTopic: StateFlow<Topic?> = _selectedTopic.asStateFlow()

    // --- Study Screen States ---
    private val _selectedQuizOption = MutableStateFlow<Int?>(null)
    val selectedQuizOption: StateFlow<Int?> = _selectedQuizOption.asStateFlow()

    private val _quizSubmitted = MutableStateFlow(false)
    val quizSubmitted: StateFlow<Boolean> = _quizSubmitted.asStateFlow()

    private val _quizIsCorrect = MutableStateFlow(false)
    val quizIsCorrect: StateFlow<Boolean> = _quizIsCorrect.asStateFlow()

    // --- Playground & Debugger States ---
    private val _playgroundCode = MutableStateFlow("")
    val playgroundCode: StateFlow<String> = _playgroundCode.asStateFlow()

    private val debugger = TimeTravelDebugger(maxHistorySize = 100)

    private val _cpuState = MutableStateFlow(debugger.currentSnapshot.cpuState)
    val cpuState: StateFlow<CpuState> = _cpuState.asStateFlow()

    // Real-time register monitoring tracking
    data class RegisterChange(
        val regName: String,
        val oldValue: Int,
        val newValue: Int,
        val stepIndex: Int,
        val instruction: String = ""
    )

    private val _modifiedRegisters = MutableStateFlow<Set<String>>(emptySet())
    val modifiedRegisters: StateFlow<Set<String>> = _modifiedRegisters.asStateFlow()

    private val _previousRegisters = MutableStateFlow<Map<String, Int>>(emptyMap())
    val previousRegisters: StateFlow<Map<String, Int>> = _previousRegisters.asStateFlow()

    private val _modifiedMemoryAddresses = MutableStateFlow<Set<Int>>(emptySet())
    val modifiedMemoryAddresses: StateFlow<Set<Int>> = _modifiedMemoryAddresses.asStateFlow()

    private val _previousMemory = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val previousMemory: StateFlow<Map<Int, Int>> = _previousMemory.asStateFlow()

    private val _registerHistory = MutableStateFlow<List<RegisterChange>>(emptyList())
    val registerHistory: StateFlow<List<RegisterChange>> = _registerHistory.asStateFlow()

    private val _canStepBackward = MutableStateFlow(false)
    val canStepBackward: StateFlow<Boolean> = _canStepBackward.asStateFlow()

    private val _historyDepth = MutableStateFlow(0)
    val historyDepth: StateFlow<Int> = _historyDepth.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private var playJob: Job? = null

    private val _breakpoints = MutableStateFlow<Set<Int>>(emptySet())
    val breakpoints: StateFlow<Set<Int>> = _breakpoints.asStateFlow()

    private val _watchpoints = MutableStateFlow<List<Watchpoint>>(emptyList())
    val watchpoints: StateFlow<List<Watchpoint>> = _watchpoints.asStateFlow()

    private val _lastPauseReason = MutableStateFlow<String?>(null)
    val lastPauseReason: StateFlow<String?> = _lastPauseReason.asStateFlow()

    // --- AI Tutor States ---
    private val _aiTutorLoading = MutableStateFlow(false)
    val aiTutorLoading: StateFlow<Boolean> = _aiTutorLoading.asStateFlow()

    private val _aiTutorResponse = MutableStateFlow<String?>(null)
    val aiTutorResponse: StateFlow<String?> = _aiTutorResponse.asStateFlow()

    // --- Logic functions ---

    fun selectArchitecture(arch: Architecture) {
        _selectedArchitecture.value = arch
        _selectedTopic.value = null
        resetCpu(arch)
        
        // Load default architecture template
        val defaultTemplate = Syllabus.getChaptersFor(arch).firstOrNull()?.topics?.firstOrNull()?.codeTemplate ?: ""
        _playgroundCode.value = defaultTemplate
    }

    fun selectTopic(topic: Topic) {
        _selectedTopic.value = topic
        _selectedQuizOption.value = null
        _quizSubmitted.value = false
        _quizIsCorrect.value = false
        
        // If topic has code, pre-load it into sandbox
        if (topic.codeTemplate.isNotEmpty()) {
            _playgroundCode.value = topic.codeTemplate
            resetCpu(_selectedArchitecture.value)
        }
    }

    fun updatePlaygroundCode(newCode: String) {
        _playgroundCode.value = newCode
    }

    // --- SIMULATOR CONTROLS ---

    private fun syncFlowsFromDebugger() {
        val snap = debugger.currentSnapshot
        _previousRegisters.value = snap.previousRegisters
        _modifiedRegisters.value = snap.modifiedRegisters
        _previousMemory.value = snap.previousMemory
        _modifiedMemoryAddresses.value = snap.modifiedMemoryAddresses
        _registerHistory.value = debugger.registerHistory.map {
            RegisterChange(
                regName = it.regName,
                oldValue = it.oldValue,
                newValue = it.newValue,
                stepIndex = it.stepIndex,
                instruction = it.instruction
            )
        }
        _canStepBackward.value = debugger.canStepBackward
        _historyDepth.value = debugger.historyDepth
        _cpuState.value = snap.cpuState
        x86StateManager.syncFromMap(
            snap.cpuState.registers,
            snap.cpuState.flags,
            snap.cpuState.memory,
            snap.modifiedMemoryAddresses
        )
    }

    fun resetCpu(arch: Architecture = _selectedArchitecture.value) {
        stopPlayback()
        debugger.reset(arch)
        _lastPauseReason.value = null
        syncFlowsFromDebugger()
    }

    fun toggleBreakpoint(lineIndex: Int) {
        _breakpoints.value = debugger.toggleBreakpoint(lineIndex)
    }

    fun clearBreakpoints() {
        debugger.clearBreakpoints()
        _breakpoints.value = emptySet()
    }

    fun addWatchpoint(register: String, condition: WatchCondition, targetValue: Int? = null) {
        _watchpoints.value = debugger.addWatchpoint(Watchpoint(register, condition, targetValue))
    }

    fun removeWatchpoint(watchpoint: Watchpoint) {
        _watchpoints.value = debugger.removeWatchpoint(watchpoint)
    }

    fun clearWatchpoints() {
        debugger.clearWatchpoints()
        _watchpoints.value = emptyList()
    }

    fun clearRegisterHistory() {
        _registerHistory.value = emptyList()
    }

    fun clearModifiedMemory() {
        _modifiedMemoryAddresses.value = emptySet()
    }

    fun updateRegisterValue(regName: String, value: Int) {
        val currentSnap = debugger.currentSnapshot
        val currentRegs = currentSnap.cpuState.registers.toMutableMap()
        val normalized = regName.uppercase()
        val oldVal = currentRegs[normalized] ?: 0
        currentRegs[normalized] = value

        val updatedState = currentSnap.cpuState.copy(
            registers = currentRegs,
            explanation = "Manual Override: Register $regName updated to $value."
        )
        debugger.updateCurrentSnapshot(
            snapshot = currentSnap.copy(
                cpuState = updatedState,
                previousRegisters = currentSnap.cpuState.registers,
                modifiedRegisters = setOf(normalized)
            ),
            extraRegisterDelta = RegisterDelta(
                regName = normalized,
                oldValue = oldVal,
                newValue = value,
                stepIndex = currentSnap.cpuState.ip + 1,
                instruction = "Manual Edit: $regName = $value"
            )
        )
        syncFlowsFromDebugger()
    }

    private fun applyManualMemoryUpdate(
        updatedMemory: Map<Int, Int>,
        modifiedAddrs: Set<Int>,
        explanation: String
    ) {
        val currentSnap = debugger.currentSnapshot
        val updatedState = currentSnap.cpuState.copy(
            memory = updatedMemory,
            explanation = explanation
        )
        debugger.updateCurrentSnapshot(
            currentSnap.copy(
                cpuState = updatedState,
                previousMemory = currentSnap.cpuState.memory,
                modifiedMemoryAddresses = modifiedAddrs
            )
        )
        syncFlowsFromDebugger()
    }

    fun updateMemoryValue(address: Int, value: Int) {
        val currentMem = debugger.currentSnapshot.cpuState.memory.toMutableMap()
        currentMem[address] = value
        applyManualMemoryUpdate(
            updatedMemory = currentMem,
            modifiedAddrs = setOf(address, address + 1, address + 2, address + 3),
            explanation = "Manual Override: Memory address 0x${address.toString(16).uppercase()} updated to $value."
        )
    }

    fun updateMemoryByte(address: Int, byteVal: Int) {
        val currentMem = debugger.currentSnapshot.cpuState.memory.toMutableMap()
        val aligned = (address / 4) * 4
        val byteOffset = address - aligned
        val existingDword = currentMem[aligned] ?: 0
        val mask = (0xFF shl (byteOffset * 8)).inv()
        val newDword = (existingDword and mask) or ((byteVal and 0xFF) shl (byteOffset * 8))
        currentMem[aligned] = newDword
        applyManualMemoryUpdate(
            updatedMemory = currentMem,
            modifiedAddrs = setOf(address, aligned),
            explanation = "Manual Override: Byte at 0x${address.toString(16).uppercase()} set to 0x${(byteVal and 0xFF).toString(16).uppercase().padStart(2, '0')}."
        )
    }

    fun updateMemoryString(startAddress: Int, text: String) {
        val currentMem = debugger.currentSnapshot.cpuState.memory.toMutableMap()
        val modifiedAddrs = mutableSetOf<Int>()
        val bytes = text.toByteArray(Charsets.US_ASCII)
        for (i in bytes.indices) {
            val addr = startAddress + i
            val aligned = (addr / 4) * 4
            val byteOffset = addr - aligned
            val existingDword = currentMem[aligned] ?: 0
            val mask = (0xFF shl (byteOffset * 8)).inv()
            val newDword = (existingDword and mask) or ((bytes[i].toInt() and 0xFF) shl (byteOffset * 8))
            currentMem[aligned] = newDword
            modifiedAddrs.add(addr)
            modifiedAddrs.add(aligned)
        }
        applyManualMemoryUpdate(
            updatedMemory = currentMem,
            modifiedAddrs = modifiedAddrs,
            explanation = "Manual Override: Injected string \"$text\" at 0x${startAddress.toString(16).uppercase()}."
        )
    }

    fun clearMemory() {
        applyManualMemoryUpdate(
            updatedMemory = emptyMap(),
            modifiedAddrs = emptySet(),
            explanation = "RAM cleared: All memory addresses reset to 0x00."
        )
    }

    fun resetMemoryDefaults(arch: Architecture = _selectedArchitecture.value) {
        val defaultState = AssemblySimulator.createInitialState(arch)
        applyManualMemoryUpdate(
            updatedMemory = defaultState.memory,
            modifiedAddrs = defaultState.memory.keys,
            explanation = "RAM restored to architecture default template."
        )
    }

    fun stepForward() {
        val lines = _playgroundCode.value.lines()
        val outcome = debugger.stepForward(lines)
        _lastPauseReason.value = outcome.triggeredWatchpoint?.let {
            "Watchpoint triggered: ${it.label()}"
        }
        syncFlowsFromDebugger()

        // Record execution count in stats
        viewModelScope.launch {
            repository.recordExecution(1)
        }
    }

    fun syncFromX86StateManager() {
        val snapshot = x86StateManager.state.value
        val currentSnap = debugger.currentSnapshot
        val currentRegs = currentSnap.cpuState.registers.toMutableMap()
        currentRegs.putAll(snapshot.toSimulatorMap())
        val updatedState = currentSnap.cpuState.copy(
            registers = currentRegs,
            flags = snapshot.toFlagsMap(),
            memory = snapshot.memory
        )
        debugger.updateCurrentSnapshot(
            currentSnap.copy(
                cpuState = updatedState,
                modifiedMemoryAddresses = if (snapshot.modifiedMemoryAddresses.isNotEmpty()) {
                    snapshot.modifiedMemoryAddresses
                } else {
                    currentSnap.modifiedMemoryAddresses
                }
            )
        )
        syncFlowsFromDebugger()
    }

    fun stepBackward() {
        stopPlayback()
        if (debugger.stepBackward() != null) {
            _lastPauseReason.value = null
            syncFlowsFromDebugger()
        }
    }

    /**
     * Fast-forwards execution until a breakpoint, watchpoint, or program end is reached.
     */
    fun runToBreakpoint() {
        stopPlayback()
        val lines = _playgroundCode.value.lines()
        val result = debugger.runUntilPause(lines)
        _lastPauseReason.value = result.message
        syncFlowsFromDebugger()

        if (result.stepsExecuted > 0) {
            viewModelScope.launch {
                repository.recordExecution(result.stepsExecuted)
            }
        }
    }

    fun togglePlay() {
        if (_isPlaying.value) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        _isPlaying.value = true
        _lastPauseReason.value = null
        playJob = viewModelScope.launch {
            val lines = _playgroundCode.value.lines()
            var firstStep = true
            while (_isPlaying.value) {
                val currentState = debugger.currentSnapshot.cpuState
                if (!firstStep && _breakpoints.value.contains(currentState.ip)) {
                    val msg = "Paused at Breakpoint on Line ${currentState.ip + 1}."
                    debugger.updateCurrentSnapshot(
                        debugger.currentSnapshot.copy(
                            cpuState = currentState.copy(explanation = "⏸ $msg")
                        )
                    )
                    _lastPauseReason.value = msg
                    syncFlowsFromDebugger()
                    stopPlayback()
                    break
                }
                firstStep = false

                if (currentState.ip < 0 || currentState.ip >= lines.size) {
                    stopPlayback()
                    break
                }
                val outcome = debugger.stepForward(lines)
                syncFlowsFromDebugger()
                viewModelScope.launch {
                    repository.recordExecution(1)
                }

                val wp = outcome.triggeredWatchpoint
                if (wp != null) {
                    val msg = "Watchpoint triggered: ${wp.label()}"
                    debugger.updateCurrentSnapshot(
                        debugger.currentSnapshot.copy(
                            cpuState = debugger.currentSnapshot.cpuState.copy(explanation = "👁 $msg")
                        )
                    )
                    _lastPauseReason.value = msg
                    syncFlowsFromDebugger()
                    stopPlayback()
                    break
                }
                delay(1200) // 1.2 seconds execution interval per line
            }
        }
    }

    private fun stopPlayback() {
        _isPlaying.value = false
        playJob?.cancel()
        playJob = null
    }

    // --- STUDY & QUIZ INTERACTION ---

    fun selectQuizOption(optionIdx: Int) {
        if (!_quizSubmitted.value) {
            _selectedQuizOption.value = optionIdx
        }
    }

    fun submitQuiz() {
        val topic = _selectedTopic.value ?: return
        val quiz = topic.quiz ?: return
        val selected = _selectedQuizOption.value ?: return

        _quizSubmitted.value = true
        val correct = selected == quiz.correctAnswerIndex
        _quizIsCorrect.value = correct

        if (correct) {
            viewModelScope.launch {
                // Earn 100 points
                repository.completeLesson(topic.id, 100)
            }
        }
    }

    fun recordCurriculumCompletion(topicId: String, points: Int = 100) {
        viewModelScope.launch {
            repository.completeLesson(topicId, points)
        }
    }

    // --- AI TUTOR API OPERATIONS ---

    fun askAiToExplain() {
        val code = _playgroundCode.value
        val arch = _selectedArchitecture.value
        if (code.isBlank()) return

        _aiTutorLoading.value = true
        _aiTutorResponse.value = null

        viewModelScope.launch {
            val result = GeminiService.explainCode(code, arch)
            _aiTutorResponse.value = result
            _aiTutorLoading.value = false
        }
    }

    fun askAiToDiagnoseState() {
        val code = _playgroundCode.value
        val arch = _selectedArchitecture.value
        val state = _cpuState.value
        if (code.isBlank()) return

        _aiTutorLoading.value = true
        _aiTutorResponse.value = null

        viewModelScope.launch {
            val result = GeminiService.diagnoseState(
                code = code,
                architecture = arch,
                ip = state.ip,
                registers = state.registers,
                flags = state.flags,
                lastAction = state.explanation
            )
            _aiTutorResponse.value = result
            _aiTutorLoading.value = false
        }
    }

    fun askAiForChallengeHint(challengeGoal: String) {
        val code = _playgroundCode.value
        val arch = _selectedArchitecture.value

        _aiTutorLoading.value = true
        _aiTutorResponse.value = null

        viewModelScope.launch {
            val result = GeminiService.getChallengeHint(challengeGoal, code, arch)
            _aiTutorResponse.value = result
            _aiTutorLoading.value = false
        }
    }

    /**
     * Grades the current playground program against an expected register value.
     * Uses the C++20 native challenge grader via JNI on Android, with a Kotlin fallback on JVM.
     */
    fun gradePlaygroundChallenge(expectedReg: String, expectedVal: Int): Pair<Boolean, String> {
        val lines = _playgroundCode.value.lines()
        if (NativeX86Bridge.isNativeAvailable) {
            val nativeRes = NativeX86Bridge().use { bridge ->
                bridge.gradeX86Challenge(lines, expectedReg, expectedVal)
            }
            if (nativeRes != null) return nativeRes
        }

        var state = AssemblySimulator.createInitialState(_selectedArchitecture.value)
        var steps = 0
        while (steps < 500 && state.ip in lines.indices) {
            state = AssemblySimulator.executeStep(state, lines)
            steps++
        }
        val actual = state.registers[expectedReg.uppercase()] ?: 0
        return if (actual == expectedVal) {
            true to "Challenge passed in $steps steps!"
        } else {
            false to "Expected $expectedReg = $expectedVal, but got $actual."
        }
    }

    fun clearAiResponse() {
        _aiTutorResponse.value = null
    }

    // --- CUSTOM USER FILE OPERATIONS ---

    fun saveProgram(title: String) {
        val code = _playgroundCode.value
        val arch = _selectedArchitecture.value.codeName
        if (code.isBlank() || title.isBlank()) return

        viewModelScope.launch {
            repository.saveProgram(
                UserProgram(
                    title = title,
                    code = code,
                    architecture = arch
                )
            )
        }
    }

    fun loadUserProgram(program: UserProgram) {
        val matchedArch = Architecture.values().find { it.codeName == program.architecture } ?: Architecture.X86
        _selectedArchitecture.value = matchedArch
        _playgroundCode.value = program.code
        resetCpu(matchedArch)
    }

    fun deleteProgram(id: Int) {
        viewModelScope.launch {
            repository.deleteProgram(id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
    }
}
