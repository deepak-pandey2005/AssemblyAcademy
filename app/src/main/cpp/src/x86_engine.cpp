#include "assembly/x86_engine.hpp"

#include <algorithm>
#include <cctype>
#include <sstream>

namespace assembly {

namespace {

constexpr uint8_t parity_even_byte(uint8_t v) {
    v ^= v >> 4;
    v ^= v >> 2;
    v ^= v >> 1;
    return (v & 1u) == 0;
}

} // namespace

X86Engine::X86Engine() {
    reset();
}

void X86Engine::reset() {
    state_ = X86State{};
    undo_stack_.clear();
    redo_stack_.clear();
}

void X86Engine::push_undo() {
    if (undo_stack_.size() >= MAX_HISTORY) {
        undo_stack_.erase(undo_stack_.begin());
    }
    undo_stack_.push_back(state_);
    redo_stack_.clear();
}

bool X86Engine::undo() {
    if (undo_stack_.empty()) return false;
    redo_stack_.push_back(state_);
    state_ = undo_stack_.back();
    undo_stack_.pop_back();
    return true;
}

bool X86Engine::redo() {
    if (redo_stack_.empty()) return false;
    undo_stack_.push_back(state_);
    state_ = redo_stack_.back();
    redo_stack_.pop_back();
    return true;
}

std::string X86Engine::trim(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) {
        ++start;
    }
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) {
        --end;
    }
    return s.substr(start, end - start);
}

std::string X86Engine::to_upper(const std::string& s) {
    std::string out = s;
    for (char& ch : out) {
        ch = static_cast<char>(std::toupper(static_cast<unsigned char>(ch)));
    }
    return out;
}

std::string X86Engine::strip_comment(const std::string& line) {
    bool in_quotes = false;
    char quote_char = 0;
    for (size_t i = 0; i < line.size(); ++i) {
        char c = line[i];
        if (in_quotes) {
            if (c == quote_char) in_quotes = false;
            continue;
        }
        if (c == '\'' || c == '"') {
            in_quotes = true;
            quote_char = c;
            continue;
        }
        if (c == ';' || c == '#') {
            return trim(line.substr(0, i));
        }
        if (c == '/' && i + 1 < line.size() && line[i + 1] == '/') {
            return trim(line.substr(0, i));
        }
    }
    return trim(line);
}

bool X86Engine::parse_int_literal(const std::string& text, int32_t& out) {
    std::string s = trim(text);
    if (s.empty()) return false;
    if (s[0] == '#' || s[0] == '=') {
        s = trim(s.substr(1));
    }
    if (s.empty()) return false;

    try {
        size_t idx = 0;
        long long val = 0;
        std::string upper = to_upper(s);
        if (upper.size() > 2 && upper.rfind("0X", 0) == 0) {
            val = std::stoll(upper.substr(2), &idx, 16);
            if (idx != upper.size() - 2) return false;
        } else if (upper.size() > 2 && upper.rfind("0B", 0) == 0) {
            val = std::stoll(upper.substr(2), &idx, 2);
            if (idx != upper.size() - 2) return false;
        } else if (upper.size() > 1 && upper.back() == 'H') {
            val = std::stoll(upper.substr(0, upper.size() - 1), &idx, 16);
            if (idx != upper.size() - 1) return false;
        } else {
            val = std::stoll(upper, &idx, 10);
            if (idx != upper.size()) return false;
        }
        out = static_cast<int32_t>(static_cast<uint32_t>(val));
        return true;
    } catch (...) {
        return false;
    }
}

int32_t X86Engine::get_register(const std::string& name) const {
    const std::string reg = to_upper(trim(name));
    if (reg == "EAX") return static_cast<int32_t>(state_.eax);
    if (reg == "EBX") return static_cast<int32_t>(state_.ebx);
    if (reg == "ECX") return static_cast<int32_t>(state_.ecx);
    if (reg == "EDX") return static_cast<int32_t>(state_.edx);
    if (reg == "ESI") return static_cast<int32_t>(state_.esi);
    if (reg == "EDI") return static_cast<int32_t>(state_.edi);
    if (reg == "EBP") return static_cast<int32_t>(state_.ebp);
    if (reg == "ESP") return static_cast<int32_t>(state_.esp);
    if (reg == "EIP") return static_cast<int32_t>(state_.eip);
    if (reg == "EFLAGS") return static_cast<int32_t>(state_.eflags);

    if (reg == "AX") return state_.ax();
    if (reg == "BX") return state_.bx();
    if (reg == "CX") return state_.cx();
    if (reg == "DX") return state_.dx();
    if (reg == "SI") return state_.si();
    if (reg == "DI") return state_.di();
    if (reg == "BP") return state_.bp();
    if (reg == "SP") return state_.sp();

    if (reg == "AL") return state_.al();
    if (reg == "AH") return state_.ah();
    if (reg == "BL") return state_.bl();
    if (reg == "BH") return state_.bh();
    if (reg == "CL") return state_.cl();
    if (reg == "CH") return state_.ch();
    if (reg == "DL") return state_.dl();
    if (reg == "DH") return state_.dh();

    if (reg == "CS") return state_.cs;
    if (reg == "DS") return state_.ds;
    if (reg == "SS") return state_.ss;
    if (reg == "ES") return state_.es;
    if (reg == "FS") return state_.fs;
    if (reg == "GS") return state_.gs;
    if (reg == "CR0") return static_cast<int32_t>(state_.cr0);
    if (reg == "CR3") return static_cast<int32_t>(state_.cr3);
    return 0;
}

bool X86Engine::set_register(const std::string& name, int32_t value, const std::string& reason) {
    const std::string reg = to_upper(trim(name));
    const uint32_t uval = static_cast<uint32_t>(value);

    auto apply_16 = [uval](uint32_t& target) {
        target = (target & 0xFFFF0000u) | (uval & 0xFFFFu);
    };
    auto apply_low8 = [uval](uint32_t& target) {
        target = (target & 0xFFFFFF00u) | (uval & 0xFFu);
    };
    auto apply_high8 = [uval](uint32_t& target) {
        target = (target & 0xFFFF00FFu) | ((uval & 0xFFu) << 8);
    };

    push_undo();
    bool matched = true;

    if (reg == "EAX") state_.eax = uval;
    else if (reg == "EBX") state_.ebx = uval;
    else if (reg == "ECX") state_.ecx = uval;
    else if (reg == "EDX") state_.edx = uval;
    else if (reg == "ESI") state_.esi = uval;
    else if (reg == "EDI") state_.edi = uval;
    else if (reg == "EBP") state_.ebp = uval;
    else if (reg == "ESP") state_.esp = uval;
    else if (reg == "EIP") state_.eip = uval;
    else if (reg == "EFLAGS") state_.eflags = uval | eflags_bit::RESERVED1;
    else if (reg == "AX") apply_16(state_.eax);
    else if (reg == "BX") apply_16(state_.ebx);
    else if (reg == "CX") apply_16(state_.ecx);
    else if (reg == "DX") apply_16(state_.edx);
    else if (reg == "SI") apply_16(state_.esi);
    else if (reg == "DI") apply_16(state_.edi);
    else if (reg == "BP") apply_16(state_.ebp);
    else if (reg == "SP") apply_16(state_.esp);
    else if (reg == "AL") apply_low8(state_.eax);
    else if (reg == "BL") apply_low8(state_.ebx);
    else if (reg == "CL") apply_low8(state_.ecx);
    else if (reg == "DL") apply_low8(state_.edx);
    else if (reg == "AH") apply_high8(state_.eax);
    else if (reg == "BH") apply_high8(state_.ebx);
    else if (reg == "CH") apply_high8(state_.ecx);
    else if (reg == "DH") apply_high8(state_.edx);
    else if (reg == "CR0") state_.cr0 = uval;
    else if (reg == "CR3") state_.cr3 = uval;
    else matched = false;

    if (!matched) {
        undo_stack_.pop_back();
        return false;
    }

    state_.last_modified_register = reg;
    state_.last_action = reason.empty() ? ("Set " + reg) : reason;
    ++state_.cycle_count;
    return true;
}

bool X86Engine::toggle_register_bit(const std::string& name, int bit_index) {
    if (bit_index < 0 || bit_index >= 32) return false;
    int32_t current = get_register(name);
    int32_t updated = static_cast<int32_t>(static_cast<uint32_t>(current) ^ (1u << bit_index));
    return set_register(name, updated, "Toggled bit " + std::to_string(bit_index) + " of " + to_upper(trim(name)));
}

int32_t X86Engine::read_memory(int32_t address) const {
    auto it = state_.memory.find(address);
    return it != state_.memory.end() ? it->second : 0;
}

void X86Engine::write_memory(int32_t address, int32_t value) {
    state_.memory[address] = value;
    state_.modified_memory_addresses.insert(address);
}

void X86Engine::update_logic_flags(uint32_t result) {
    state_.eflags &= ~(eflags_bit::CF | eflags_bit::OF | eflags_bit::ZF | eflags_bit::SF | eflags_bit::PF);
    state_.eflags |= eflags_bit::RESERVED1;
    if (result == 0) state_.eflags |= eflags_bit::ZF;
    if ((result & 0x80000000u) != 0) state_.eflags |= eflags_bit::SF;
    if (parity_even_byte(static_cast<uint8_t>(result & 0xFFu))) state_.eflags |= eflags_bit::PF;
}

void X86Engine::update_add_flags(uint32_t a, uint32_t b, uint64_t sum, bool update_cf) {
    uint32_t res = static_cast<uint32_t>(sum & 0xFFFFFFFFu);
    uint32_t mask = eflags_bit::PF | eflags_bit::AF | eflags_bit::ZF | eflags_bit::SF | eflags_bit::OF;
    if (update_cf) mask |= eflags_bit::CF;
    state_.eflags &= ~mask;
    state_.eflags |= eflags_bit::RESERVED1;

    if (update_cf && (sum >> 32) != 0) state_.eflags |= eflags_bit::CF;
    if (res == 0) state_.eflags |= eflags_bit::ZF;
    if ((res & 0x80000000u) != 0) state_.eflags |= eflags_bit::SF;
    if (parity_even_byte(static_cast<uint8_t>(res & 0xFFu))) state_.eflags |= eflags_bit::PF;
    if (((a ^ b ^ res) & 0x10u) != 0) state_.eflags |= eflags_bit::AF;
    // Signed overflow: same sign inputs produced opposite sign output
    if (((~(a ^ b) & (a ^ res)) & 0x80000000u) != 0) state_.eflags |= eflags_bit::OF;
}

void X86Engine::update_sub_flags(uint32_t a, uint32_t b, uint32_t diff, bool update_cf) {
    uint32_t mask = eflags_bit::PF | eflags_bit::AF | eflags_bit::ZF | eflags_bit::SF | eflags_bit::OF;
    if (update_cf) mask |= eflags_bit::CF;
    state_.eflags &= ~mask;
    state_.eflags |= eflags_bit::RESERVED1;

    if (update_cf && a < b) state_.eflags |= eflags_bit::CF;
    if (diff == 0) state_.eflags |= eflags_bit::ZF;
    if ((diff & 0x80000000u) != 0) state_.eflags |= eflags_bit::SF;
    if (parity_even_byte(static_cast<uint8_t>(diff & 0xFFu))) state_.eflags |= eflags_bit::PF;
    if (((a ^ b ^ diff) & 0x10u) != 0) state_.eflags |= eflags_bit::AF;
    // Signed overflow: different sign inputs and result sign differs from minuend
    if ((((a ^ b) & (a ^ diff)) & 0x80000000u) != 0) state_.eflags |= eflags_bit::OF;
}

bool X86Engine::is_memory_operand(const std::string& operand) const {
    return operand.find('[') != std::string::npos && operand.find(']') != std::string::npos;
}

int32_t X86Engine::resolve_effective_address(const std::string& expr) const {
    auto l = expr.find('[');
    auto r = expr.find(']');
    std::string inner = (l != std::string::npos && r != std::string::npos && r > l)
        ? expr.substr(l + 1, r - l - 1)
        : expr;

    // Normalize '-' to '+-' so we can split on '+'
    std::string normalized;
    for (size_t i = 0; i < inner.size(); ++i) {
        if (inner[i] == '-' && i > 0) {
            normalized += "+-";
        } else if (!std::isspace(static_cast<unsigned char>(inner[i]))) {
            normalized += inner[i];
        }
    }

    int64_t total = 0;
    std::stringstream ss(normalized);
    std::string term;
    while (std::getline(ss, term, '+')) {
        if (term.empty()) continue;
        bool neg = false;
        if (term[0] == '-') {
            neg = true;
            term = term.substr(1);
        }
        int64_t term_val = 0;
        auto star = term.find('*');
        if (star != std::string::npos) {
            std::string lhs = term.substr(0, star);
            std::string rhs = term.substr(star + 1);
            int32_t lval = 0, rval = 0;
            if (!parse_int_literal(lhs, lval)) lval = get_register(lhs);
            if (!parse_int_literal(rhs, rval)) rval = get_register(rhs);
            term_val = static_cast<int64_t>(lval) * static_cast<int64_t>(rval);
        } else {
            int32_t lit = 0;
            if (parse_int_literal(term, lit)) {
                term_val = lit;
            } else {
                term_val = get_register(term);
            }
        }
        total += neg ? -term_val : term_val;
    }
    return static_cast<int32_t>(total);
}

int32_t X86Engine::resolve_operand_value(const std::string& operand) const {
    std::string op = trim(operand);
    if (is_memory_operand(op)) {
        return read_memory(resolve_effective_address(op));
    }
    int32_t lit = 0;
    if (parse_int_literal(op, lit)) {
        return lit;
    }
    return get_register(op);
}

bool X86Engine::write_operand(const std::string& operand, int32_t value, const std::string& reason) {
    std::string op = trim(operand);
    if (is_memory_operand(op)) {
        int32_t addr = resolve_effective_address(op);
        write_memory(addr, value);
        state_.last_action = reason;
        return true;
    }
    // Direct register write without double-pushing undo
    const std::string reg = to_upper(op);
    const uint32_t uval = static_cast<uint32_t>(value);
    auto apply_16 = [uval](uint32_t& target) { target = (target & 0xFFFF0000u) | (uval & 0xFFFFu); };
    auto apply_low8 = [uval](uint32_t& target) { target = (target & 0xFFFFFF00u) | (uval & 0xFFu); };
    auto apply_high8 = [uval](uint32_t& target) { target = (target & 0xFFFF00FFu) | ((uval & 0xFFu) << 8); };

    if (reg == "EAX") state_.eax = uval;
    else if (reg == "EBX") state_.ebx = uval;
    else if (reg == "ECX") state_.ecx = uval;
    else if (reg == "EDX") state_.edx = uval;
    else if (reg == "ESI") state_.esi = uval;
    else if (reg == "EDI") state_.edi = uval;
    else if (reg == "EBP") state_.ebp = uval;
    else if (reg == "ESP") state_.esp = uval;
    else if (reg == "AX") apply_16(state_.eax);
    else if (reg == "BX") apply_16(state_.ebx);
    else if (reg == "CX") apply_16(state_.ecx);
    else if (reg == "DX") apply_16(state_.edx);
    else if (reg == "AL") apply_low8(state_.eax);
    else if (reg == "BL") apply_low8(state_.ebx);
    else if (reg == "CL") apply_low8(state_.ecx);
    else if (reg == "DL") apply_low8(state_.edx);
    else if (reg == "AH") apply_high8(state_.eax);
    else if (reg == "BH") apply_high8(state_.ebx);
    else if (reg == "CH") apply_high8(state_.ecx);
    else if (reg == "DH") apply_high8(state_.edx);
    else return false;

    state_.last_modified_register = reg;
    state_.last_action = reason;
    return true;
}

int32_t X86Engine::resolve_jump_target(const std::string& target) const {
    std::string key = to_upper(trim(target));
    auto it = labels_.find(key);
    if (it != labels_.end()) {
        return it->second;
    }
    int32_t line_num = 0;
    if (parse_int_literal(key, line_num)) {
        return line_num;
    }
    return -1;
}

bool X86Engine::execute_instruction(const std::string& raw_line) {
    std::string clean = strip_comment(raw_line);
    if (clean.empty()) {
        ++state_.eip;
        return true;
    }

    // Label definition only (e.g., "loop_start:")
    if (clean.back() == ':') {
        state_.last_action = "Label " + clean;
        ++state_.eip;
        return true;
    }

    // Strip inline label prefix if present (e.g., "start: MOV EAX, 1")
    auto colon = clean.find(':');
    if (colon != std::string::npos && clean.find('[') > colon) {
        clean = trim(clean.substr(colon + 1));
        if (clean.empty()) return true;
    }

    size_t sp = clean.find_first_of(" \t");
    std::string opcode = to_upper(sp == std::string::npos ? clean : clean.substr(0, sp));
    std::vector<std::string> operands;
    if (sp != std::string::npos) {
        std::string rest = trim(clean.substr(sp + 1));
        std::stringstream ss(rest);
        std::string item;
        while (std::getline(ss, item, ',')) {
            std::string t = trim(item);
            if (!t.empty()) operands.push_back(t);
        }
    }

    push_undo();
    state_.modified_memory_addresses.clear();
    bool jumped = false;

    if (opcode == "NOP") {
        state_.last_action = "NOP: No operation";
    } else if (opcode == "HLT") {
        state_.halted = true;
        state_.last_action = "HLT: CPU halted";
    } else if (opcode == "MOV" && operands.size() >= 2) {
        if (is_memory_operand(operands[0]) && is_memory_operand(operands[1])) {
            undo_stack_.pop_back();
            state_.last_action = "ILLEGAL: Memory-to-Memory MOV prohibited in x86";
            return false;
        }
        int32_t val = resolve_operand_value(operands[1]);
        write_operand(operands[0], val, "MOV " + operands[0] + ", " + operands[1]);
    } else if (opcode == "LEA" && operands.size() >= 2) {
        int32_t addr = resolve_effective_address(operands[1]);
        write_operand(operands[0], addr, "LEA " + operands[0] + ", " + operands[1]);
    } else if (opcode == "XCHG" && operands.size() >= 2) {
        int32_t v1 = resolve_operand_value(operands[0]);
        int32_t v2 = resolve_operand_value(operands[1]);
        write_operand(operands[0], v2, "XCHG " + operands[0] + ", " + operands[1]);
        write_operand(operands[1], v1, "XCHG " + operands[0] + ", " + operands[1]);
    } else if (opcode == "ADD" && operands.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t b = static_cast<uint32_t>(resolve_operand_value(operands[1]));
        uint64_t sum = static_cast<uint64_t>(a) + static_cast<uint64_t>(b);
        write_operand(operands[0], static_cast<int32_t>(sum & 0xFFFFFFFFu), "ADD " + operands[0] + ", " + operands[1]);
        update_add_flags(a, b, sum, true);
    } else if (opcode == "SUB" && operands.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t b = static_cast<uint32_t>(resolve_operand_value(operands[1]));
        uint32_t diff = a - b;
        write_operand(operands[0], static_cast<int32_t>(diff), "SUB " + operands[0] + ", " + operands[1]);
        update_sub_flags(a, b, diff, true);
    } else if (opcode == "CMP" && operands.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t b = static_cast<uint32_t>(resolve_operand_value(operands[1]));
        uint32_t diff = a - b;
        update_sub_flags(a, b, diff, true);
        state_.last_action = "CMP " + operands[0] + ", " + operands[1];
    } else if (opcode == "INC" && !operands.empty()) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint64_t sum = static_cast<uint64_t>(a) + 1ULL;
        write_operand(operands[0], static_cast<int32_t>(sum & 0xFFFFFFFFu), "INC " + operands[0]);
        update_add_flags(a, 1u, sum, false); // INC preserves CF in x86
    } else if (opcode == "DEC" && !operands.empty()) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t diff = a - 1u;
        write_operand(operands[0], static_cast<int32_t>(diff), "DEC " + operands[0]);
        update_sub_flags(a, 1u, diff, false); // DEC preserves CF in x86
    } else if (opcode == "NEG" && !operands.empty()) {
        uint32_t a = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t diff = 0u - a;
        write_operand(operands[0], static_cast<int32_t>(diff), "NEG " + operands[0]);
        update_sub_flags(0u, a, diff, true);
        if (a == 0) state_.eflags &= ~eflags_bit::CF;
        else state_.eflags |= eflags_bit::CF;
    } else if (opcode == "AND" && operands.size() >= 2) {
        uint32_t res = static_cast<uint32_t>(resolve_operand_value(operands[0])) &
                       static_cast<uint32_t>(resolve_operand_value(operands[1]));
        write_operand(operands[0], static_cast<int32_t>(res), "AND " + operands[0] + ", " + operands[1]);
        update_logic_flags(res);
    } else if (opcode == "OR" && operands.size() >= 2) {
        uint32_t res = static_cast<uint32_t>(resolve_operand_value(operands[0])) |
                       static_cast<uint32_t>(resolve_operand_value(operands[1]));
        write_operand(operands[0], static_cast<int32_t>(res), "OR " + operands[0] + ", " + operands[1]);
        update_logic_flags(res);
    } else if (opcode == "XOR" && operands.size() >= 2) {
        uint32_t res = static_cast<uint32_t>(resolve_operand_value(operands[0])) ^
                       static_cast<uint32_t>(resolve_operand_value(operands[1]));
        write_operand(operands[0], static_cast<int32_t>(res), "XOR " + operands[0] + ", " + operands[1]);
        update_logic_flags(res);
    } else if (opcode == "TEST" && operands.size() >= 2) {
        uint32_t res = static_cast<uint32_t>(resolve_operand_value(operands[0])) &
                       static_cast<uint32_t>(resolve_operand_value(operands[1]));
        update_logic_flags(res);
        state_.last_action = "TEST " + operands[0] + ", " + operands[1];
    } else if (opcode == "NOT" && !operands.empty()) {
        uint32_t res = ~static_cast<uint32_t>(resolve_operand_value(operands[0]));
        write_operand(operands[0], static_cast<int32_t>(res), "NOT " + operands[0]);
    } else if ((opcode == "SHL" || opcode == "SAL") && operands.size() >= 2) {
        uint32_t val = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t cnt = static_cast<uint32_t>(resolve_operand_value(operands[1])) & 0x1Fu;
        uint32_t res = val << cnt;
        write_operand(operands[0], static_cast<int32_t>(res), opcode + " " + operands[0] + ", " + operands[1]);
        update_logic_flags(res);
        if (cnt > 0 && ((val >> (32 - cnt)) & 1u) != 0) state_.eflags |= eflags_bit::CF;
    } else if (opcode == "SHR" && operands.size() >= 2) {
        uint32_t val = static_cast<uint32_t>(resolve_operand_value(operands[0]));
        uint32_t cnt = static_cast<uint32_t>(resolve_operand_value(operands[1])) & 0x1Fu;
        uint32_t res = val >> cnt;
        write_operand(operands[0], static_cast<int32_t>(res), "SHR " + operands[0] + ", " + operands[1]);
        update_logic_flags(res);
        if (cnt > 0 && ((val >> (cnt - 1)) & 1u) != 0) state_.eflags |= eflags_bit::CF;
    } else if (opcode == "SAR" && operands.size() >= 2) {
        int32_t val = resolve_operand_value(operands[0]);
        uint32_t cnt = static_cast<uint32_t>(resolve_operand_value(operands[1])) & 0x1Fu;
        int32_t res = val >> cnt;
        write_operand(operands[0], res, "SAR " + operands[0] + ", " + operands[1]);
        update_logic_flags(static_cast<uint32_t>(res));
    } else if (opcode == "PUSH" && !operands.empty()) {
        int32_t val = resolve_operand_value(operands[0]);
        state_.esp -= 4;
        write_memory(static_cast<int32_t>(state_.esp), val);
        state_.last_modified_register = "ESP";
        state_.last_action = "PUSH " + operands[0];
    } else if (opcode == "POP" && !operands.empty()) {
        int32_t val = read_memory(static_cast<int32_t>(state_.esp));
        state_.esp += 4;
        write_operand(operands[0], val, "POP " + operands[0]);
    } else if (opcode == "JMP" && !operands.empty()) {
        int32_t target = resolve_jump_target(operands[0]);
        if (target >= 0) {
            state_.eip = static_cast<uint32_t>(target);
            jumped = true;
        }
        state_.last_action = "JMP " + operands[0];
    } else if ((opcode == "JE" || opcode == "JZ") && !operands.empty()) {
        if (state_.zf()) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if ((opcode == "JNE" || opcode == "JNZ") && !operands.empty()) {
        if (!state_.zf()) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if ((opcode == "JG" || opcode == "JNLE") && !operands.empty()) {
        if (!state_.zf() && (state_.sf() == state_.of())) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if ((opcode == "JGE" || opcode == "JNL") && !operands.empty()) {
        if (state_.sf() == state_.of()) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if ((opcode == "JL" || opcode == "JNGE") && !operands.empty()) {
        if (state_.sf() != state_.of()) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if ((opcode == "JLE" || opcode == "JNG") && !operands.empty()) {
        if (state_.zf() || (state_.sf() != state_.of())) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_action = opcode + " " + operands[0];
    } else if (opcode == "LOOP" && !operands.empty()) {
        --state_.ecx;
        if (state_.ecx != 0) {
            int32_t target = resolve_jump_target(operands[0]);
            if (target >= 0) { state_.eip = static_cast<uint32_t>(target); jumped = true; }
        }
        state_.last_modified_register = "ECX";
        state_.last_action = "LOOP " + operands[0];
    } else if (opcode == "CALL" && !operands.empty()) {
        int32_t target = resolve_jump_target(operands[0]);
        if (target >= 0) {
            state_.esp -= 4;
            write_memory(static_cast<int32_t>(state_.esp), static_cast<int32_t>(state_.eip + 1));
            state_.eip = static_cast<uint32_t>(target);
            jumped = true;
        }
        state_.last_action = "CALL " + operands[0];
    } else if (opcode == "RET") {
        int32_t ret_ip = read_memory(static_cast<int32_t>(state_.esp));
        state_.esp += 4;
        state_.eip = static_cast<uint32_t>(ret_ip);
        jumped = true;
        state_.last_action = "RET";
    } else if (opcode == "INT" && !operands.empty()) {
        int32_t vec = 0;
        parse_int_literal(operands[0], vec);
        if (vec == 0x80) {
            if (state_.eax == 1) {
                state_.halted = true;
                state_.stdout_lines.push_back("sys_exit(" + std::to_string(static_cast<int32_t>(state_.ebx)) + ")");
                state_.last_action = "INT 0x80: sys_exit";
            } else if (state_.eax == 4) {
                int32_t addr = static_cast<int32_t>(state_.ecx);
                int32_t val = read_memory(addr);
                state_.stdout_lines.push_back("sys_write[fd=" + std::to_string(static_cast<int32_t>(state_.ebx)) +
                                              "]: " + std::to_string(val));
                state_.last_action = "INT 0x80: sys_write";
            } else {
                state_.stdout_lines.push_back("INT 0x80 syscall EAX=" + std::to_string(static_cast<int32_t>(state_.eax)));
                state_.last_action = "INT 0x80";
            }
        } else {
            state_.stdout_lines.push_back("INT " + operands[0]);
            state_.last_action = "INT " + operands[0];
        }
    } else {
        undo_stack_.pop_back();
        state_.last_action = "Unknown or invalid instruction: " + opcode;
        return false;
    }

    if (!jumped) {
        ++state_.eip;
    }
    ++state_.cycle_count;
    return true;
}

void X86Engine::load_program(const std::vector<std::string>& lines) {
    program_lines_ = lines;
    labels_.clear();
    state_.eip = 0;
    state_.halted = false;

    for (size_t i = 0; i < lines.size(); ++i) {
        std::string clean = strip_comment(lines[i]);
        auto colon = clean.find(':');
        if (colon != std::string::npos) {
            std::string label = to_upper(trim(clean.substr(0, colon)));
            if (!label.empty()) {
                labels_[label] = static_cast<int32_t>(i);
            }
        }
    }
}

bool X86Engine::step_program() {
    if (state_.halted) return false;
    if (state_.eip >= program_lines_.size()) {
        state_.halted = true;
        return false;
    }
    return execute_instruction(program_lines_[state_.eip]);
}

bool X86Engine::is_at_breakpoint() const {
    return breakpoints_.count(static_cast<int32_t>(state_.eip)) > 0;
}

void X86Engine::add_breakpoint(int32_t line_index) {
    breakpoints_.insert(line_index);
}

void X86Engine::remove_breakpoint(int32_t line_index) {
    breakpoints_.erase(line_index);
}

void X86Engine::clear_breakpoints() {
    breakpoints_.clear();
}

bool X86Engine::has_breakpoint(int32_t line_index) const {
    return breakpoints_.count(line_index) > 0;
}

} // namespace assembly
