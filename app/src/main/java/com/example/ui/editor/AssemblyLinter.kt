package com.example.ui.editor

import com.example.model.Architecture
import com.example.simulator.NativeX86Bridge

data class AssemblyDiagnostic(
    val lineIndex: Int,
    val message: String,
    val isError: Boolean = true
)

/**
 * Lightweight static analyzer for assembly source code in the editor.
 * Catches common mistakes (e.g., memory-to-memory MOV in x86, undefined jump labels,
 * mismatched brackets) before the user hits Step/Run.
 */
object AssemblyLinter {

    private val BRANCH_OPCODES = setOf(
        "JMP", "JE", "JZ", "JNE", "JNZ", "JG", "JNLE", "JGE", "JNL",
        "JL", "JNGE", "JLE", "JNG", "JA", "JB", "JC", "JNC", "JS", "JNS",
        "LOOP", "CALL", "B", "BEQ", "BNE", "BL", "BGT", "BGE", "BLT", "BLE"
    )

    private val nativeBridge: NativeX86Bridge? by lazy {
        if (NativeX86Bridge.isNativeAvailable) NativeX86Bridge() else null
    }

    fun analyze(source: String, architecture: Architecture = Architecture.X86): List<AssemblyDiagnostic> {
        if (source.isBlank()) return emptyList()

        val bridge = nativeBridge
        if (bridge != null && NativeX86Bridge.isNativeAvailable) {
            val archCode = when (architecture) {
                Architecture.X86 -> 0
                Architecture.ARM -> 1
                Architecture.OS_DEV -> 2
                Architecture.GPU_DEV -> 3
            }
            val raw = bridge.analyzeAssembly(source, archCode)
            if (raw != null) {
                return raw.mapNotNull { entry ->
                    val p1 = entry.indexOf('|')
                    val p2 = if (p1 != -1) entry.indexOf('|', p1 + 1) else -1
                    if (p1 == -1 || p2 == -1) return@mapNotNull null
                    val line = entry.substring(0, p1).toIntOrNull() ?: 0
                    val isErr = entry.substring(p1 + 1, p2) == "1"
                    val msg = entry.substring(p2 + 1)
                    AssemblyDiagnostic(lineIndex = line, message = msg, isError = isErr)
                }
            }
        }

        val lines = source.lines()
        val diagnostics = mutableListOf<AssemblyDiagnostic>()

        // Pass 1: collect defined labels
        val definedLabels = mutableSetOf<String>()
        for (raw in lines) {
            val clean = stripComment(raw)
            val colonIdx = clean.indexOf(':')
            if (colonIdx > 0) {
                val bracketIdx = clean.indexOf('[')
                if (bracketIdx == -1 || colonIdx < bracketIdx) {
                    val label = clean.substring(0, colonIdx).trim().uppercase()
                    if (label.isNotEmpty()) definedLabels.add(label)
                }
            }
        }

        // Pass 2: validate each line
        lines.forEachIndexed { idx, raw ->
            val clean = stripComment(raw)
            if (clean.isEmpty() || clean.endsWith(":")) return@forEachIndexed

            // Mismatched brackets
            val openBrackets = clean.count { it == '[' }
            val closeBrackets = clean.count { it == ']' }
            if (openBrackets != closeBrackets) {
                diagnostics.add(
                    AssemblyDiagnostic(
                        lineIndex = idx,
                        message = "Line ${idx + 1}: Mismatched '[' and ']' brackets."
                    )
                )
            }

            // Strip inline label if present
            val stmt = run {
                val colonIdx = clean.indexOf(':')
                val bracketIdx = clean.indexOf('[')
                if (colonIdx > 0 && (bracketIdx == -1 || colonIdx < bracketIdx)) {
                    clean.substring(colonIdx + 1).trim()
                } else {
                    clean
                }
            }
            if (stmt.isEmpty()) return@forEachIndexed

            val firstSpace = stmt.indexOfFirst { it == ' ' || it == '\t' }
            val opcode = (if (firstSpace == -1) stmt else stmt.substring(0, firstSpace)).uppercase()
            val operands = if (firstSpace == -1) {
                emptyList()
            } else {
                stmt.substring(firstSpace + 1).split(',').map { it.trim() }.filter { it.isNotEmpty() }
            }

            // x86 memory-to-memory MOV check
            if (architecture == Architecture.X86 && opcode == "MOV" && operands.size >= 2) {
                val op0Mem = operands[0].contains('[') && operands[0].contains(']')
                val op1Mem = operands[1].contains('[') && operands[1].contains(']')
                if (op0Mem && op1Mem) {
                    diagnostics.add(
                        AssemblyDiagnostic(
                            lineIndex = idx,
                            message = "Line ${idx + 1}: x86 forbids memory-to-memory MOV. Use a register first."
                        )
                    )
                }
            }

            // Undefined branch target check
            if (opcode in BRANCH_OPCODES && operands.isNotEmpty()) {
                val target = operands[0].uppercase()
                val isNumeric = target.toIntOrNull() != null ||
                    target.startsWith("0X") ||
                    target.startsWith("#")
                val isRegister = target in setOf("LR", "PC", "EAX", "EBX", "ECX", "EDX")
                if (!isNumeric && !isRegister && target !in definedLabels) {
                    diagnostics.add(
                        AssemblyDiagnostic(
                            lineIndex = idx,
                            message = "Line ${idx + 1}: Undefined label '$target'.",
                            isError = false
                        )
                    )
                }
            }
        }

        return diagnostics
    }

    private fun stripComment(line: String): String {
        var inQuote = false
        var quoteChar = ' '
        for (i in line.indices) {
            val c = line[i]
            if (inQuote) {
                if (c == quoteChar) inQuote = false
            } else {
                if (c == '\'' || c == '"') {
                    inQuote = true
                    quoteChar = c
                } else if (c == ';' || c == '#' || (c == '/' && i + 1 < line.length && line[i + 1] == '/')) {
                    return line.substring(0, i).trim()
                }
            }
        }
        return line.trim()
    }
}
