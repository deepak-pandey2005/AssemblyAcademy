cmake_minimum_required(VERSION 3.22.1)
project(assembly_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(assembly_core STATIC
    src/x86_engine.cpp
    src/arm_engine.cpp
    src/os_gpu_engine.cpp
    src/lexer.cpp
    src/linter.cpp
    src/challenge_grader.cpp
)

target_include_directories(assembly_core PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

target_compile_options(assembly_core PRIVATE
    -Wall -Wextra -Wpedantic
)

if(ANDROID)
    find_library(log-lib log)
    add_library(assembly_jni SHARED
        src/jni_bridge.cpp
    )
    target_link_libraries(assembly_jni PRIVATE
        assembly_core
        ${log-lib}
    )
else()
    enable_testing()
    add_executable(assembly_core_tests
        tests/x86_engine_test.cpp
    )
    target_link_libraries(assembly_core_tests PRIVATE assembly_core)
    add_test(NAME x86_engine_tests COMMAND assembly_core_tests)
endif()
