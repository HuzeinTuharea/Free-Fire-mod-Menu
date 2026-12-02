#pragma once
#include <cstdint>

namespace Offsets {
    // Target package: com.dts.freefireth (Biasa) / com.dts.freefiremax (MAX)
    // WAJIB UPDATE nilai heksadesimal di bawah sesuai hasil dump libil2cpp.so patch OB aktif
    constexpr uintptr_t BASE_GAME_FACADE    = 0x08A12340; // Static Instance GameFacade / CurrentMatch
    constexpr uintptr_t STATIC_FIELDS       = 0xB8;       // Il2CppClass->static_fields
    constexpr uintptr_t CURRENT_MATCH       = 0x00;       // Match instance
    constexpr uintptr_t LOCAL_PLAYER        = 0x44;       // LocalPlayer pointer
    constexpr uintptr_t DICT_PLAYERS        = 0x98;       // Dictionary<uint, Player>
    constexpr uintptr_t DICT_ENTRIES        = 0x18;       // Entries array
    constexpr uintptr_t DICT_COUNT          = 0x20;       // Count

    // Camera / ViewMatrix
    constexpr uintptr_t MAIN_CAMERA_INST    = 0x08B56780;
    constexpr uintptr_t CAMERA_CACHED_PTR   = 0x10;
    constexpr uintptr_t VIEW_MATRIX         = 0xDC;       // 4x4 float matrix (64 bytes)

    // Field Player (Cow.GamePlay.Player)
    constexpr uintptr_t PLAYER_IS_DEAD      = 0x4C;       // bool
    constexpr uintptr_t PLAYER_TEAM_ID      = 0x24C;      // int32
    constexpr uintptr_t PLAYER_NICKNAME     = 0x250;      // MonoString* (UTF-16)
    constexpr uintptr_t PLAYER_DATA_POOL    = 0x58;       // DataPool (HP & MaxHP)
    constexpr uintptr_t DATA_HP             = 0x10;       // int32
    constexpr uintptr_t DATA_MAX_HP         = 0x14;       // int32
    constexpr uintptr_t PLAYER_HEAD_POS     = 0x3B0;      // Vector3 posisi kepala
    constexpr uintptr_t PLAYER_ROOT_POS     = 0x3BC;      // Vector3 posisi kaki
}

struct Vec3 {
    float x, y, z;
};

struct Matrix4x4 {
    float m[16];
};

#pragma pack(push, 1)
struct EntityDrawData {
    float headX;
    float headY;
    float footX;
    float footY;
    float hp;
    float maxHp;
    float distance;
    uint8_t valid;
    char name[32];
};

struct EspPacket {
    int32_t count;
    EntityDrawData entities[64];
};
#pragma pack(pop)
