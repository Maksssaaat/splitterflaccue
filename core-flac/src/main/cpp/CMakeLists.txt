cmake_minimum_required(VERSION 3.22.1)
project(flaccue_native C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

option(BUILD_HOST_TEST_LIB "Build shared library for JVM host unit tests" OFF)

include(FetchContent)

set(BUILD_CXXLIBS OFF CACHE BOOL "" FORCE)
set(BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(BUILD_DOCS OFF CACHE BOOL "" FORCE)
set(WITH_OGG OFF CACHE BOOL "" FORCE)
set(INSTALL_MANPAGES OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(INSTALL_CMAKE_CONFIG_MODULE OFF CACHE BOOL "" FORCE)
set(INSTALL_PKGCONFIG_MODULES OFF CACHE BOOL "" FORCE)
set(ENABLE_WERROR OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

FetchContent_Declare(
    flac
    URL https://github.com/xiph/flac/releases/download/1.4.3/flac-1.4.3.tar.xz
    URL_HASH SHA256=6c58e69cd22348f441b861092b825e591d0b822e106de6eb0ee4d05d27205b70
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
FetchContent_MakeAvailable(flac)

if(BUILD_HOST_TEST_LIB)
    add_library(flaccue_native SHARED
        flac_engine.c
        flac_jni.c
    )
    find_package(JNI REQUIRED)
    target_include_directories(flaccue_native PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
        ${flac_SOURCE_DIR}/include
        ${JNI_INCLUDE_DIRS}
    )
    target_link_libraries(flaccue_native PRIVATE FLAC m)
    target_compile_definitions(flaccue_native PRIVATE FLACCUE_HOST_BUILD=1)
else()
    add_library(flaccue_native SHARED
        flac_engine.c
        flac_jni.c
    )
    target_include_directories(flaccue_native PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
        ${flac_SOURCE_DIR}/include
    )
    find_library(log-lib log)
    target_link_libraries(flaccue_native PRIVATE FLAC m ${log-lib})
    # Support 16 KB ELF memory page size on Android 15+
    target_link_options(flaccue_native PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,common-page-size=16384"
    )
endif()
