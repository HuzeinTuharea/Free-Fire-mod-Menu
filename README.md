# FFRootOverlay (KernelSU Root + GitHub Actions)

## Cara Build APK di GitHub
1. Ekstrak seluruh isi file ZIP ini ke root repositori GitHub kamu (pastikan folder `.github/workflows/build.yml` ada di level teratas repo, bukan di dalam subfolder ganda).
2. Push ke branch `main` atau `master`, atau jalankan manual lewat tab **Actions -> Build FFRootOverlay APK -> Run workflow**.
3. Unduh artifact **`FFRootOverlay-arm64-debug`** lalu install `app-debug.apk`.

## Setup di HP (KernelSU)
1. Buka **KernelSU Manager** -> tab **Superuser** -> aktifkan akses root untuk **DripRoot ESP**.
2. Buka **DripRoot ESP**, pastikan status tampil `GRANTED (KernelSU uid=0)`, beri izin Overlay, pilih target (`Free Fire` / `Free Fire MAX`), lalu tekan **START OVERLAY & DAEMON**.

## Catatan Wajib (Update Offset & HUD)
- **Offset IL2CPP:** Edit `app/src/main/cpp/Offsets.h` sesuai hasil dump `libil2cpp.so` patch Free Fire yang sedang terpasang, lalu push ulang untuk auto-build APK baru.
- **Koordinat Macro (`Back Jump` / `Inverted Ice`):** Sesuaikan koordinat X/Y pada fungsi `executeRootMacro()` di `app/src/main/java/com/ffroot/overlay/FloatingMenuService.kt` mengikuti letak tombol HUD di layar HP kamu.
