cmake_minimum_required(VERSION 3.22.1)

project("gdal_reader")

# Enable 16 KB page size alignment for Android 15+ compatibility
add_link_options("-Wl,-z,max-page-size=16384")

include_directories(include)

add_library(gdal_lib SHARED IMPORTED)
set_target_properties(gdal_lib PROPERTIES IMPORTED_LOCATION
    ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libgdal.so)

add_library(gdal_reader SHARED gdal_reader.cpp)

target_link_options(gdal_reader PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
find_library(z-lib z)

target_link_libraries(gdal_reader
        ${log-lib}
        ${z-lib}
        gdal_lib)
