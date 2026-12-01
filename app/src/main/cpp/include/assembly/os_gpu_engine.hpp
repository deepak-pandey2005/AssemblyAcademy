#pragma once

#include <array>
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace assembly {

struct OsDevState {
    std::unordered_map<std::string, int32_t> regs = {
        {"AX", 0}, {"BX", 0}, {"CX", 0}, {"DX", 0},
        {"SI", 0}, {"DI", 0}, {"SP", 0x7C00}, {"CR0", 0}
    };
    std::vector<std::string> bios_terminal = {
        "BIOS v1.0.0 Booting...",
        "Checking Floppy Drive..."
    };
    bool real_mode = true;
    bool interrupts_enabled = true;
    bool cr0_protected_bit = false;
    bool halted = false;
    int32_t ip = 0;
    std::string last_action = "BIOS Real-Mode Initialized";
};

class OsDevEngine {
public:
    OsDevEngine() = default;
    void reset();
    const OsDevState& state() const { return state_; }
    void load_program(const std::vector<std::string>& lines);
    bool step_program();
    bool execute_instruction(const std::string& raw_line);

private:
    OsDevState state_;
    std::vector<std::string> program_lines_;
};

struct GpuLane {
    int32_t id = 0;
    std::array<int32_t, 4> v = {0, 0, 0, 0}; // V0..V3
};

struct GpuDevState {
    std::array<int32_t, 4> s = {0, 0, 0, 0}; // S0..S3
    std::array<GpuLane, 4> lanes = {{
        {0, {0, 0, 0, 0}},
        {1, {0, 0, 0, 0}},
        {2, {0, 0, 0, 0}},
        {3, {0, 0, 0, 0}}
    }};
    std::array<int32_t, 64> pixels{};
    bool active_output = false;
    bool halted = false;
    int32_t ip = 0;
    std::string last_action = "GPU SIMT Warp (4 lanes) Initialized";
};

class GpuDevEngine {
public:
    GpuDevEngine();
    void reset();
    const GpuDevState& state() const { return state_; }
    void load_program(const std::vector<std::string>& lines);
    bool step_program();
    bool execute_instruction(const std::string& raw_line);

private:
    GpuDevState state_;
    std::vector<std::string> program_lines_;
};

} // namespace assembly
