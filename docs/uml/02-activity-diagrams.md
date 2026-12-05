# 02 — Activity Diagram FireGuard IoT

Mermaid tidak menyediakan tipe *activity diagram* khusus, sehingga setiap alur
digambarkan dengan `flowchart` yang memakai semantik aktivitas: node aksi,
belah ketupat untuk keputusan, dan cabang `Ya` / `Tidak`.

Diagram di bawah mengikuti metode dan urutan pemanggilan yang benar-benar ada
di kode.

## 1. Alur masuk aplikasi dan onboarding izin

Sumber: `MainActivity.onCreate()`, `onStart()`, `onResume()`,
`maybeShowPermissionOnboarding()`, `requestNotificationPermission()`.

```mermaid
flowchart TD
    A([Mulai]) --> B["MainActivity.onCreate()"]
    B --> C["bindViews()"]
    C --> D["setupSwitch()"]
    D --> E["setupTestAlarmButton()"]
    E --> F["setupSettingsButton()"]
    F --> G["attachRealtimeListeners()"]
    G --> H["renderDashboard()"]
    H --> I["onStart()"]
    I --> J["startMonitoringService()"]
    J --> K["ticker.post(tick) tiap 1000 ms"]
    K --> L["onResume()"]
    L --> M["updateSettingsButton()"]
    M --> N{"permissionsReady() ?"}
    N -->|"Ya"| O["requestNotificationPermission()"]
    N -->|"Tidak"| P{"prefs permission_onboarding_shown ?"}
    P -->|"Sudah"| O
    P -->|"Belum"| Q["set prefs = true"]
    Q --> R["Tampilkan MaterialAlertDialog onboarding"]
    R --> S{"Pilihan pengguna"}
    S -->|"Atur Sekarang"| T["openSettingsScreen()"]
    S -->|"Nanti Saja"| O
    T --> U["SettingsActivity"]
    O --> V["Dashboard aktif"]
    V --> W([Selesai])
```

## 2. Alur pemantauan real-time di dashboard

Sumber: `attachRealtimeListeners()`, `renderDashboard()`,
`updateDeviceStatusLine()`, `onDataChange()`.

```mermaid
flowchart TD
    A([Listener terpasang]) --> B{"onDataChange / onCancelled ?"}
    B -->|"onDataChange"| C["Baca sistem_aktif, kadar_asap, terdeteksi_api"]
    C --> D["systemActive = toBoolean(sistem_aktif)"]
    D --> E["smokeValue = clamp toInt(kadar_asap), 0..4095"]
    E --> F["flameDetected = toBoolean(terdeteksi_api)"]
    F --> G["hasDeviceData = true"]
    G --> H["lastDataElapsed = SystemClock.elapsedRealtime()"]
    H --> I["renderDashboard()"]
    I --> J["updateDeviceStatusLine()"]
    J --> K{"smokeValue > 2000 ?"}
    K -->|"Ya"| L["Badge BAHAYA ASAP, progress merah"]
    K -->|"Tidak"| M{"smokeValue >= 1500 ?"}
    M -->|"Ya"| N["Badge WASPADA, progress kuning"]
    M -->|"Tidak"| O["Badge NORMAL, progress hijau"]
    L --> P["Perbarui status api dan status sistem"]
    N --> P
    O --> P
    P --> Q["Ticker 1000 ms: selisih elapsedRealtime"]
    Q --> R{"selisih <= 20 detik ?"}
    R -->|"Ya"| S["Perangkat ONLINE"]
    R -->|"Tidak"| T["Perangkat OFFLINE"]
    S --> U([Selesai])
    T --> U
    B -->|"onCancelled"| V["setConnectionState(false)"]
    V --> U
```

Catatan: nilai awal `smokeValue = 0`, `systemActive = true`, dan
`hasDeviceData = false` sehingga layar menampilkan "Menunggu data perangkat…"
sampai snapshot pertama tiba.

## 3. Alur mengaktifkan / menonaktifkan sistem

Sumber: `setupSwitch()`, `renderDashboard()`.

```mermaid
flowchart TD
    A([Pengguna mengetuk sakelar]) --> B{"bindingSwitch == true ?"}
    B -->|"Ya"| C([Diabaikan, ini pembaruan UI])
    B -->|"Tidak"| D["systemActive = isChecked"]
    D --> E["renderDashboard()"]
    E --> F["deviceRef.child('sistem_aktif').setValue(isChecked)"]
    F --> G{"Hasil penulisan"}
    G -->|"Berhasil"| H([Status tersimpan di Firebase])
    G -->|"Gagal"| I["Toast toast_control_failed"]
    I --> H
```

## 4. Alur monitoring latar belakang dan alarm otomatis

Sumber: `FireMonitorService.onCreate()`, `attachListener()`, `launchAlarm()`,
`AlarmActivity.attachRealtimeDetails()`.

```mermaid
flowchart TD
    A([FireMonitorService dimulai]) --> B["onCreate()"]
    B --> C["createChannels(): fireguard_monitor dan fireguard_alarm"]
    C --> D["startForegroundSafely()"]
    D --> E["attachListener() ke /device"]
    E -->     F["onDataChange(snapshot)"]

    F --> G["Baca sistem_aktif, status_bahaya, kadar_asap, terdeteksi_api"]
    G --> H{"sistem_aktif DAN status_bahaya ?"}
    H -->|"Tidak"| I["AlarmState.reset()"]
    I --> J["cancelAlarmNotification()"]
    J --> K([Menunggu data berikutnya])
    H -->|"Ya"| L{"AlarmState.isAlarmVisible() atau isMuted() ?"}
    L -->|"Ya"| K
    L -->|"Tidak"| M{"now - lastAlarmLaunch < 15000 ms ?"}
    M -->|"Ya"| K
    M -->|"Tidak"| N["lastAlarmLaunch = now"]
    N --> O["launchAlarm(smoke, flame)"]
    O --> P["Buat notifikasi channel alarm + setFullScreenIntent"]
    P --> Q["startActivity(AlarmActivity)"]
    Q --> R["AlarmActivity.onCreate()"]
    R --> S["AlarmState.setAlarmVisible(true), setMuted(false)"]
    S --> T["SirenPlayer.start() dan vibrator waveform"]
    T --> U["attachRealtimeDetails()"]
    U --> V{"testMode == false DAN status_bahaya/sistem_aktif berubah false ?"}
    V -->|"Ya"| W["finish()"]
    V -->|"Tidak"| X([Layar alarm tetap tampil])
    W --> K
```

Bila `startActivity()` gagal (pembatasan OEM), alarm tetap diandalkan lewat
notifikasi `setFullScreenIntent(..., true)` dan diarahkan ke `AlarmActivity`.

## 5. Alur mengelola izin di SettingsActivity

Sumber: `SettingsActivity.onCreate()`, `add*Row()`, `onResume()`,
`refreshRows()`, `applyStatus()`, `handleNotificationClick()`.

```mermaid
flowchart TD
    A([Pengguna mengetuk ikon gear]) --> B["MainActivity.openSettingsScreen()"]
    B --> C["SettingsActivity.onCreate()"]
    C --> D["addNotificationRow s.d. addAppInfoRow"]
    D --> E["onResume()"]
    E --> F["refreshRows() untuk 6 baris"]
    F --> G["Hitung izin wajib: notifikasi, full-screen, overlay, baterai"]
    G --> H{"Semua izin wajib AKTIF ?"}
    H -->|"Ya"| I["Ringkasan settings_all_ready warna emerald"]
    H -->|"Tidak"| J["Ringkasan 'x dari y izin wajib sudah aktif'"]
    I --> K{"Baris diketuk"}
    J --> K
    K -->|"Notifikasi"| L{"API >= 33 dan POST_NOTIFICATIONS belum diberikan ?"}
    L -->|"Ya"| M["requestPermissions POST_NOTIFICATIONS"]
    L -->|"Tidak"| N["openAppNotificationSettings()"]
    K -->|"Full-screen"| O{"Android 14+ ?"}
    O -->|"Tidak"| P["Toast settings_toast_fullscreen_auto"]
    O -->|"Ya"| Q["openFullScreenIntentSettings()"]
    K -->|"Overlay"| R["openOverlaySettings()"]
    K -->|"Baterai"| S["openBatterySettings()"]
    K -->|"Autostart"| T["openAutostartSettings()"]
    K -->|"Info Aplikasi"| U["openAppDetails()"]
    M --> V["Pengguna kembali ke aplikasi"]
    N --> V
    Q --> V
    R --> V
    S --> V
    T --> V
    U --> V
    P --> V
    V --> W["onResume() memanggil refreshRows() lagi"]
    W --> E
```

## 6. Alur interaksi layar alarm

Sumber: `AlarmActivity.onCreate()`, `setupButtons()`,
`disableDeviceAndStop()`, `onBackPressed()`, `onDestroy()`.

```mermaid
flowchart TD
    A([AlarmActivity dibuka]) --> B["onCreate()"]
    B --> C["AlarmState.setAlarmVisible(true) dan setMuted(false)"]
    C --> D["configureLockScreenBehaviour()"]
    D --> E["updateCause(smoke, flame)"]
    E --> F["startPulseAnimation()"]
    F --> G["startAlarmFeedback(): SirenPlayer + Vibrator"]
    G --> H["attachRealtimeDetails()"]
    H --> I["setupButtons()"]
    I --> J{"Aksi pengguna"}
    J -->|"Senyapkan HP saja"| K["AlarmState.setMuted(true)"]
    K --> L["stopAlarmFeedback(), cancelAlarmNotification()"]
    L --> M["Tombol menjadi btn_silenced dan disabled"]
    J -->|"Matikan alarm dan nonaktifkan alat"| N["stopAlarmFeedback(), cancelAlarmNotification()"]
    N --> O["updateChildren: sistem_aktif=false, status_bahaya=false"]
    O --> P["AlarmState.reset() lalu finish()"]
    J -->|"Tombol back"| Q{"sudah silenced ?"}
    Q -->|"Belum"| R["btnSilence.performClick()"]
    Q -->|"Sudah"| S["super.onBackPressed()"]
    R --> S
    M --> T([Alarm tetap tampil, sirene berhenti])
    S --> U["onDestroy(): stopAlarmFeedback, remove listener, setAlarmVisible(false)"]
    P --> U
```

## 7. Alur pemantauan dijalankan ulang otomatis

Sumber: `MainActivity.startMonitoringService()`,
`FireMonitorService.onTaskRemoved()`, `FireGuardReceiver.onReceive()`,
`AndroidManifest.xml`.

```mermaid
flowchart TD
    A([Pemicu]) --> B{"Jenis pemicu"}
    B -->|"Aplikasi dibuka"| C["startForegroundService(FireMonitorService)"]
    B -->|"BOOT_COMPLETED / QUICKBOOT_POWERON / MY_PACKAGE_REPLACED"| D["FireGuardReceiver.onReceive()"]
    B -->|"Task di-swipe dari Recent Apps"| E["FireMonitorService.onTaskRemoved()"]
    E --> F["AlarmManager.set ELAPSED_REALTIME_WAKEUP +2000 ms"]
    F --> G["Broadcast ACTION_RESTART_MONITOR"]
    G --> D
    D --> H{"SDK >= 26 ?"}
    H -->|"Ya"| C
    H -->|"Tidak"| I["startService(FireMonitorService)"]
    C --> J["FireMonitorService.onCreate()"]
    I --> J
    J --> K["START_STICKY pada onStartCommand()"]
    K --> L([Pemantauan aktif kembali])
```
