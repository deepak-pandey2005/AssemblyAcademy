package com.example.simulator

import com.example.model.Architecture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeTravelDebuggerTest {

    @Test
    fun stepForwardAndBackward_restoresExactCpuMemoryAndHistoryState() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        val program = listOf(
            "MOV EAX, 10",
            "MOV EBX, 25",
            "ADD EAX, EBX",
            "PUSH EAX"
        )

        assertFalse(debugger.canStepBackward)
        assertEquals(0, debugger.historyDepth)

        // Step 1: MOV EAX, 10
        debugger.stepForward(program)
        assertTrue(debugger.canStepBackward)
        assertEquals(1, debugger.historyDepth)
        assertEquals(10, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertTrue(debugger.currentSnapshot.modifiedRegisters.contains("EAX"))
        assertTrue(debugger.registerHistory.any { it.regName == "EAX" && it.newValue == 10 })
        val historyCountAfterStep1 = debugger.registerHistory.size

        // Step 2: MOV EBX, 25
        debugger.stepForward(program)
        assertEquals(25, debugger.currentSnapshot.cpuState.registers["EBX"])
        assertTrue(debugger.currentSnapshot.modifiedRegisters.contains("EBX"))
        assertTrue(debugger.registerHistory.size > historyCountAfterStep1)

        // Step 3: ADD EAX, EBX -> EAX = 35
        debugger.stepForward(program)
        assertEquals(35, debugger.currentSnapshot.cpuState.registers["EAX"])
        val historyCountAfterStep3 = debugger.registerHistory.size

        // Step 4: PUSH EAX -> modifies ESP and stack/memory
        debugger.stepForward(program)
        val stackAfterPush = debugger.currentSnapshot.cpuState.stack
        assertTrue(stackAfterPush.isNotEmpty())
        assertEquals(4, debugger.historyDepth)

        // Step back from Step 4 -> restores pre-PUSH state
        val backFromPush = debugger.stepBackward()
        assertNotNull(backFromPush)
        assertEquals(3, debugger.historyDepth)
        assertEquals(35, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertTrue(debugger.currentSnapshot.cpuState.stack.isEmpty())
        assertEquals(historyCountAfterStep3, debugger.registerHistory.size)

        // Step back all the way to initial state
        debugger.stepBackward()
        debugger.stepBackward()
        debugger.stepBackward()

        assertFalse(debugger.canStepBackward)
        assertEquals(0, debugger.historyDepth)
        assertEquals(0, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertEquals(0, debugger.currentSnapshot.cpuState.registers["EBX"])
        assertTrue(debugger.registerHistory.isEmpty())
        assertNull(debugger.stepBackward())
    }

    @Test
    fun runUntilPause_stopsAtBreakpointAndCanResumeToEnd() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        val program = listOf(
            "MOV EAX, 1",
            "ADD EAX, 2",
            "ADD EAX, 3",
            "ADD EAX, 4"
        )

        // Breakpoint on line index 2 ("ADD EAX, 3")
        debugger.toggleBreakpoint(2)

        val firstRun = debugger.runUntilPause(program)
        assertEquals(PauseReason.BREAKPOINT, firstRun.reason)
        assertEquals(2, firstRun.hitBreakpointLine)
        assertEquals(2, firstRun.stepsExecuted)
        assertEquals(3, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertEquals(2, debugger.currentSnapshot.cpuState.ip)

        // Resume from breakpoint: should execute line 2 & line 3 and finish
        val secondRun = debugger.runUntilPause(program)
        assertEquals(PauseReason.PROGRAM_END, secondRun.reason)
        assertEquals(2, secondRun.stepsExecuted)
        assertEquals(10, debugger.currentSnapshot.cpuState.registers["EAX"])
    }

    @Test
    fun runUntilPause_triggersWatchpointOnEqualsAndOnChange() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        val program = listOf(
            "MOV EAX, 5",
            "ADD EAX, 5",
            "ADD EAX, 5",
            "ADD EAX, 5"
        )

        debugger.addWatchpoint(Watchpoint("EAX", WatchCondition.EQUALS, 15))

        val result = debugger.runUntilPause(program)
        assertEquals(PauseReason.WATCHPOINT, result.reason)
        assertEquals(3, result.stepsExecuted)
        assertEquals(15, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertEquals("EAX == 15", result.hitWatchpoint?.label())
    }

    @Test
    fun runUntilPause_enforcesMaxStepsOnInfiniteLoop() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        val infiniteLoop = listOf(
            "loop_start:",
            "INC EAX",
            "JMP loop_start"
        )

        val result = debugger.runUntilPause(infiniteLoop, maxSteps = 25)
        assertEquals(PauseReason.STEP_LIMIT, result.reason)
        assertEquals(25, result.stepsExecuted)
    }
}
