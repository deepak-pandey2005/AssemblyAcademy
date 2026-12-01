#pragma once

#include <array>
#include <cstdint>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>

namespace assembly {

enum class Architecture : int32_t {
    X86 = 0,
    ARM = 1,
    OS_DEV = 2,
    GPU_DEV = 3
};

namespace eflags_bit {
    constexpr uint32_t CF = 1u << 0;   // Carry Flag
    constexpr uint32_t RESERVED1 = 1u << 1; // Always 1 in x86
    constexpr uint32_t PF = 1u << 2;   // Parity Flag
    constexpr uint32_t AF = 1u << 4;   // Auxiliary Carry Flag
    constexpr uint32_t ZF = 1u << 6;   // Zero Flag
    constexpr uint32_t SF = 1u << 7;   // Sign Flag
    constexpr uint32_t TF = 1u << 8;   // Trap Flag
    constexpr uint32_t IF = 1u << 9;   // Interrupt Flag
    constexpr uint32_t DF = 1u << 10;  // Direction Flag
    constexpr uint32_t OF = 1u << 11;  // Overflow Flag
}

struct X86State {
    uint32_t eax = 0;
    uint32_t ebx = 0;
    uint32_t ecx = 0;
    uint32_t edx = 0;
    uint32_t esi = 0;
    uint32_t edi = 0;
    uint32_t ebp = 1000;
    uint32_t esp = 1000;
    uint32_t eip = 0;
    uint32_t eflags = eflags_bit::RESERVED1;

    uint16_t cs = 0x0010;
    uint16_t ds = 0x0018;
    uint16_t ss = 0x0018;
    uint16_t es = 0x0018;
    uint16_t fs = 0x0000;
    uint16_t gs = 0x0000;

    uint32_t cr0 = 0x00000010;
    uint32_t cr3 = 0x00000000;

    std::unordered_map<int32_t, int32_t> memory = {
        {100, 42}, {104, 99}, {108, 15}, {112, 256}, {116, 88}, {120, 777}
    };
    std::unordered_set<int32_t> modified_memory_addresses;

    uint64_t cycle_count = 0;
    bool halted = false;
    std::string last_modified_register;
    std::string last_action = "CPU Power-On Initialized";
    std::vector<std::string> stdout_lines;

    // Sub-register helpers (16-bit)
    uint16_t ax() const { return static_cast<uint16_t>(eax & 0xFFFFu); }
    uint16_t bx() const { return static_cast<uint16_t>(ebx & 0xFFFFu); }
    uint16_t cx() const { return static_cast<uint16_t>(ecx & 0xFFFFu); }
    uint16_t dx() const { return static_cast<uint16_t>(edx & 0xFFFFu); }
    uint16_t si() const { return static_cast<uint16_t>(esi & 0xFFFFu); }
    uint16_t di() const { return static_cast<uint16_t>(edi & 0xFFFFu); }
    uint16_t bp() const { return static_cast<uint16_t>(ebp & 0xFFFFu); }
    uint16_t sp() const { return static_cast<uint16_t>(esp & 0xFFFFu); }

    // Sub-register helpers (8-bit low/high)
    uint8_t al() const { return static_cast<uint8_t>(eax & 0xFFu); }
    uint8_t ah() const { return static_cast<uint8_t>((eax >> 8) & 0xFFu); }
    uint8_t bl() const { return static_cast<uint8_t>(ebx & 0xFFu); }
    uint8_t bh() const { return static_cast<uint8_t>((ebx >> 8) & 0xFFu); }
    uint8_t cl() const { return static_cast<uint8_t>(ecx & 0xFFu); }
    uint8_t ch() const { return static_cast<uint8_t>((ecx >> 8) & 0xFFu); }
    uint8_t dl() const { return static_cast<uint8_t>(edx & 0xFFu); }
    uint8_t dh() const { return static_cast<uint8_t>((edx >> 8) & 0xFFu); }

    // Flag helpers
    bool cf() const { return (eflags & eflags_bit::CF) != 0; }
    bool pf() const { return (eflags & eflags_bit::PF) != 0; }
    bool af() const { return (eflags & eflags_bit::AF) != 0; }
    bool zf() const { return (eflags & eflags_bit::ZF) != 0; }
    bool sf() const { return (eflags & eflags_bit::SF) != 0; }
    bool of() const { return (eflags & eflags_bit::OF) != 0; }
};

enum class TokenType : int32_t {
    DEFAULT = 0,
    MNEMONIC = 1,
    REGISTER = 2,
    NUMBER = 3,
    COMMENT = 4,
    LABEL = 5,
    DIRECTIVE = 6,
    STRING = 7,
    BRACKET = 8
};

struct TokenSpan {
    int32_t start = 0;
    int32_t length = 0;
    TokenType type = TokenType::DEFAULT;
};

} // namespace assembly
