# Parti native dell'assistente vocale di Satori:
#  - whisper.cpp: riconoscimento vocale (Whisper);
#  - llama.cpp: il modello di intelligenza artificiale sul telefono.
# I sorgenti non sono nel repository: li scarica il workflow (e chi compila in locale) nelle cartelle
# whisper.cpp/ e llama.cpp/ accanto a questo file, alle versioni scritte in WHISPER_VERSION e LLAMA_VERSION.
# Le due librerie usano la stessa ggml: quella di llama.cpp (whisper.cpp la riusa se la trova già).
cmake_minimum_required(VERSION 3.22)
project(satori_voce C CXX)

set(CMAKE_CXX_STANDARD 17)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE ON CACHE BOOL "" FORCE)
# Pixel 10a (Tensor G4): istruzioni ARM per i calcoli veloci
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16+i8mm" CACHE STRING "" FORCE)

set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
add_subdirectory(llama.cpp)

set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
add_subdirectory(whisper.cpp)

add_library(satori_voce SHARED voce_jni.cpp ai_jni.cpp)
target_compile_options(satori_voce PRIVATE -O3 -fvisibility=hidden)
target_link_options(satori_voce PRIVATE -Wl,--exclude-libs,ALL)
target_link_libraries(satori_voce whisper llama log)
