#pragma once

#include "assembly/types.hpp"
#include <string>
#include <vector>

namespace assembly {

struct LintDiagnostic {
    int32_t line_index = 0;
    std::string message;
    bool is_error = true;
};

std::vector<LintDiagnostic> analyze_assembly(const std::string& source, Architecture arch);

} // namespace assembly
