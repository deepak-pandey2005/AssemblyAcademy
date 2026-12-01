#include "assembly/arm_engine.hpp"

#include <cctype>
#include <sstream>

namespace assembly {

ArmEngine::ArmEngine() {
    reset();
}

void ArmEngine::reset() {
    state_ = ArmState{};
    state_.regs[13] = 1000; // SP
}

std::string ArmEngine::trim(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) ++start;
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) --end;
    return s.substr(start, end - start);
}

std::string ArmEngine::to_upper(const std::string& s) {
    std::string out = s;
    for (char& c : out) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    return out;
}

std::string ArmEngine::strip_comment(const std::string& line) {
    for (size_t i = 0; i < line.size(); ++i) {
        if (line[i] == '@' || line[i] == ';') {
            return trim(line.substr(0, i));
        }
        if (line[i] == '/' && i + 1 < line.size() && line[i + 1] == '/') {
            return trim(line.substr(0, i));
        }
    }
    return trim(line);
}

int ArmEngine::reg_index(const std::string& name) {
    std::string r = to_upper(trim(name));
    if (r == "SP") return 13;
    if (r == "LR") return 14;
    if (r == "PC") return 15;
    if (r.size() >= 2 && r[0] == 'R') {
        try {
            int idx = std::stoi(r.substr(1));
            if (idx >= 0 && idx <= 15) return idx;
        } catch (...) {
            return -1;
        }
    }
    return -1;
}

bool ArmEngine::parse_imm(const std::string& text, int32_t& out) {
    std::string s = trim(text);
    if (!s.empty() && (s[0] == '#' || s[0] == '=')) s = trim(s.substr(1));
    if (s.empty()) return false;
    try {
        size_t idx = 0;
        std::string u = to_upper(s);
        long long v = 0;
        if (u.size() > 2 && u.rfind("0X", 0) == 0) {
            v = std::stoll(u.substr(2), &idx, 16);
            if (idx != u.size() - 2) return false;
        } else {
            v = std::stoll(u, &idx, 10);
            if (idx != u.size()) return false;
        }
        out = static_cast<int32_t>(static_cast<uint32_t>(v));
        return true;
    } catch (...) {
        return false;
    }
}

int32_t ArmEngine::get_register(const std::string& name) const {
    int idx = reg_index(name);
    return (idx >= 0) ? state_.regs[idx] : 0;
}

bool ArmEngine::set_register(const std::string& name, int32_t value) {
    int idx = reg_index(name);
    if (idx < 0) return false;
    state_.regs[idx] = value;
    return true;
}

int32_t ArmEngine::resolve_operand(const std::string& op) const {
    int idx = reg_index(op);
    if (idx >= 0) return state_.regs[idx];
    int32_t imm = 0;
    if (parse_imm(op, imm)) return imm;
    return 0;
}

int32_t ArmEngine::resolve_branch_target(const std::string& label) const {
    auto it = labels_.find(to_upper(trim(label)));
    if (it != labels_.end()) return it->second;
    int32_t line = 0;
    if (parse_imm(label, line)) return line;
    return -1;
}

void ArmEngine::update_nz(int32_t result) {
    state_.cpsr &= ~((1u << 31) | (1u << 30));
    if (result < 0) state_.cpsr |= (1u << 31);
    if (result == 0) state_.cpsr |= (1u << 30);
}

void ArmEngine::update_add_flags(uint32_t a, uint32_t b, uint64_t sum) {
    uint32_t res = static_cast<uint32_t>(sum & 0xFFFFFFFFu);
    state_.cpsr = 0;
    if ((res & 0x80000000u) != 0) state_.cpsr |= (1u << 31);
    if (res == 0) state_.cpsr |= (1u << 30);
    if ((sum >> 32) != 0) state_.cpsr |= (1u << 29);
    if (((~(a ^ b) & (a ^ res)) & 0x80000000u) != 0) state_.cpsr |= (1u << 28);
}

void ArmEngine::update_sub_flags(uint32_t a, uint32_t b, uint32_t diff) {
    state_.cpsr = 0;
    if ((diff & 0x80000000u) != 0) state_.cpsr |= (1u << 31);
    if (diff == 0) state_.cpsr |= (1u << 30);
    if (a >= b) state_.cpsr |= (1u << 29); // ARM C flag is ~borrow
    if ((((a ^ b) & (a ^ diff)) & 0x80000000u) != 0) state_.cpsr |= (1u << 28);
}

void ArmEngine::load_program(const std::vector<std::string>& lines) {
    program_lines_ = lines;
    labels_.clear();
    state_.regs[15] = 0;
    state_.halted = false;
    for (size_t i = 0; i < lines.size(); ++i) {
        std::string clean = strip_comment(lines[i]);
        auto colon = clean.find(':');
        if (colon != std::string::npos) {
            std::string lbl = to_upper(trim(clean.substr(0, colon)));
            if (!lbl.empty()) labels_[lbl] = static_cast<int32_t>(i);
        }
    }
}

bool ArmEngine::step_program() {
    if (state_.halted) return false;
    int32_t pc = state_.regs[15];
    if (pc < 0 || static_cast<size_t>(pc) >= program_lines_.size()) {
        state_.halted = true;
        return false;
    }
    return execute_instruction(program_lines_[pc]);
}

bool ArmEngine::execute_instruction(const std::string& raw_line) {
    std::string clean = strip_comment(raw_line);
    if (clean.empty()) {
        ++state_.regs[15];
        return true;
    }
    if (clean.back() == ':') {
        ++state_.regs[15];
        return true;
    }

    size_t sp = clean.find_first_of(" \t");
    std::string op = to_upper(sp == std::string::npos ? clean : clean.substr(0, sp));
    std::vector<std::string> args;
    if (sp != std::string::npos) {
        std::stringstream ss(trim(clean.substr(sp + 1)));
        std::string item;
        while (std::getline(ss, item, ',')) {
            std::string t = trim(item);
            if (!t.empty()) args.push_back(t);
        }
    }

    bool branched = false;
    if (op == "NOP") {
        state_.last_action = "NOP";
    } else if (op == "HLT" || op == "SWI") {
        state_.halted = true;
        state_.last_action = op + ": Halted";
    } else if (op == "MOV" && args.size() >= 2) {
        int32_t v = resolve_operand(args[1]);
        set_register(args[0], v);
        state_.last_action = "MOV " + args[0] + ", " + args[1];
    } else if ((op == "ADD" || op == "ADDS") && args.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(args.size() >= 3 ? resolve_operand(args[1]) : get_register(args[0]));
        uint32_t b = static_cast<uint32_t>(args.size() >= 3 ? resolve_operand(args[2]) : resolve_operand(args[1]));
        uint64_t sum = static_cast<uint64_t>(a) + static_cast<uint64_t>(b);
        set_register(args[0], static_cast<int32_t>(sum & 0xFFFFFFFFu));
        if (op == "ADDS") update_add_flags(a, b, sum);
        state_.last_action = op + " " + args[0];
    } else if ((op == "SUB" || op == "SUBS") && args.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(args.size() >= 3 ? resolve_operand(args[1]) : get_register(args[0]));
        uint32_t b = static_cast<uint32_t>(args.size() >= 3 ? resolve_operand(args[2]) : resolve_operand(args[1]));
        uint32_t diff = a - b;
        set_register(args[0], static_cast<int32_t>(diff));
        if (op == "SUBS") update_sub_flags(a, b, diff);
        state_.last_action = op + " " + args[0];
    } else if (op == "MUL" && args.size() >= 3) {
        int32_t res = resolve_operand(args[1]) * resolve_operand(args[2]);
        set_register(args[0], res);
        state_.last_action = "MUL " + args[0];
    } else if (op == "CMP" && args.size() >= 2) {
        uint32_t a = static_cast<uint32_t>(resolve_operand(args[0]));
        uint32_t b = static_cast<uint32_t>(resolve_operand(args[1]));
        update_sub_flags(a, b, a - b);
        state_.last_action = "CMP " + args[0] + ", " + args[1];
    } else if (op == "LDR" && args.size() >= 2) {
        std::string addr_expr = args[1];
        for (char& c : addr_expr) { if (c == '[' || c == ']') c = ' '; }
        int32_t addr = resolve_operand(addr_expr);
        auto it = state_.memory.find(addr);
        set_register(args[0], it != state_.memory.end() ? it->second : 0);
        state_.last_action = "LDR " + args[0];
    } else if (op == "STR" && args.size() >= 2) {
        std::string addr_expr = args[1];
        for (char& c : addr_expr) { if (c == '[' || c == ']') c = ' '; }
        int32_t addr = resolve_operand(addr_expr);
        state_.memory[addr] = resolve_operand(args[0]);
        state_.last_action = "STR " + args[0];
    } else if (op == "B" && !args.empty()) {
        int32_t t = resolve_branch_target(args[0]);
        if (t >= 0) { state_.regs[15] = t; branched = true; }
    } else if (op == "BEQ" && !args.empty()) {
        if (state_.flag_z()) {
            int32_t t = resolve_branch_target(args[0]);
            if (t >= 0) { state_.regs[15] = t; branched = true; }
        }
    } else if (op == "BNE" && !args.empty()) {
        if (!state_.flag_z()) {
            int32_t t = resolve_branch_target(args[0]);
            if (t >= 0) { state_.regs[15] = t; branched = true; }
        }
    } else if (op == "BL" && !args.empty()) {
        int32_t t = resolve_branch_target(args[0]);
        if (t >= 0) {
            state_.regs[14] = state_.regs[15] + 1;
            state_.regs[15] = t;
            branched = true;
        }
    } else if (op == "BX" && !args.empty()) {
        state_.regs[15] = resolve_operand(args[0]);
        branched = true;
    } else {
        return false;
    }

    if (!branched) ++state_.regs[15];
    ++state_.cycle_count;
    return true;
}

} // namespace assembly
