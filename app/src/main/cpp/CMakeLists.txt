cmake_minimum_required(VERSION 3.22.1)
project(qmg C)

add_library(qmg SHARED qmgcore.c qmg_bridge.c)
target_compile_options(qmg PRIVATE -O2 -ffast-math)
find_library(log-lib log)
target_link_libraries(qmg ${log-lib} dl)
