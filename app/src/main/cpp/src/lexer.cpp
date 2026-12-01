#include "assembly/lexer.hpp"

#include <cctype>
#include <unordered_set>

namespace assembly {

namespace {

std::string to_upper_ascii(const std::string& s) {
    std::string out = s;
    for (char& c : out) {
        c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    }
    return out;
}

const std::unordered_set<std::string>& mnemonics() {
    static const std::unordered_set<std::string> set = {
        "MOV", "PUSH", "POP", "XCHG", "LEA", "MOVZX", "MOVSX",
        "ADD", "SUB", "INC", "DEC", "MUL", "IMUL", "DIV", "IDIV", "NEG", "ADC", "SBB",
        "AND", "OR", "XOR", "NOT", "TEST", "SHL", "SHR", "SAL", "SAR", "ROL", "ROR",
        "CMP", "JMP", "JE", "JZ", "JNE", "JNZ", "JG", "JNLE", "JGE", "JNL",
        "JL", "JNGE", "JLE", "JNG", "JA", "JB", "JC", "JNC", "JS", "JNS",
        "LOOP", "CALL", "RET", "INT", "IRET", "NOP", "HLT"
    };
    return set;
}

const std::unordered_set<std::string>& registers() {
    static const std::unordered_set<std::string> set = {
        "EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP", "EIP", "EFLAGS",
        "AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP",
        "AL", "AH", "BL", "BH", "CL", "CH", "DL", "DH",
        "CS", "DS", "SS", "ES", "FS", "GS", "CR0", "CR3",
        "RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP", "RIP"
    };
    return set;
}

const std::unordered_set<std::string>& directives() {
    static const std::unordered_set<std::string> set = {
        "SECTION", "GLOBAL", "EXTERN", "DB", "DW", "DD", "DQ",
        "RESB", "RESW", "RESD", "EQU", "TIMES", "BITS", "ORG",
        "BYTE", "WORD", "DWORD", "QWORD", "PTR"
    };
    return set;
}

bool is_ident_start(char c) {
    return std::isalpha(static_cast<unsigned char>(c)) || c == '_' || c == '.';
}

bool is_ident_char(char c) {
    return std::isalnum(static_cast<unsigned char>(c)) || c == '_' || c == '.';
}

} // namespace

std::vector<TokenSpan> tokenize_x86_assembly(const std::string& source) {
    std::vector<TokenSpan> spans;
    const int32_t n = static_cast<int32_t>(source.size());
    int32_t i = 0;

    while (i < n) {
        char c = source[i];

        // Comments (; or //)
        if (c == ';' || (c == '/' && i + 1 < n && source[i + 1] == '/')) {
            int32_t start = i;
            while (i < n && source[i] != '\n') ++i;
            spans.push_back({start, i - start, TokenType::COMMENT});
            continue;
        }

        // String literal
        if (c == '"' || c == '\'') {
            char q = c;
            int32_t start = i++;
            while (i < n && source[i] != q && source[i] != '\n') ++i;
            if (i < n && source[i] == q) ++i;
            spans.push_back({start, i - start, TokenType::STRING});
            continue;
        }

        // Brackets
        if (c == '[' || c == ']') {
            spans.push_back({i, 1, TokenType::BRACKET});
            ++i;
            continue;
        }

        // Numbers (hex 0x..., decimal, or trailing h)
        if (std::isdigit(static_cast<unsigned char>(c))) {
            int32_t start = i;
            while (i < n && (std::isxdigit(static_cast<unsigned char>(source[i])) ||
                             source[i] == 'x' || source[i] == 'X' ||
                             source[i] == 'b' || source[i] == 'B' ||
                             source[i] == 'h' || source[i] == 'H')) {
                ++i;
            }
            spans.push_back({start, i - start, TokenType::NUMBER});
            continue;
        }

        // Identifiers / Mnemonics / Registers / Labels / Directives
        if (is_ident_start(c)) {
            int32_t start = i;
            while (i < n && is_ident_char(source[i])) ++i;
            if (i < n && source[i] == ':') {
                ++i;
                spans.push_back({start, i - start, TokenType::LABEL});
                continue;
            }
            std::string word = to_upper_ascii(source.substr(start, i - start));
            TokenType type = TokenType::DEFAULT;
            if (mnemonics().count(word)) type = TokenType::MNEMONIC;
            else if (registers().count(word)) type = TokenType::REGISTER;
            else if (directives().count(word)) type = TokenType::DIRECTIVE;

            if (type != TokenType::DEFAULT) {
                spans.push_back({start, i - start, type});
            }
            continue;
        }

        ++i;
    }

    return spans;
}

} // namespace assembly
