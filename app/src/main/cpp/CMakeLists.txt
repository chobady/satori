# Whisper (whisper.cpp) per l'assistente vocale di Satori.
# I sorgenti di whisper.cpp non sono nel repository: li scarica il workflow (e chi compila in locale)
# nella cartella whisper.cpp/ accanto a questo file, alla versione scritta in WHISPER_VERSION.
cmake_minimum_required(VERSION 3.22)
project(satori_voce C CXX)

set(CMAKE_CXX_STANDARD 17)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
# Pixel 10a (Tensor G4): istruzioni ARM per i calcoli veloci di Whisper
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)

add_subdirectory(whisper.cpp)

add_library(satori_voce SHARED voce_jni.cpp)
target_compile_options(satori_voce PRIVATE -O3 -fvisibility=hidden)
target_link_libraries(satori_voce whisper log)
