# 01 — Use Case Diagram FireGuard IoT

Dokumen ini memetakan seluruh aktor dan fitur utama aplikasi berdasarkan layar
(`MainActivity`, `SettingsActivity`, `AlarmActivity`), service latar belakang
(`FireMonitorService`), dan alur nyata di dalam kode.

> Mermaid tidak memiliki tipe diagram *use case* bawaan, sehingga digunakan
> `flowchart` dengan konvensi use case: aktor = lingkaran, use case = stadium,
> batas sistem = `subgraph`.

## Diagram

```mermaid
flowchart LR
    Pengguna((Pengguna))
    ESP32((Perangkat ESP32))
    OS((Android OS))
    FB((Firebase RTDB))

    subgraph Sistem["Aplikasi FireGuard IoT (com.fireguard.iot)"]
        UC01(["Melihat dashboard pemantauan"])
        UC02(["Melihat status koneksi Firebase"])
        UC03(["Melihat status perangkat ONLINE / OFFLINE"])
        UC04(["Melihat kadar asap dan klasifikasinya"])
        UC05(["Melihat status sensor api"])
        UC06(["Mengaktifkan / menonaktifkan sistem"])
        UC07(["Menjalankan uji alarm dan sirene"])
        UC08(["Membuka halaman Izin dan Pengaturan"])
        UC09(["Mengaktifkan izin notifikasi"])
        UC10(["Mengaktifkan izin notifikasi layar penuh"])
        UC11(["Mengaktifkan izin pop-up / overlay"])
        UC12(["Menonaktifkan optimasi baterai"])
        UC13(["Mengaktifkan autostart MIUI / HyperOS"])
        UC14(["Membuka Info Aplikasi"])
        UC15(["Menerima alarm kebakaran otomatis"])
        UC16(["Menyenyapkan alarm di HP"])
        UC17(["Mematikan alarm dan menonaktifkan alat"])
        UC18(["Menjalankan ulang pemantauan otomatis"])
    end

    Pengguna --> UC01
    Pengguna --> UC02
    Pengguna --> UC03
    Pengguna --> UC04
    Pengguna --> UC05
    Pengguna --> UC06
    Pengguna --> UC07
    Pengguna --> UC08
    Pengguna --> UC09
    Pengguna --> UC10
    Pengguna --> UC11
    Pengguna --> UC12
    Pengguna --> UC13
    Pengguna --> UC14
    Pengguna --> UC16
    Pengguna --> UC17

    ESP32 --> UC15
    FB --> UC15
    FB --> UC01
    FB --> UC06
    FB --> UC17
    OS --> UC09
    OS --> UC10
    OS --> UC11
    OS --> UC12
    OS --> UC13
    OS --> UC18

    UC09 -.->|"«extend»"| UC08
    UC10 -.->|"«extend»"| UC08
    UC11 -.->|"«extend»"| UC08
    UC12 -.->|"«extend»"| UC08
    UC13 -.->|"«extend»"| UC08
    UC14 -.->|"«extend»"| UC08
```

## Aktor

| Aktor | Jenis | Keterangan di kode |
|---|---|---|
| Pengguna | Aktor utama | Pemilik HP yang membuka `MainActivity`, `SettingsActivity`, dan berinteraksi dengan `AlarmActivity`. |
| Perangkat ESP32 | Aktor pendukung | Menulis `sistem_aktif`, `kadar_asap`, `terdeteksi_api`, `status_bahaya`, `last_update` ke node `/device`. |
| Firebase RTDB | Sistem eksternal | Sumber data real-time `FirebaseData.device()` dan `/.info/connected`. |
| Android OS | Sistem eksternal | Menyediakan izin runtime, halaman Settings, notifikasi, full-screen intent, dan Autostart MIUI. |

## Pemetaan use case ke implementasi

| Use case | Layar / komponen | Metode / sumber aktual |
|---|---|---|
| UC01 Melihat dashboard | `MainActivity` | `onCreate()` → `bindViews()`, `renderDashboard()` |
| UC02 Status koneksi | `MainActivity` | listener `/.info/connected` → `setConnectionState()` |
| UC03 Status perangkat | `MainActivity` | `updateDeviceStatusLine()` dengan ambang `20_000 ms` dari `SystemClock.elapsedRealtime()` |
| UC04 Kadar asap | `MainActivity` | `smokeValue` 0–4095, ambang `> 2000` BAHAYA, `>= 1500` WASPADA, sisanya NORMAL |
| UC05 Sensor api | `MainActivity` | `flameDetected` → `R.string.flame_detected` / `flame_safe` |
| UC06 Aktif / nonaktif | `MainActivity` | `setupSwitch()` → `deviceRef.child("sistem_aktif").setValue()` |
| UC07 Uji alarm | `MainActivity` | `setupTestAlarmButton()` → `ensureAlarmPermissions()` → `AlarmActivity` dengan `EXTRA_TEST` |
| UC08 Halaman izin dan ringkasan | `SettingsActivity` | `refreshRows()`, `tv_settings_summary`, status `AKTIF` / `BELUM AKTIF` / `ATUR` / `OTOMATIS` / `BUKA` |
| UC09 Izin notifikasi | `SettingsActivity` | `handleNotificationClick()` → dialog `POST_NOTIFICATIONS` (API 33+) atau `PermissionHelper.openAppNotificationSettings()` |
| UC10 Full-screen intent | `SettingsActivity` | `PermissionHelper.openFullScreenIntentSettings()` (Android 14+) |
| UC11 Overlay | `SettingsActivity` | `PermissionHelper.openOverlaySettings()` |
| UC12 Baterai | `SettingsActivity` | `PermissionHelper.openBatterySettings()` |
| UC13 Autostart | `SettingsActivity` | `PermissionHelper.openAutostartSettings()` (4 komponen `com.miui.securitycenter`) |
| UC14 Info aplikasi | `SettingsActivity` | `PermissionHelper.openAppDetails()` |
| UC15 Alarm otomatis | `FireMonitorService` | `attachListener()` → `launchAlarm()` bila `status_bahaya` dan `sistem_aktif` bernilai true |
| UC16 Senyapkan alarm | `AlarmActivity` | tombol `btn_silence` → `AlarmState.setMuted(true)`, `SirenPlayer.stop()` |
| UC17 Matikan alarm + alat | `AlarmActivity` | `disableDeviceAndStop()` → `updateChildren()` `sistem_aktif=false`, `status_bahaya=false` |
| UC18 Pemantauan otomatis | `FireGuardReceiver` | `BOOT_COMPLETED`, `QUICKBOOT_POWERON`, `MY_PACKAGE_REPLACED`, `RESTART_MONITOR` |

## Catatan

- Aplikasi tidak memiliki autentikasi/login. Firebase RTDB diakses langsung
  dengan rules demo `device: .read/.write = true`, sehingga tidak ada aktor
  "Admin" atau use case "Login".
- `last_update` dari alat tidak dipakai untuk status ONLINE/OFFLINE; status
  dihitung dari waktu data terakhir diterima aplikasi.
- Semua use case pengaturan mengarah ke halaman Settings bawaan HP, bukan
  dialog di dalam aplikasi.
