package com.example.simulator

import com.example.model.Architecture

/**
 * Condition under which a register watchpoint pauses execution.
 */
enum class WatchCondition(val symbol: String) {
    ON_CHANGE("changed"),
    EQUALS("=="),
    GREATER_THAN(">"),
    LESS_THAN("<")
}

/**
 * Watches a CPU register during execution and pauses when [condition] is satisfied.
 */
data class Watchpoint(
    val register: String,
    val condition: WatchCondition,
    val targetValue: Int? = null
) {
    val normalizedRegister: String = register.trim().uppercase()

    fun matches(oldValue: Int, newValue: Int): Boolean {
        return when (condition) {
            WatchCondition.ON_CHANGE -> oldValue != newValue
            WatchCondition.EQUALS -> targetValue != null && newValue == targetValue
            WatchCondition.GREATER_THAN -> targetValue != null && newValue > targetValue
            WatchCondition.LESS_THAN -> targetValue != null && newValue < targetValue
        }
    }

    fun label(): String = when (condition) {
        WatchCondition.ON_CHANGE -> "$normalizedRegister changed"
        else -> "$normalizedRegister ${condition.symbol} ${targetValue ?: 0}"
    }
}

/**
 * Records a single register mutation for the execution timeline.
 */
data class RegisterDelta(
    val regName: String,
    val oldValue: Int,
    val newValue: Int,
    val stepIndex: Int,
    val instruction: String = ""
)

/**
 * Immutable snapshot of simulator and diff state at a single point in execution.
 */
data class DebugSnapshot(
    val cpuState: CpuState,
    val previousRegisters: Map<String, Int> = emptyMap(),
    val modifiedRegisters: Set<String> = emptySet(),
    val previousMemory: Map<Int, Int> = emptyMap(),
    val modifiedMemoryAddresses: Set<Int> = emptySet(),
    val registerHistoryCount: Int = 0
)

enum class PauseReason {
    BREAKPOINT,
    WATCHPOINT,
    PROGRAM_END,
    STEP_LIMIT
}

data class StepOutcome(
    val snapshot: DebugSnapshot,
    val triggeredWatchpoint: Watchpoint? = null
)

data class RunResult(
    val stepsExecuted: Int,
    val reason: PauseReason,
    val message: String,
    val hitBreakpointLine: Int? = null,
    val hitWatchpoint: Watchpoint? = null
)

/**
 * Pure-Kotlin time-travel debugger managing execution snapshots, line breakpoints,
 * and register watchpoints on top of [AssemblySimulator].
 */
class TimeTravelDebugger(
    private val maxHistorySize: Int = 100
) {
    private val undoStack = ArrayDeque<DebugSnapshot>()
    private val _registerHistory = mutableListOf<RegisterDelta>()
    private val _breakpoints = mutableSetOf<Int>()
    private val _watchpoints = mutableListOf<Watchpoint>()

    var currentSnapshot: DebugSnapshot = DebugSnapshot(
        cpuState = AssemblySimulator.createInitialState(Architecture.X86)
    )
        private set

    val canStepBackward: Boolean
        get() = undoStack.isNotEmpty()

    val historyDepth: Int
        get() = undoStack.size

    val breakpoints: Set<Int>
        get() = _breakpoints.toSet()

    val watchpoints: List<Watchpoint>
        get() = _watchpoints.toList()

    val registerHistory: List<RegisterDelta>
        get() = _registerHistory.toList()

    fun reset(arch: Architecture) {
        undoStack.clear()
        _registerHistory.clear()
        currentSnapshot = DebugSnapshot(
            cpuState = AssemblySimulator.createInitialState(arch)
        )
    }

    fun toggleBreakpoint(lineIndex: Int): Set<Int> {
        if (!_breakpoints.add(lineIndex)) {
            _breakpoints.remove(lineIndex)
        }
        return breakpoints
    }

    fun clearBreakpoints() {
        _breakpoints.clear()
    }

    fun addWatchpoint(watchpoint: Watchpoint): List<Watchpoint> {
        val normalized = watchpoint.copy(register = watchpoint.normalizedRegister)
        if (_watchpoints.none { it == normalized }) {
            _watchpoints.add(normalized)
        }
        return watchpoints
    }

    fun removeWatchpoint(watchpoint: Watchpoint): List<Watchpoint> {
        _watchpoints.remove(watchpoint)
        return watchpoints
    }

    fun clearWatchpoints() {
        _watchpoints.clear()
    }

    fun updateCurrentSnapshot(
        snapshot: DebugSnapshot,
        extraRegisterDelta: RegisterDelta? = null
    ) {
        currentSnapshot = snapshot
        if (extraRegisterDelta != null) {
            _registerHistory.add(extraRegisterDelta)
            if (_registerHistory.size > 40) {
                _registerHistory.removeAt(0)
            }
        }
    }

    fun stepForward(lines: List<String>): StepOutcome {
        val prevSnapshot = currentSnapshot
        val prevState = prevSnapshot.cpuState

        undoStack.addLast(prevSnapshot)
        if (undoStack.size > maxHistorySize) {
            undoStack.removeFirst()
        }

        val nextState = AssemblySimulator.executeStep(prevState, lines)
        val currentLineCode = lines.getOrNull(prevState.ip)?.trim() ?: ""

        val changedRegs = mutableSetOf<String>()
        val newDeltas = mutableListOf<RegisterDelta>()
        var hitWatchpoint: Watchpoint? = null

        nextState.registers.forEach { (reg, newVal) ->
            val oldVal = prevState.registers[reg] ?: 0
            if (oldVal != newVal) {
                changedRegs.add(reg)
                newDeltas.add(
                    RegisterDelta(
                        regName = reg,
                        oldValue = oldVal,
                        newValue = newVal,
                        stepIndex = prevState.ip + 1,
                        instruction = currentLineCode
                    )
                )
            }
            if (hitWatchpoint == null) {
                hitWatchpoint = _watchpoints.firstOrNull { wp ->
                    wp.normalizedRegister == reg.uppercase() && wp.matches(oldVal, newVal)
                }
            }
        }

        val changedMem = mutableSetOf<Int>()
        nextState.memory.forEach { (addr, newVal) ->
            if (prevState.memory[addr] != newVal) {
                changedMem.add(addr)
                changedMem.add(addr + 1)
                changedMem.add(addr + 2)
                changedMem.add(addr + 3)
            }
        }

        if (newDeltas.isNotEmpty()) {
            _registerHistory.addAll(newDeltas)
            while (_registerHistory.size > 40) {
                _registerHistory.removeAt(0)
            }
        }

        val nextSnapshot = DebugSnapshot(
            cpuState = nextState,
            previousRegisters = prevState.registers,
            modifiedRegisters = changedRegs,
            previousMemory = prevState.memory,
            modifiedMemoryAddresses = changedMem,
            registerHistoryCount = _registerHistory.size
        )
        currentSnapshot = nextSnapshot

        return StepOutcome(
            snapshot = nextSnapshot,
            triggeredWatchpoint = hitWatchpoint
        )
    }

    fun stepBackward(): DebugSnapshot? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        while (_registerHistory.size > previous.registerHistoryCount) {
            _registerHistory.removeAt(_registerHistory.lastIndex)
        }
        currentSnapshot = previous
        return previous
    }

    /**
     * Fast-forwards execution until a line breakpoint is reached, a watchpoint triggers,
     * the program finishes, or [maxSteps] is exceeded.
     */
    fun runUntilPause(lines: List<String>, maxSteps: Int = 500): RunResult {
        var steps = 0
        var firstStep = true

        while (steps < maxSteps) {
            val state = currentSnapshot.cpuState
            if (state.ip < 0 || state.ip >= lines.size) {
                return RunResult(
                    stepsExecuted = steps,
                    reason = PauseReason.PROGRAM_END,
                    message = "Program finished after $steps step(s)."
                )
            }

            if (!firstStep && _breakpoints.contains(state.ip)) {
                val bpLine = state.ip
                currentSnapshot = currentSnapshot.copy(
                    cpuState = state.copy(
                        explanation = "⏸ Paused at Breakpoint on Line ${bpLine + 1}."
                    )
                )
                return RunResult(
                    stepsExecuted = steps,
                    reason = PauseReason.BREAKPOINT,
                    message = "Paused at Breakpoint on Line ${bpLine + 1}.",
                    hitBreakpointLine = bpLine
                )
            }
            firstStep = false

            val outcome = stepForward(lines)
            steps++

            val wp = outcome.triggeredWatchpoint
            if (wp != null) {
                val pausedState = outcome.snapshot.cpuState
                currentSnapshot = outcome.snapshot.copy(
                    cpuState = pausedState.copy(
                        explanation = "👁 Watchpoint triggered: ${wp.label()}"
                    )
                )
                return RunResult(
                    stepsExecuted = steps,
                    reason = PauseReason.WATCHPOINT,
                    message = "Watchpoint triggered: ${wp.label()}",
                    hitWatchpoint = wp
                )
            }
        }

        val state = currentSnapshot.cpuState
        currentSnapshot = currentSnapshot.copy(
            cpuState = state.copy(
                explanation = "⚠ Stopped after $maxSteps steps (step limit reached)."
            )
        )
        return RunResult(
            stepsExecuted = steps,
            reason = PauseReason.STEP_LIMIT,
            message = "Stopped after $maxSteps steps (possible infinite loop)."
        )
    }
}
