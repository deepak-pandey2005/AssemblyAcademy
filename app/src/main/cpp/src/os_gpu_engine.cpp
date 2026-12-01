#include "assembly/os_gpu_engine.hpp"

#include <cctype>
#include <sstream>

namespace assembly {

namespace {

std::string trim_str(const std::string& s) {
    size_t a = 0;
    while (a < s.size() && std::isspace(static_cast<unsigned char>(s[a]))) ++a;
    size_t b = s.size();
    while (b > a && std::isspace(static_cast<unsigned char>(s[b - 1]))) --b;
    return s.substr(a, b - a);
}

std::string upper_str(const std::string& s) {
    std::string out = s;
    for (char& c : out) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    return out;
}

std::string strip_asm_comment(const std::string& line) {
    for (size_t i = 0; i < line.size(); ++i) {
        if (line[i] == ';' || line[i] == '#') return trim_str(line.substr(0, i));
        if (line[i] == '/' && i + 1 < line.size() && line[i + 1] == '/') return trim_str(line.substr(0, i));
    }
    return trim_str(line);
}

bool parse_int(const std::string& raw, int32_t& out) {
    std::string s = trim_str(raw);
    if (!s.empty() && (s[0] == '#' || s[0] == '=')) s = trim_str(s.substr(1));
    if (s.empty()) return false;
    try {
        size_t idx = 0;
        std::string u = upper_str(s);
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

void split_opcode_operands(const std::string& clean, std::string& op, std::vector<std::string>& args) {
    size_t sp = clean.find_first_of(" \t");
    op = upper_str(sp == std::string::npos ? clean : clean.substr(0, sp));
    args.clear();
    if (sp != std::string::npos) {
        std::stringstream ss(trim_str(clean.substr(sp + 1)));
        std::string item;
        while (std::getline(ss, item, ',')) {
            std::string t = trim_str(item);
            if (!t.empty()) args.push_back(t);
        }
    }
}

} // namespace

// --- OS_DEV ENGINE ---

void OsDevEngine::reset() {
    state_ = OsDevState{};
}

void OsDevEngine::load_program(const std::vector<std::string>& lines) {
    program_lines_ = lines;
    state_.ip = 0;
    state_.halted = false;
}

bool OsDevEngine::step_program() {
    if (state_.halted) return false;
    if (state_.ip < 0 || static_cast<size_t>(state_.ip) >= program_lines_.size()) {
        state_.halted = true;
        return false;
    }
    return execute_instruction(program_lines_[state_.ip]);
}

bool OsDevEngine::execute_instruction(const std::string& raw_line) {
    std::string clean = strip_asm_comment(raw_line);
    if (clean.empty() || clean.back() == ':') {
        ++state_.ip;
        return true;
    }

    std::string op;
    std::vector<std::string> args;
    split_opcode_operands(clean, op, args);

    if (op == "ORG") {
        state_.last_action = "ORG: Boot sector origin set to " + (args.empty() ? "0x7C00" : args[0]);
    } else if (op == "CLI") {
        state_.interrupts_enabled = false;
        state_.last_action = "CLI: Hardware interrupts disabled";
    } else if (op == "STI") {
        state_.interrupts_enabled = true;
        state_.last_action = "STI: Hardware interrupts enabled";
    } else if (op == "HLT") {
        state_.halted = true;
        state_.bios_terminal.push_back("SYSTEM HALTED.");
        state_.last_action = "HLT: CPU halted";
    } else if (op == "MOV" && args.size() >= 2) {
        std::string dst = upper_str(args[0]);
        int32_t val = 0;
        if (!parse_int(args[1], val)) {
            auto it = state_.regs.find(upper_str(args[1]));
            val = (it != state_.regs.end()) ? it->second : 0;
        }
        state_.regs[dst] = val;
        if (dst == "CR0" && (val & 1) != 0) {
            state_.cr0_protected_bit = true;
            state_.real_mode = false;
            state_.bios_terminal.push_back("Switched to 32-bit Protected Mode (CR0.PE = 1)");
        }
        state_.last_action = "MOV " + dst + ", " + std::to_string(val);
    } else if (op == "INT" && !args.empty()) {
        int32_t vec = 0;
        parse_int(args[0], vec);
        if (vec == 0x10) {
            int32_t al = state_.regs["AX"] & 0xFF;
            char ch = (al >= 32 && al < 127) ? static_cast<char>(al) : '?';
            state_.bios_terminal.push_back(std::string("BIOS INT 0x10 TTY: '") + ch + "'");
        } else {
            state_.bios_terminal.push_back("Software Interrupt INT " + args[0]);
        }
        state_.last_action = "INT " + args[0];
    } else if (op == "LGDT") {
        state_.bios_terminal.push_back("GDT Descriptor Table Loaded.");
        state_.last_action = "LGDT: Loaded Global Descriptor Table";
    } else {
        state_.last_action = op + ": Executed in OS kernel context";
    }

    ++state_.ip;
    return true;
}

// --- GPU_DEV ENGINE ---

GpuDevEngine::GpuDevEngine() {
    reset();
}

void GpuDevEngine::reset() {
    state_ = GpuDevState{};
    state_.pixels.fill(static_cast<int32_t>(0xFF11151B));
}

void GpuDevEngine::load_program(const std::vector<std::string>& lines) {
    program_lines_ = lines;
    state_.ip = 0;
    state_.halted = false;
}

bool GpuDevEngine::step_program() {
    if (state_.halted) return false;
    if (state_.ip < 0 || static_cast<size_t>(state_.ip) >= program_lines_.size()) {
        state_.halted = true;
        return false;
    }
    return execute_instruction(program_lines_[state_.ip]);
}

bool GpuDevEngine::execute_instruction(const std::string& raw_line) {
    std::string clean = strip_asm_comment(raw_line);
    if (clean.empty() || clean.back() == ':') {
        ++state_.ip;
        return true;
    }

    std::string op;
    std::vector<std::string> args;
    split_opcode_operands(clean, op, args);

    auto v_index = [](const std::string& r) -> int {
        std::string u = upper_str(r);
        if (u.size() == 2 && u[0] == 'V' && u[1] >= '0' && u[1] <= '3') return u[1] - '0';
        return -1;
    };
    auto s_index = [](const std::string& r) -> int {
        std::string u = upper_str(r);
        if (u.size() == 2 && u[0] == 'S' && u[1] >= '0' && u[1] <= '3') return u[1] - '0';
        return -1;
    };

    if (op == "HLT") {
        state_.halted = true;
        state_.last_action = "GPU Kernel Halted";
    } else if (op == "MOV" && args.size() >= 2) {
        int dv = v_index(args[0]);
        int ds = s_index(args[0]);
        int32_t imm = 0;
        bool is_imm = parse_int(args[1], imm);
        int sv = v_index(args[1]);
        int ss_idx = s_index(args[1]);
        if (dv >= 0) {
            for (int lane = 0; lane < 4; ++lane) {
                int32_t val = is_imm ? imm : (sv >= 0 ? state_.lanes[lane].v[sv] : (ss_idx >= 0 ? state_.s[ss_idx] : (upper_str(args[1]) == "TID" ? lane : 0)));
                state_.lanes[lane].v[dv] = val;
            }
        } else if (ds >= 0) {
            state_.s[ds] = is_imm ? imm : (ss_idx >= 0 ? state_.s[ss_idx] : 0);
        }
        state_.last_action = "MOV " + args[0] + ", " + args[1];
    } else if ((op == "VADD" || op == "VSUB" || op == "VMUL") && args.size() >= 3) {
        int dv = v_index(args[0]);
        int av = v_index(args[1]);
        int bv = v_index(args[2]);
        int32_t imm = 0;
        bool b_imm = parse_int(args[2], imm);
        if (dv >= 0 && av >= 0) {
            for (int lane = 0; lane < 4; ++lane) {
                int32_t a = state_.lanes[lane].v[av];
                int32_t b = b_imm ? imm : (bv >= 0 ? state_.lanes[lane].v[bv] : 0);
                if (op == "VADD") state_.lanes[lane].v[dv] = a + b;
                else if (op == "VSUB") state_.lanes[lane].v[dv] = a - b;
                else state_.lanes[lane].v[dv] = a * b;
            }
        }
        state_.last_action = op + " across 4 SIMT lanes";
    } else if (op == "VDRAW") {
        state_.active_output = true;
        for (int lane = 0; lane < 4; ++lane) {
            int32_t x = state_.lanes[lane].v[0] & 7;
            int32_t y = state_.lanes[lane].v[1] & 7;
            int32_t color = state_.lanes[lane].v[2] != 0 ? state_.lanes[lane].v[2] : static_cast<int32_t>(0xFF00FF9D);
            state_.pixels[y * 8 + x] = color;
        }
        state_.last_action = "VDRAW: Rendered 4 warp pixels to 8x8 framebuffer";
    } else {
        state_.last_action = op + ": Executed on GPU warp";
    }

    ++state_.ip;
    return true;
}

} // namespace assembly
