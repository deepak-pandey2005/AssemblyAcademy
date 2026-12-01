package com.example.simulator

/**
 * JNI bridge to the Rust native core (libassembly_rust.so) for
 * opcode hex-encoding previews and curriculum JSON validation.
 */
object NativeRustBridge {

    val isNativeAvailable: Boolean by lazy {
        try {
            System.loadLibrary("assembly_rust")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun assemblePreviewHex(line: String): String {
        if (isNativeAvailable) return nativeAssemblePreviewHex(line)
        return fallbackAssemblePreviewHex(line)
    }

    private fun fallbackAssemblePreviewHex(line: String): String {
        val clean = line.substringBefore(';').trim().uppercase()
        if (clean.isEmpty() || clean.endsWith(":")) return ""
        val parts = clean.split(Regex("\\s+"))
        val opcode = parts.firstOrNull() ?: return ""
        val op1 = parts.getOrNull(1)?.trimEnd(',') ?: ""
        return when (opcode) {
            "NOP" -> "90"
            "RET" -> "C3"
            "HLT" -> "F4"
            "PUSH" -> when (op1) {
                "EAX" -> "50"; "ECX" -> "51"; "EDX" -> "52"; "EBX" -> "53"
                "ESP" -> "54"; "EBP" -> "55"; "ESI" -> "56"; "EDI" -> "57"
                else -> "68 .."
            }
            "POP" -> when (op1) {
                "EAX" -> "58"; "ECX" -> "59"; "EDX" -> "5A"; "EBX" -> "5B"
                "ESP" -> "5C"; "EBP" -> "5D"; "ESI" -> "5E"; "EDI" -> "5F"
                else -> "8F .."
            }
            "MOV" -> "89/B8"
            "ADD" -> "01/83"
            "SUB" -> "29/83"
            "XOR" -> "31 .."
            "CMP" -> "39/3D"
            "JMP" -> "E9 .."
            "CALL" -> "E8 .."
            else -> ".."
        }
    }

    fun validateRegistersJson(json: String): String {
        if (!isNativeAvailable) return "UNAVAILABLE"
        return nativeValidateRegistersJson(json)
    }

    private external fun nativeAssemblePreviewHex(line: String): String
    private external fun nativeValidateRegistersJson(json: String): String
}
