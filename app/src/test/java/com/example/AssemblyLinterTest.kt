package com.example

import com.example.model.Architecture
import com.example.ui.editor.AssemblyLinter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssemblyLinterTest {

    @Test
    fun detectsMemoryToMemoryMovInX86() {
        val code = """
            MOV EAX, 10
            MOV [100], [104]
        """.trimIndent()
        val diags = AssemblyLinter.analyze(code, Architecture.X86)
        assertEquals(1, diags.size)
        assertEquals(1, diags[0].lineIndex)
        assertTrue(diags[0].isError)
    }

    @Test
    fun detectsMismatchedBracketsAndUndefinedLabels() {
        val code = """
            start:
            MOV EAX, [EBX + 4
            JMP missing_label
            JMP start
        """.trimIndent()
        val diags = AssemblyLinter.analyze(code, Architecture.X86)
        assertEquals(2, diags.size)
        assertTrue(diags[0].isError)
        assertFalse(diags[1].isError)
    }

    @Test
    fun validArmProgramProducesNoDiagnostics() {
        val code = """
            MOV R0, #10
            loop:
            SUBS R0, R0, #1
            BNE loop
        """.trimIndent()
        val diags = AssemblyLinter.analyze(code, Architecture.ARM)
        assertTrue(diags.isEmpty())
    }
}
