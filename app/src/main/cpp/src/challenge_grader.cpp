#include "assembly/challenge_grader.hpp"
#include "assembly/arm_engine.hpp"
#include "assembly/x86_engine.hpp"

namespace assembly {

GradeResult grade_challenge(const std::vector<std::string>& program_lines, const ChallengeSpec& spec) {
    GradeResult result;

    if (spec.arch == Architecture::X86) {
        X86Engine cpu;
        for (const auto& [reg, val] : spec.initial_regs) {
            cpu.set_register(reg, val, "Challenge initial state");
        }
        cpu.load_program(program_lines);

        int32_t steps = 0;
        while (steps < spec.max_steps && cpu.step_program()) {
            ++steps;
        }
        result.steps_executed = steps;

        for (const auto& [reg, expected] : spec.expected_regs) {
            int32_t actual = cpu.get_register(reg);
            if (actual != expected) {
                result.passed = false;
                result.feedback = "Expected " + reg + " = " + std::to_string(expected) +
                                  ", but got " + std::to_string(actual) + ".";
                return result;
            }
        }

        for (const auto& [flag, expected] : spec.expected_flags) {
            bool actual = false;
            if (flag == "ZF") actual = cpu.state().zf();
            else if (flag == "CF") actual = cpu.state().cf();
            else if (flag == "SF") actual = cpu.state().sf();
            else if (flag == "OF") actual = cpu.state().of();
            if (actual != expected) {
                result.passed = false;
                result.feedback = "Expected flag " + flag + " = " + (expected ? "true" : "false") +
                                  ", but got " + (actual ? "true" : "false") + ".";
                return result;
            }
        }

        for (const auto& [addr, expected] : spec.expected_memory) {
            int32_t actual = cpu.read_memory(addr);
            if (actual != expected) {
                result.passed = false;
                result.feedback = "Expected memory[" + std::to_string(addr) + "] = " +
                                  std::to_string(expected) + ", but got " + std::to_string(actual) + ".";
                return result;
            }
        }

        result.passed = true;
        result.feedback = "Challenge passed in " + std::to_string(steps) + " steps!";
        return result;
    }

    if (spec.arch == Architecture::ARM) {
        ArmEngine arm;
        for (const auto& [reg, val] : spec.initial_regs) {
            arm.set_register(reg, val);
        }
        arm.load_program(program_lines);

        int32_t steps = 0;
        while (steps < spec.max_steps && arm.step_program()) {
            ++steps;
        }
        result.steps_executed = steps;

        for (const auto& [reg, expected] : spec.expected_regs) {
            int32_t actual = arm.get_register(reg);
            if (actual != expected) {
                result.passed = false;
                result.feedback = "Expected " + reg + " = " + std::to_string(expected) +
                                  ", but got " + std::to_string(actual) + ".";
                return result;
            }
        }

        result.passed = true;
        result.feedback = "ARM challenge passed in " + std::to_string(steps) + " steps!";
        return result;
    }

    result.passed = false;
    result.feedback = "Challenge grading not supported for this architecture.";
    return result;
}

} // namespace assembly
