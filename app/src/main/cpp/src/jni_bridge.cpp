#include <jni.h>
#include "assembly/challenge_grader.hpp"
#include "assembly/lexer.hpp"
#include "assembly/linter.hpp"
#include "assembly/x86_engine.hpp"

#include <memory>
#include <string>
#include <vector>

namespace {

std::string jstring_to_std(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    std::string out(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

assembly::X86Engine* from_handle(jlong handle) {
    return reinterpret_cast<assembly::X86Engine*>(handle);
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeCreate(JNIEnv*, jobject) {
    auto* engine = new assembly::X86Engine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    delete from_handle(handle);
}

JNIEXPORT void JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeReset(JNIEnv*, jobject, jlong handle) {
    if (auto* e = from_handle(handle)) e->reset();
}

JNIEXPORT jint JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeGetRegister(JNIEnv* env, jobject, jlong handle, jstring name) {
    auto* e = from_handle(handle);
    if (!e) return 0;
    return e->get_register(jstring_to_std(env, name));
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeSetRegister(JNIEnv* env, jobject, jlong handle, jstring name, jint value, jstring reason) {
    auto* e = from_handle(handle);
    if (!e) return JNI_FALSE;
    return e->set_register(jstring_to_std(env, name), value, jstring_to_std(env, reason)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeToggleRegisterBit(JNIEnv* env, jobject, jlong handle, jstring name, jint bitIndex) {
    auto* e = from_handle(handle);
    if (!e) return JNI_FALSE;
    return e->toggle_register_bit(jstring_to_std(env, name), bitIndex) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeExecuteInstruction(JNIEnv* env, jobject, jlong handle, jstring line) {
    auto* e = from_handle(handle);
    if (!e) return JNI_FALSE;
    return e->execute_instruction(jstring_to_std(env, line)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeLoadProgram(JNIEnv* env, jobject, jlong handle, jobjectArray lines) {
    auto* e = from_handle(handle);
    if (!e || !lines) return;
    jsize len = env->GetArrayLength(lines);
    std::vector<std::string> prog;
    prog.reserve(static_cast<size_t>(len));
    for (jsize i = 0; i < len; ++i) {
        auto jline = static_cast<jstring>(env->GetObjectArrayElement(lines, i));
        prog.push_back(jstring_to_std(env, jline));
        env->DeleteLocalRef(jline);
    }
    e->load_program(prog);
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeStepProgram(JNIEnv*, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return (e && e->step_program()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeUndo(JNIEnv*, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return (e && e->undo()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeRedo(JNIEnv*, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return (e && e->redo()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeGetEflags(JNIEnv*, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return e ? static_cast<jint>(e->state().eflags) : 0;
}

JNIEXPORT jlong JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeGetCycleCount(JNIEnv*, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return e ? static_cast<jlong>(e->state().cycle_count) : 0;
}

JNIEXPORT jstring JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeGetLastAction(JNIEnv* env, jobject, jlong handle) {
    auto* e = from_handle(handle);
    return env->NewStringUTF(e ? e->state().last_action.c_str() : "");
}

JNIEXPORT jintArray JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeTokenize(JNIEnv* env, jobject, jstring source) {
    auto spans = assembly::tokenize_x86_assembly(jstring_to_std(env, source));
    std::vector<jint> packed;
    packed.reserve(spans.size() * 3);
    for (const auto& s : spans) {
        packed.push_back(s.start);
        packed.push_back(s.length);
        packed.push_back(static_cast<jint>(s.type));
    }
    jintArray arr = env->NewIntArray(static_cast<jsize>(packed.size()));
    if (arr && !packed.empty()) {
        env->SetIntArrayRegion(arr, 0, static_cast<jsize>(packed.size()), packed.data());
    }
    return arr;
}

JNIEXPORT jobjectArray JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeAnalyzeAssembly(
    JNIEnv* env, jobject, jstring source, jint archCode) {
    auto diags = assembly::analyze_assembly(
        jstring_to_std(env, source),
        static_cast<assembly::Architecture>(archCode));
    jclass strCls = env->FindClass("java/lang/String");
    jobjectArray out = env->NewObjectArray(static_cast<jsize>(diags.size()), strCls, nullptr);
    for (size_t i = 0; i < diags.size(); ++i) {
        std::string encoded = std::to_string(diags[i].line_index) + "|" +
                              (diags[i].is_error ? "1" : "0") + "|" + diags[i].message;
        jstring jstr = env->NewStringUTF(encoded.c_str());
        env->SetObjectArrayElement(out, static_cast<jsize>(i), jstr);
        env->DeleteLocalRef(jstr);
    }
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_example_simulator_NativeX86Bridge_nativeGradeX86Challenge(
    JNIEnv* env, jobject, jobjectArray lines, jstring expectedReg, jint expectedVal) {
    if (!lines) return env->NewStringUTF("0|No program lines provided.");
    jsize len = env->GetArrayLength(lines);
    std::vector<std::string> prog;
    prog.reserve(static_cast<size_t>(len));
    for (jsize i = 0; i < len; ++i) {
        auto jline = static_cast<jstring>(env->GetObjectArrayElement(lines, i));
        prog.push_back(jstring_to_std(env, jline));
        env->DeleteLocalRef(jline);
    }
    assembly::ChallengeSpec spec;
    spec.arch = assembly::Architecture::X86;
    spec.expected_regs[jstring_to_std(env, expectedReg)] = expectedVal;
    auto res = assembly::grade_challenge(prog, spec);
    std::string encoded = (res.passed ? "1|" : "0|") + res.feedback;
    return env->NewStringUTF(encoded.c_str());
}

} // extern "C"
