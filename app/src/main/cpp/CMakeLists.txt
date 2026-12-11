cmake_minimum_required(VERSION 3.22.1)
project(b13engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(b13engine SHARED
    engine.cpp
    mapper_core.cpp
    evdev_reader.cpp
    mapper_jni.cpp
    jni_bridge.cpp)

find_library(log-lib log)
target_link_libraries(b13engine ${log-lib})
