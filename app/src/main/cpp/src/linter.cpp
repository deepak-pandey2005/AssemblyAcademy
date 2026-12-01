#include "assembly/linter.hpp"

#include <algorithm>
#include <cctype>
#include <sstream>
#include <unordered_set>

namespace assembly {

namespace {

std::string trim_ws(const std::string& s) {
    size_t a = 0;
    while (a < s.size() && std::isspace(static_cast<unsigned char>(s[a]))) ++a;
    size_t b = s.size();
    while (b > a && std::isspace(static_cast<unsigned char>(s[b - 1]))) --b;
    return s.substr(a, b - a);
}

std::string upper_ascii(const std::string& s) {
    std::string out = s;
    for (char& c : out) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    return out;
}

std::string strip_line_comment(const std::string& line) {
    bool in_quote = false;
    char quote_char = 0;
    for (size_t i = 0; i < line.size(); ++i) {
        char c = line[i];
        if (in_quote) {
            if (c == quote_char) in_quote = false;
        } else {
            if (c == '\'' || c == '"') {
                in_quote = true;
                quote_char = c;
            } else if (c == ';' || c == '#' || (c == '/' && i + 1 < line.size() && line[i + 1] == '/')) {
                return trim_ws(line.substr(0, i));
            }
        }
    }
    return trim_ws(line);
}

const std::unordered_set<std::string>& branch_opcodes() {
    static const std::unordered_set<std::string> set = {
        "JMP", "JE", "JZ", "JNE", "JNZ", "JG", "JNLE", "JGE", "JNL",
        "JL", "JNGE", "JLE", "JNG", "JA", "JB", "JC", "JNC", "JS", "JNS",
        "LOOP", "CALL", "B", "BEQ", "BNE", "BL", "BGT", "BGE", "BLT", "BLE"
    };
    return set;
}

bool is_numeric_target(const std::string& t) {
    if (t.empty()) return false;
    if (t[0] == '#' || (t.size() > 2 && t.rfind("0X", 0) == 0)) return true;
    return std::all_of(t.begin(), t.end(), [](unsigned char c) { return std::isdigit(c); });
}

} // namespace

std::vector<LintDiagnostic> analyze_assembly(const std::string& source, Architecture arch) {
    std::vector<LintDiagnostic> diagnostics;
    if (source.empty()) return diagnostics;

    std::vector<std::string> lines;
    std::stringstream ss(source);
    std::string line;
    while (std::getline(ss, line)) {
        lines.push_back(line);
    }

    // Pass 1: collect defined labels
    std::unordered_set<std::string> defined_labels;
    for (const auto& raw : lines) {
        std::string clean = strip_line_comment(raw);
        auto colon = clean.find(':');
        if (colon != std::string::npos && colon > 0) {
            auto bracket = clean.find('[');
            if (bracket == std::string::npos || colon < bracket) {
                std::string lbl = upper_ascii(trim_ws(clean.substr(0, colon)));
                if (!lbl.empty()) defined_labels.insert(lbl);
            }
        }
    }

    // Pass 2: validate each line
    for (size_t idx = 0; idx < lines.size(); ++idx) {
        std::string clean = strip_line_comment(lines[idx]);
        if (clean.empty() || clean.back() == ':') continue;

        auto open_cnt = std::count(clean.begin(), clean.end(), '[');
        auto close_cnt = std::count(clean.begin(), clean.end(), ']');
        if (open_cnt != close_cnt) {
            diagnostics.push_back({
                static_cast<int32_t>(idx),
                "Line " + std::to_string(idx + 1) + ": Mismatched '[' and ']' brackets.",
                true
            });
        }

        std::string stmt = clean;
        auto colon = clean.find(':');
        if (colon != std::string::npos && colon > 0) {
            auto bracket = clean.find('[');
            if (bracket == std::string::npos || colon < bracket) {
                stmt = trim_ws(clean.substr(colon + 1));
            }
        }
        if (stmt.empty()) continue;

        size_t sp = stmt.find_first_of(" \t");
        std::string opcode = upper_ascii(sp == std::string::npos ? stmt : stmt.substr(0, sp));
        std::vector<std::string> operands;
        if (sp != std::string::npos) {
            std::stringstream oss(stmt.substr(sp + 1));
            std::string item;
            while (std::getline(oss, item, ',')) {
                std::string t = trim_ws(item);
                if (!t.empty()) operands.push_back(t);
            }
        }

        if (arch == Architecture::X86 && opcode == "MOV" && operands.size() >= 2) {
            bool op0_mem = operands[0].find('[') != std::string::npos && operands[0].find(']') != std::string::npos;
            bool op1_mem = operands[1].find('[') != std::string::npos && operands[1].find(']') != std::string::npos;
            if (op0_mem && op1_mem) {
                diagnostics.push_back({
                    static_cast<int32_t>(idx),
                    "Line " + std::to_string(idx + 1) + ": x86 forbids memory-to-memory MOV. Use a register first.",
                    true
                });
            }
        }

        if (branch_opcodes().count(opcode) && !operands.empty()) {
            std::string target = upper_ascii(operands[0]);
            bool is_reg = (target == "LR" || target == "PC" || target == "EAX" ||
                           target == "EBX" || target == "ECX" || target == "EDX");
            if (!is_numeric_target(target) && !is_reg && !defined_labels.count(target)) {
                diagnostics.push_back({
                    static_cast<int32_t>(idx),
                    "Line " + std::to_string(idx + 1) + ": Undefined label '" + target + "'.",
                    false
                });
            }
        }
    }

    return diagnostics;
}

} // namespace assembly
