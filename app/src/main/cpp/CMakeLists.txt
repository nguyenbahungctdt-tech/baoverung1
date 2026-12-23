cmake_minimum_required(VERSION 3.22.1)

project("gdal_reader")

# Enable 16 KB page size alignment for Android 15+ compatibility
add_link_options("-Wl,-z,max-page-size=16384")

include_directories(include)

add_library(gdal_reader SHARED gdal_reader.cpp)

target_link_options(gdal_reader PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
find_library(z-lib z)

target_link_libraries(gdal_reader
        ${log-lib}
        ${z-lib})

add_library(bvr_dgn SHARED bvr_dgn_oss.cpp)
target_link_options(bvr_dgn PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(bvr_dgn
        ${log-lib}
        ${z-lib})

add_library(bvr_cad SHARED bvr_cad_oss.cpp)
target_link_options(bvr_cad PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(bvr_cad
        ${log-lib})
