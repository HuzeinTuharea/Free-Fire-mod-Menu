cmake_minimum_required(VERSION 3.22.1)
project(ffdaemon)

add_executable(ffdaemon daemon.cpp)

set_target_properties(ffdaemon PROPERTIES
    OUTPUT_NAME "libffdaemon.so"
    PREFIX ""
    SUFFIX ""
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}"
)

target_compile_options(ffdaemon PRIVATE -fPIE)
target_link_options(ffdaemon PRIVATE -pie)
target_link_libraries(ffdaemon log)
