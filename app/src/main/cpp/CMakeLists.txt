cmake_minimum_required(VERSION 3.22.1)
project(obmp3 C)

# LAME 3.100 encoder (LGPL) + a small JNI bridge.
file(GLOB LAME_SOURCES ${CMAKE_CURRENT_SOURCE_DIR}/lame/*.c)
add_library(obmp3 SHARED obmp3.c ${LAME_SOURCES})
target_include_directories(obmp3 PRIVATE ${CMAKE_CURRENT_SOURCE_DIR} ${CMAKE_CURRENT_SOURCE_DIR}/lame)
target_compile_definitions(obmp3 PRIVATE STDC_HEADERS HAVE_LIMITS_H HAVE_STDINT_H HAVE_ERRNO_H HAVE_FCNTL_H
    # Normally from autoconf config.h, which Android builds do not run.
    ieee754_float32_t=float)
target_compile_options(obmp3 PRIVATE -O3 -ffast-math -fno-strict-aliasing -w)
target_link_libraries(obmp3 m)
# 16 KB page alignment (required for new Play uploads targeting Android 15+).
target_link_options(obmp3 PRIVATE "-Wl,-z,max-page-size=16384")
