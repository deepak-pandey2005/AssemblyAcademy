#pragma once

#include <array>
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace assembly {

struct ArmState {
    std::array<int32_t, 16> regs{}; // R0-R12, R13(SP)=1000, R14(LR)=0, R15(PC)=0
    uint32_t cpsr = 0;              // Bit 31: N, Bit 30: Z, Bit 29: C, Bit 28: V
    std::unordered_map<int32_t, int32_t> memory = {
        {100, 42}, {104, 99}, {108, 15}, {112, 256}
    };
    bool halted = false;
    uint64_t cycle_count = 0;
    std::string last_action = "ARMv7 Core Initialized";

    bool flag_n() const { return (cpsr & (1u << 31)) != 0; }
    bool flag_z() const { return (cpsr & (1u << 30)) != 0; }
    bool flag_c() const { return (cpsr & (1u << 29)) != 0; }
    bool flag_v() const { return (cpsr & (1u << 28)) != 0; }
};

class ArmEngine {
public:
    ArmEngine();
    void reset();

    const ArmState& state() const { return state_; }
    int32_t get_register(const std::string& name) const;
    bool set_register(const std::string& name, int32_t value);

    void load_program(const std::vector<std::string>& lines);
    bool step_program();
    bool execute_instruction(const std::string& raw_line);

private:
    ArmState state_;
    std::vector<std::string> program_lines_;
    std::unordered_map<std::string, int32_t> labels_;

    static int reg_index(const std::string& name);
    static std::string trim(const std::string& s);
    static std::string to_upper(const std::string& s);
    static std::string strip_comment(const std::string& line);
    static bool parse_imm(const std::string& text, int32_t& out);

    int32_t resolve_operand(const std::string& op) const;
    int32_t resolve_branch_target(const std::string& label) const;
    void update_nz(int32_t result);
    void update_sub_flags(uint32_t a, uint32_t b, uint32_t diff);
    void update_add_flags(uint32_t a, uint32_t b, uint64_t sum);
};

} // namespace assembly
