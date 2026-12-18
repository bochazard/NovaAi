cmake_minimum_required(VERSION 3.22.1)
project(nova_discord LANGUAGES CXX)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(nova_discord SHARED discord_rich_presence.cpp)
target_compile_features(nova_discord PRIVATE cxx_std_20)
target_link_libraries(
    nova_discord
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    log
    android
)
