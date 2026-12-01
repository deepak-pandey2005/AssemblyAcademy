package com.example.simulator

/**
 * JNI bridge to the native C++20 assembly_core engine (libassembly_jni.so).
 */
class NativeX86Bridge : AutoCloseable {

    private var handle: Long = 0L

    val isReady: Boolean
        get() = isNativeAvailable && handle != 0L

    init {
        if (isNativeAvailable) {
            handle = nativeCreate()
        }
    }

    fun reset() {
        if (isReady) nativeReset(handle)
    }

    fun getRegister(name: String): Int =
        if (isReady) nativeGetRegister(handle, name) else 0

    fun setRegister(name: String, value: Int, reason: String = ""): Boolean =
        if (isReady) nativeSetRegister(handle, name, value, reason) else false

    fun toggleRegisterBit(name: String, bitIndex: Int): Boolean =
        if (isReady) nativeToggleRegisterBit(handle, name, bitIndex) else false

    fun executeInstruction(line: String): Boolean =
        if (isReady) nativeExecuteInstruction(handle, line) else false

    fun loadProgram(lines: List<String>) {
        if (isReady) nativeLoadProgram(handle, lines.toTypedArray())
    }

    fun stepProgram(): Boolean =
        if (isReady) nativeStepProgram(handle) else false

    fun undo(): Boolean =
        if (isReady) nativeUndo(handle) else false

    fun redo(): Boolean =
        if (isReady) nativeRedo(handle) else false

    fun getEflags(): Int =
        if (isReady) nativeGetEflags(handle) else 0

    fun getCycleCount(): Long =
        if (isReady) nativeGetCycleCount(handle) else 0L

    fun getLastAction(): String =
        if (isReady) nativeGetLastAction(handle) else ""

    fun tokenize(source: String): IntArray =
        if (isNativeAvailable) nativeTokenize(source) else intArrayOf()

    fun analyzeAssembly(source: String, archCode: Int): Array<String>? =
        if (isNativeAvailable) nativeAnalyzeAssembly(source, archCode) else null

    fun gradeX86Challenge(lines: List<String>, expectedReg: String, expectedVal: Int): Pair<Boolean, String>? {
        if (!isNativeAvailable) return null
        val raw = nativeGradeX86Challenge(lines.toTypedArray(), expectedReg, expectedVal)
        val sep = raw.indexOf('|')
        if (sep == -1) return null
        return (raw.substring(0, sep) == "1") to raw.substring(sep + 1)
    }

    override fun close() {
        if (isReady) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeReset(handle: Long)
    private external fun nativeGetRegister(handle: Long, name: String): Int
    private external fun nativeSetRegister(handle: Long, name: String, value: Int, reason: String): Boolean
    private external fun nativeToggleRegisterBit(handle: Long, name: String, bitIndex: Int): Boolean
    private external fun nativeExecuteInstruction(handle: Long, line: String): Boolean
    private external fun nativeLoadProgram(handle: Long, lines: Array<String>)
    private external fun nativeStepProgram(handle: Long): Boolean
    private external fun nativeUndo(handle: Long): Boolean
    private external fun nativeRedo(handle: Long): Boolean
    private external fun nativeGetEflags(handle: Long): Int
    private external fun nativeGetCycleCount(handle: Long): Long
    private external fun nativeGetLastAction(handle: Long): String
    private external fun nativeTokenize(source: String): IntArray
    private external fun nativeAnalyzeAssembly(source: String, archCode: Int): Array<String>
    private external fun nativeGradeX86Challenge(lines: Array<String>, expectedReg: String, expectedVal: Int): String

    companion object {
        val isNativeAvailable: Boolean by lazy {
            try {
                System.loadLibrary("assembly_jni")
                true
            } catch (_: UnsatisfiedLinkError) {
                false
            }
        }
    }
}
