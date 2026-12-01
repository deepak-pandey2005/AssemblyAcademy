#pragma once

#include "assembly/types.hpp"
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>

namespace assembly {

class X86Engine {
public:
    X86Engine();

    void reset();

    const X86State& state() const { return state_; }

    int32_t get_register(const std::string& name) const;
    bool set_register(const std::string& name, int32_t value, const std::string& reason = "");
    bool toggle_register_bit(const std::string& name, int bit_index);

    // Execute a single instruction line (e.g. "MOV EAX, 42", "ADD EAX, EBX")
    bool execute_instruction(const std::string& line);

    // Program execution with labels & breakpoints
    void load_program(const std::vector<std::string>& lines);
    bool step_program();
    bool is_at_breakpoint() const;

    void add_breakpoint(int32_t line_index);
    void remove_breakpoint(int32_t line_index);
    void clear_breakpoints();
    bool has_breakpoint(int32_t line_index) const;

    // Undo / Redo time travel
    bool can_undo() const { return !undo_stack_.empty(); }
    bool can_redo() const { return !redo_stack_.empty(); }
    bool undo();
    bool redo();

    // Memory helpers
    int32_t read_memory(int32_t address) const;
    void write_memory(int32_t address, int32_t value);

private:
    X86State state_;
    std::vector<X86State> undo_stack_;
    std::vector<X86State> redo_stack_;
    std::vector<std::string> program_lines_;
    std::unordered_map<std::string, int32_t> labels_;
    std::unordered_set<int32_t> breakpoints_;

    static constexpr size_t MAX_HISTORY = 256;

    void push_undo();
    void update_logic_flags(uint32_t result);
    void update_add_flags(uint32_t a, uint32_t b, uint64_t sum, bool update_cf = true);
    void update_sub_flags(uint32_t a, uint32_t b, uint32_t diff, bool update_cf = true);

    bool is_memory_operand(const std::string& operand) const;
    int32_t resolve_effective_address(const std::string& expr) const;
    int32_t resolve_operand_value(const std::string& operand) const;
    bool write_operand(const std::string& operand, int32_t value, const std::string& reason);
    int32_t resolve_jump_target(const std::string& target) const;

    static std::string trim(const std::string& s);
    static std::string to_upper(const std::string& s);
    static std::string strip_comment(const std::string& line);
    static bool parse_int_literal(const std::string& text, int32_t& out);
};

} // namespace assembly
