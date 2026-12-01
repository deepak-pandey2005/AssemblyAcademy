package com.example.simulator

import com.example.model.Architecture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssemblySimulatorSyscallAndCallTest {

    @Test
    fun callAndRet_preservesStackFrameAndResumesAfterCallSite() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        val program = listOf(
            "MOV EAX, 5",
            "CALL add_ten",
            "ADD EAX, 1",
            "HLT",
            "add_ten:",
            "ADD EAX, 10",
            "RET"
        )

        val result = debugger.runUntilPause(program)
        assertEquals(PauseReason.PROGRAM_END, result.reason)
        assertEquals(16, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertEquals(1000, debugger.currentSnapshot.cpuState.registers["ESP"])
        assertTrue(debugger.currentSnapshot.cpuState.stack.isEmpty())
    }

    @Test
    fun int80_sysWriteReadsAsciiStringFromMemoryAndSysExitHalts() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        // Inject "HI!" (0x48, 0x49, 0x21, 0x00) at 0x1000 in little-endian dword
        val packedHi = 0x48 or (0x49 shl 8) or (0x21 shl 16)
        val initialSnap = debugger.currentSnapshot
        val memWithHi = initialSnap.cpuState.memory.toMutableMap().apply {
            this[0x1000] = packedHi
        }
        debugger.updateCurrentSnapshot(
            initialSnap.copy(cpuState = initialSnap.cpuState.copy(memory = memWithHi))
        )

        val program = listOf(
            "MOV EAX, 4",
            "MOV EBX, 1",
            "MOV ECX, 4096",
            "MOV EDX, 3",
            "INT 0x80",
            "MOV EAX, 1",
            "MOV EBX, 0",
            "INT 0x80",
            "MOV EAX, 999" // Must never execute after sys_exit
        )

        val result = debugger.runUntilPause(program)
        assertEquals(PauseReason.PROGRAM_END, result.reason)
        assertEquals(1, debugger.currentSnapshot.cpuState.registers["EAX"])
        assertEquals(
            listOf("sys_write[fd=1]: \"HI!\"", "sys_exit(0)"),
            debugger.currentSnapshot.cpuState.consoleOutput
        )
    }

    @Test
    fun syscall64_writesStdoutAndExits() {
        val debugger = TimeTravelDebugger()
        debugger.reset(Architecture.X86)

        // Inject "OK" (0x4F, 0x4B) at 0x2000
        val packedOk = 0x4F or (0x4B shl 8)
        val initialSnap = debugger.currentSnapshot
        val memWithOk = initialSnap.cpuState.memory.toMutableMap().apply {
            this[0x2000] = packedOk
        }
        debugger.updateCurrentSnapshot(
            initialSnap.copy(cpuState = initialSnap.cpuState.copy(memory = memWithOk))
        )

        val program = listOf(
            "MOV RAX, 1",
            "MOV RDI, 1",
            "MOV RSI, 8192",
            "MOV RDX, 2",
            "SYSCALL",
            "MOV RAX, 60",
            "MOV RDI, 7",
            "SYSCALL"
        )

        val result = debugger.runUntilPause(program)
        assertEquals(PauseReason.PROGRAM_END, result.reason)
        assertEquals(
            listOf("sys_write[fd=1]: \"OK\"", "sys_exit(7)"),
            debugger.currentSnapshot.cpuState.consoleOutput
        )
    }
}
