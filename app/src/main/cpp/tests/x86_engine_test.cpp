#include "assembly/arm_engine.hpp"
#include "assembly/challenge_grader.hpp"
#include "assembly/lexer.hpp"
#include "assembly/linter.hpp"
#include "assembly/os_gpu_engine.hpp"
#include "assembly/x86_engine.hpp"

#include <cassert>
#include <iostream>

using assembly::TokenType;
using assembly::X86Engine;

void test_subregister_aliasing() {
    X86Engine cpu;
    assert(cpu.set_register("EAX", 0x12345678, "load"));
    assert(cpu.get_register("EAX") == 0x12345678);
    assert(cpu.get_register("AX") == 0x5678);
    assert(cpu.get_register("AH") == 0x56);
    assert(cpu.get_register("AL") == 0x78);

    assert(cpu.set_register("AL", 0x99));
    assert(cpu.get_register("EAX") == 0x12345699);

    assert(cpu.set_register("AH", 0xAA));
    assert(cpu.get_register("EAX") == 0x1234AA99);

    assert(cpu.set_register("AX", 0x0042));
    assert(cpu.get_register("EAX") == 0x12340042);
}

void test_eflags_and_arithmetic() {
    X86Engine cpu;
    cpu.set_register("EAX", 0x7FFFFFFF);
    assert(cpu.execute_instruction("ADD EAX, 1"));
    assert(cpu.get_register("EAX") == static_cast<int32_t>(0x80000000u));
    assert(cpu.state().sf());
    assert(cpu.state().of());
    assert(!cpu.state().zf());
    assert(!cpu.state().cf());

    cpu.set_register("EDX", 0);
    assert(cpu.execute_instruction("SUB EDX, 5"));
    assert(cpu.get_register("EDX") == -5);
    assert(cpu.state().sf());
    assert(cpu.state().cf());
    assert(!cpu.state().zf());

    assert(cpu.execute_instruction("XOR EAX, EAX"));
    assert(cpu.get_register("EAX") == 0);
    assert(cpu.state().zf());
    assert(!cpu.state().cf());
    assert(!cpu.state().of());
}

void test_program_loop_and_stack() {
    X86Engine cpu;
    cpu.load_program({
        "MOV ECX, 4",
        "MOV EAX, 0",
        "loop_top:",
        "ADD EAX, ECX",
        "LOOP loop_top",
        "PUSH EAX",
        "POP EBX",
        "HLT"
    });

    int steps = 0;
    while (cpu.step_program() && steps < 50) {
        ++steps;
    }
    // 4 + 3 + 2 + 1 = 10
    assert(cpu.get_register("EAX") == 10);
    assert(cpu.get_register("EBX") == 10);
    assert(cpu.get_register("ECX") == 0);
    assert(cpu.state().halted);
}

void test_undo_redo_and_breakpoints() {
    X86Engine cpu;
    cpu.set_register("ECX", 100);
    assert(cpu.get_register("ECX") == 100);
    assert(cpu.can_undo());
    assert(cpu.undo());
    assert(cpu.get_register("ECX") == 0);
    assert(cpu.can_redo());
    assert(cpu.redo());
    assert(cpu.get_register("ECX") == 100);

    cpu.add_breakpoint(2);
    assert(cpu.has_breakpoint(2));
    cpu.remove_breakpoint(2);
    assert(!cpu.has_breakpoint(2));
}

void test_lexer() {
    auto spans = assembly::tokenize_x86_assembly("start: MOV EAX, [EBX + 0x10] ; load");
    assert(!spans.empty());
    assert(spans[0].type == TokenType::LABEL);
    assert(spans[1].type == TokenType::MNEMONIC);
    assert(spans[2].type == TokenType::REGISTER);
    assert(spans[3].type == TokenType::BRACKET);
    assert(spans[4].type == TokenType::REGISTER);
    assert(spans[5].type == TokenType::NUMBER);
    assert(spans[6].type == TokenType::BRACKET);
    assert(spans[7].type == TokenType::COMMENT);
}

void test_arm_engine() {
    assembly::ArmEngine arm;
    arm.load_program({
        "MOV R0, #0",
        "MOV R1, #3",
        "loop:",
        "ADD R0, R0, R1",
        "SUBS R1, R1, #1",
        "BNE loop",
        "STR R0, [100]",
        "LDR R2, [100]",
        "HLT"
    });
    int steps = 0;
    while (arm.step_program() && steps < 50) ++steps;
    assert(arm.get_register("R0") == 6); // 3 + 2 + 1
    assert(arm.get_register("R1") == 0);
    assert(arm.get_register("R2") == 6);
    assert(arm.state().flag_z());
    assert(arm.state().halted);
}

void test_os_and_gpu_engines() {
    assembly::OsDevEngine os;
    os.load_program({"ORG 0x7C00", "CLI", "MOV CR0, 1", "MOV AX, 65", "INT 0x10", "HLT"});
    while (os.step_program()) {}
    assert(!os.state().interrupts_enabled);
    assert(os.state().cr0_protected_bit);
    assert(!os.state().real_mode);
    assert(os.state().halted);

    assembly::GpuDevEngine gpu;
    gpu.load_program({"MOV V0, TID", "MOV V1, 2", "VADD V2, V0, 10", "VDRAW", "HLT"});
    while (gpu.step_program()) {}
    assert(gpu.state().lanes[3].v[2] == 13); // TID(3) + 10
    assert(gpu.state().active_output);
    assert(gpu.state().halted);
}

void test_cpp_linter_and_grader() {
    auto diags = assembly::analyze_assembly("MOV [100], [104]\nJMP missing", assembly::Architecture::X86);
    assert(diags.size() == 2);
    assert(diags[0].is_error);
    assert(!diags[1].is_error);

    assembly::ChallengeSpec spec;
    spec.arch = assembly::Architecture::X86;
    spec.expected_regs["EAX"] = 15;
    spec.expected_flags["ZF"] = false;
    auto pass = assembly::grade_challenge({"MOV EAX, 10", "ADD EAX, 5", "HLT"}, spec);
    assert(pass.passed);

    auto fail = assembly::grade_challenge({"MOV EAX, 9", "HLT"}, spec);
    assert(!fail.passed);
}

int main() {
    test_subregister_aliasing();
    test_eflags_and_arithmetic();
    test_program_loop_and_stack();
    test_undo_redo_and_breakpoints();
    test_lexer();
    test_arm_engine();
    test_os_and_gpu_engines();
    test_cpp_linter_and_grader();
    std::cout << "All C++20 assembly_core tests passed!" << std::endl;
    return 0;
}
