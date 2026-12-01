#pragma once

#include "assembly/types.hpp"
#include <string>
#include <vector>

namespace assembly {

/**
 * Fast C++20 Intel-syntax x86 Assembly Lexer.
 * Produces non-overlapping TokenSpan records for syntax highlighting.
 */
std::vector<TokenSpan> tokenize_x86_assembly(const std::string& source);

} // namespace assembly
