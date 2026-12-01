#pragma once

#include "assembly/types.hpp"
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace assembly {

struct ChallengeSpec {
    Architecture arch = Architecture::X86;
    std::unordered_map<std::string, int32_t> initial_regs;
    std::unordered_map<std::string, int32_t> expected_regs;
    std::unordered_map<std::string, bool> expected_flags;
    std::unordered_map<int32_t, int32_t> expected_memory;
    int32_t max_steps = 500;
};

struct GradeResult {
    bool passed = false;
    int32_t steps_executed = 0;
    std::string feedback;
};

GradeResult grade_challenge(const std::vector<std::string>& program_lines, const ChallengeSpec& spec);

} // namespace assembly
