#include "Offsets.h"
#include <sys/syscall.h>
#include <sys/uio.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>
#include <signal.h>
#include <dirent.h>
#include <cstddef>
#include <cmath>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <string>
#include <thread>
#include <chrono>

#ifndef __NR_process_vm_readv
#define __NR_process_vm_readv 270
#endif

static pid_t targetPid = -1;
static int screenW = 2400;
static int screenH = 1080;

static bool ReadRaw(pid_t pid, uintptr_t addr, void* buffer, size_t size) {
    if (addr < 0x10000 || pid <= 0) return false;
    struct iovec local{buffer, size};
    struct iovec remote{reinterpret_cast<void*>(addr), size};
    ssize_t n = syscall(__NR_process_vm_readv, pid, &local, 1, &remote, 1, 0);
    return n == static_cast<ssize_t>(size);
}

template <typename T>
static T Read(uintptr_t addr) {
    T val{};
    ReadRaw(targetPid, addr, &val, sizeof(T));
    return val;
}

static pid_t FindPidByPackage(const char* pkgName) {
    DIR* dir = opendir("/proc");
    if (!dir) return -1;
    struct dirent* entry;
    while ((entry = readdir(dir)) != nullptr) {
        int id = atoi(entry->d_name);
        if (id <= 0) continue;
        char path[64];
        snprintf(path, sizeof(path), "/proc/%d/cmdline", id);
        std::ifstream f(path);
        std::string cmd;
        if (std::getline(f, cmd, '\0') && cmd == pkgName) {
            closedir(dir);
            return static_cast<pid_t>(id);
        }
    }
    closedir(dir);
    return -1;
}

static uintptr_t GetModuleBase(pid_t pid, const char* moduleName) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/%d/maps", pid);
    std::ifstream f(path);
    std::string line;
    while (std::getline(f, line)) {
        if (line.find(moduleName) != std::string::npos) {
            uintptr_t start = 0;
            if (sscanf(line.c_str(), "%lx-", &start) == 1) {
                return start;
            }
        }
    }
    return 0;
}

static void ReadMonoString(uintptr_t monoStrPtr, char* outBuf, size_t maxLen) {
    memset(outBuf, 0, maxLen);
    if (monoStrPtr < 0x10000) return;
    int32_t len = Read<int32_t>(monoStrPtr + 0x10);
    if (len <= 0 || len > 30) return;
    uint16_t utf16[32]{};
    if (!ReadRaw(targetPid, monoStrPtr + 0x14, utf16, len * sizeof(uint16_t))) return;
    size_t j = 0;
    for (int i = 0; i < len && j < maxLen - 1; ++i) {
        outBuf[j++] = (utf16[i] < 128 && utf16[i] >= 32) ? static_cast<char>(utf16[i]) : '?';
    }
}

static bool WorldToScreen(const Vec3& pos, const Matrix4x4& m, float& sx, float& sy) {
    float w = pos.x * m.m[3] + pos.y * m.m[7] + pos.z * m.m[11] + m.m[15];
    if (w < 0.01f) return false;
    float x = pos.x * m.m[0] + pos.y * m.m[4] + pos.z * m.m[8]  + m.m[12];
    float y = pos.x * m.m[1] + pos.y * m.m[5] + pos.z * m.m[9]  + m.m[13];
    sx = (screenW * 0.5f) * (1.0f + x / w);
    sy = (screenH * 0.5f) * (1.0f - y / w);
    return true;
}

static float CalcDistance(const Vec3& a, const Vec3& b) {
    float dx = a.x - b.x;
    float dy = a.y - b.y;
    float dz = a.z - b.z;
    return std::sqrt(dx * dx + dy * dy + dz * dz);
}

static void PopulatePacket(uintptr_t il2cppBase, EspPacket& pkt) {
    pkt.count = 0;

    uintptr_t facadeClass = Read<uintptr_t>(il2cppBase + Offsets::BASE_GAME_FACADE);
    uintptr_t staticFields = Read<uintptr_t>(facadeClass + Offsets::STATIC_FIELDS);
    uintptr_t match = Read<uintptr_t>(staticFields + Offsets::CURRENT_MATCH);
    if (!match) return;

    uintptr_t localPlayer = Read<uintptr_t>(match + Offsets::LOCAL_PLAYER);
    if (!localPlayer) return;

    int32_t localTeam = Read<int32_t>(localPlayer + Offsets::PLAYER_TEAM_ID);
    Vec3 localPos = Read<Vec3>(localPlayer + Offsets::PLAYER_ROOT_POS);

    uintptr_t camClass = Read<uintptr_t>(il2cppBase + Offsets::MAIN_CAMERA_INST);
    uintptr_t camObj = Read<uintptr_t>(camClass + Offsets::CAMERA_CACHED_PTR);
    Matrix4x4 viewMatrix = Read<Matrix4x4>(camObj + Offsets::VIEW_MATRIX);

    uintptr_t dict = Read<uintptr_t>(match + Offsets::DICT_PLAYERS);
    uintptr_t entries = Read<uintptr_t>(dict + Offsets::DICT_ENTRIES);
    int32_t total = Read<int32_t>(dict + Offsets::DICT_COUNT);
    if (!entries || total <= 0 || total > 64) return;

    for (int i = 0; i < total && pkt.count < 64; ++i) {
        uintptr_t player = Read<uintptr_t>(entries + 0x20 + (i * 0x18) + 0x10);
        if (!player || player == localPlayer) continue;

        bool isDead = Read<bool>(player + Offsets::PLAYER_IS_DEAD);
        if (isDead) continue;

        int32_t team = Read<int32_t>(player + Offsets::PLAYER_TEAM_ID);
        if (team == localTeam) continue;

        Vec3 head3D = Read<Vec3>(player + Offsets::PLAYER_HEAD_POS);
        Vec3 foot3D = Read<Vec3>(player + Offsets::PLAYER_ROOT_POS);

        float hx, hy, fx, fy;
        if (!WorldToScreen(head3D, viewMatrix, hx, hy)) continue;
        if (!WorldToScreen(foot3D, viewMatrix, fx, fy)) continue;

        uintptr_t pool = Read<uintptr_t>(player + Offsets::PLAYER_DATA_POOL);
        int32_t hp = Read<int32_t>(pool + Offsets::DATA_HP);
        int32_t maxHp = Read<int32_t>(pool + Offsets::DATA_MAX_HP);
        if (hp <= 0) continue;
        if (maxHp <= 0) maxHp = 200;

        EntityDrawData& e = pkt.entities[pkt.count++];
        e.headX = hx;
        e.headY = hy;
        e.footX = fx;
        e.footY = fy;
        e.hp = static_cast<float>(hp);
        e.maxHp = static_cast<float>(maxHp);
        e.distance = CalcDistance(localPos, foot3D);
        e.valid = 1;

        uintptr_t namePtr = Read<uintptr_t>(player + Offsets::PLAYER_NICKNAME);
        ReadMonoString(namePtr, e.name, sizeof(e.name));
    }
}

int main(int argc, char** argv) {
    const char* pkg = (argc > 1) ? argv[1] : "com.dts.freefireth";
    if (argc > 3) {
        screenW = atoi(argv[2]);
        screenH = atoi(argv[3]);
    }

    int serverFd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (serverFd < 0) return 1;

    struct sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    const char* sockName = "ff_root_esp_sock";
    addr.sun_path[0] = '\0';
    strncpy(addr.sun_path + 1, sockName, sizeof(addr.sun_path) - 2);
    socklen_t addrLen = offsetof(struct sockaddr_un, sun_path) + 1 + strlen(sockName);

    if (bind(serverFd, reinterpret_cast<struct sockaddr*>(&addr), addrLen) < 0) {
        close(serverFd);
        return 2;
    }
    listen(serverFd, 1);

    while (true) {
        int clientFd = accept(serverFd, nullptr, nullptr);
        if (clientFd < 0) continue;

        EspPacket pkt{};
        uintptr_t il2cppBase = 0;

        while (true) {
            if (targetPid <= 0 || kill(targetPid, 0) != 0) {
                targetPid = FindPidByPackage(pkg);
                il2cppBase = (targetPid > 0) ? GetModuleBase(targetPid, "libil2cpp.so") : 0;
            }

            if (targetPid > 0 && il2cppBase != 0) {
                PopulatePacket(il2cppBase, pkt);
            } else {
                pkt.count = 0;
            }

            ssize_t sent = send(clientFd, &pkt, sizeof(EspPacket), MSG_NOSIGNAL);
            if (sent <= 0) break;

            std::this_thread::sleep_for(std::chrono::milliseconds(14));
        }
        close(clientFd);
    }

    close(serverFd);
    return 0;
}
