# 04 — Sequence Diagram FireGuard IoT

Sequence diagram berikut menggambarkan interaksi nyata antar objek. Karena
proyek tidak memakai ViewModel/Repository, rantai yang diminta
**UI → ViewModel → Repository → API/Database** dipetakan sebagai:

| Peran konseptual | Kelas aktual |
|---|---|
| UI / View | `MainActivity`, `SettingsActivity`, `AlarmActivity` |
| ViewModel | *tidak ada* — state disimpan langsung sebagai field Activity/Service |
| Repository | `FirebaseData` (singleton, static) |
| API / Database | Firebase Realtime Database via `DatabaseReference`, `ValueEventListener`, `DataSnapshot` |
| Lapisan latar belakang | `FireMonitorService` + `FireGuardReceiver` |

## 1. Inisialisasi dashboard dan pemantauan real-time

```mermaid
sequenceDiagram
    autonumber
    actor U as Pengguna
    participant MA as MainActivity
    participant FD as FirebaseData
    participant DB as DatabaseReference
    participant FB as Firebase RTDB
    participant FS as FireMonitorService

    U->>MA: Buka aplikasi
    MA->>MA: onCreate(), bindViews()
    MA->>MA: setupSwitch(), setupTestAlarmButton(), setupSettingsButton()
    MA->>FD: device()
    FD->>FD: get() lalu getInstance()
    FD->>DB: getReference("device")
    DB-->>MA: DatabaseReference deviceRef
    MA->>DB: addValueEventListener(deviceListener)
    DB->>FB: Berlangganan /device
    MA->>DB: addValueEventListener(connectionListener)
    DB->>FB: Berlangganan /.info/connected
    MA->>MA: renderDashboard()
    MA->>MA: onStart()
    MA->>FS: startForegroundService()
    MA->>MA: ticker.post(tick) tiap 1000 ms

    FB-->>DB: Snapshot /device berubah
    DB-->>MA: onDataChange(snapshot)
    MA->>MA: baca sistem_aktif, kadar_asap, terdeteksi_api
    MA->>MA: clamp kadar_asap 0..4095
    MA->>MA: lastDataElapsed = SystemClock.elapsedRealtime()
    MA->>MA: renderDashboard()
    MA->>MA: updateDeviceStatusLine()

    loop Setiap 1000 ms
        MA->>MA: selisih elapsedRealtime
        alt selisih <= 20 detik
            MA->>U: "Perangkat ONLINE"
        else lebih dari 20 detik
            MA->>U: "Perangkat OFFLINE"
        end
    end

    FB-->>DB: Snapshot /.info/connected
    DB-->>MA: onDataChange(true/false)
    MA->>U: Badge TERHUBUNG / TERPUTUS
```

## 2. Mengaktifkan atau menonaktifkan sistem

```mermaid
sequenceDiagram
    autonumber
    actor U as Pengguna
    participant MA as MainActivity
    participant DB as DatabaseReference
    participant FB as Firebase RTDB

    U->>MA: Ketuk MaterialSwitch switch_system
    MA->>MA: cek bindingSwitch
    alt bindingSwitch true
        MA-->>MA: abaikan, ini render UI
    else bindingSwitch false
        MA->>MA: systemActive = isChecked
        MA->>MA: renderDashboard()
        MA->>DB: child("sistem_aktif").setValue(isChecked)
        DB->>FB: Tulis /device/sistem_aktif
        alt Berhasil
            FB-->>DB: Task sukses
            DB-->>MA: callback sukses
            MA->>U: Dashboard menampilkan status baru
        else Gagal
            FB-->>DB: Task gagal
            DB-->>MA: addOnFailureListener
            MA->>U: Toast "Gagal mengirim perintah ke Firebase"
        end
    end
```

## 3. Pemantauan latar belakang dan alarm otomatis

```mermaid
sequenceDiagram
    autonumber
    participant FB as Firebase RTDB
    participant FS as FireMonitorService
    participant AS as AlarmState
    participant NM as NotificationManager
    participant AA as AlarmActivity
    participant SP as SirenPlayer

    Note over FS: Service berjalan foreground tipe dataSync
    FS->>FB: addValueEventListener(/device)
    FB-->>FS: onDataChange(snapshot)
    FS->>FS: baca sistem_aktif, status_bahaya, kadar_asap, terdeteksi_api
    alt sistem_aktif false atau status_bahaya false
        FS->>AS: reset()
        FS->>NM: cancel(NOTIF_ID_ALARM)
    else Kondisi bahaya aktif
        FS->>AS: isAlarmVisible(), isMuted()
        alt Alarm sudah tampil atau sudah disenyapkan
            FS-->>FS: berhenti, tidak meluncurkan ulang
        else Belum ada alarm
            FS->>FS: cek lastAlarmLaunch, minimal 15000 ms
            FS->>NM: notify(NOTIF_ID_ALARM, fullScreenIntent)
            FS->>AA: startActivity(AlarmActivity + EXTRA_SMOKE/EXTRA_FLAME)
            AA->>AS: setAlarmVisible(true), setMuted(false)
            AA->>AA: configureLockScreenBehaviour()
            AA->>SP: new SirenPlayer(context)
            AA->>SP: start()
            SP->>SP: forceAlarmVolume(), AudioTrack.play()
            AA->>AA: vibrator.vibrate(pattern, 0)
            AA->>FB: addValueEventListener(/device)
            FB-->>AA: onDataChange
            AA->>AA: updateCause(smoke, flame)
            alt testMode false dan status_bahaya/sistem_aktif jadi false
                AA->>AA: finish()
            end
        end
    end
```

## 4. Membuka halaman izin dan mengubah izin di Settings HP

```mermaid
sequenceDiagram
    autonumber
    actor U as Pengguna
    participant MA as MainActivity
    participant SA as SettingsActivity
    participant PH as PermissionHelper
    participant OS as Android Settings
    participant PM as PackageManager

    U->>MA: Ketuk ikon gear btn_settings
    MA->>SA: startActivity(SettingsActivity)
    SA->>SA: onCreate(), addNotificationRow s.d. addAppInfoRow
    SA->>SA: onResume()
    SA->>PH: notificationAllowed(), canUseFullScreenIntent(), canDrawOverlays(), isIgnoringBatteryOptimizations()
    PH->>PM: checkSelfPermission / areNotificationsEnabled / canDrawOverlays
    PM-->>PH: hasil izin
    PH-->>SA: status tiap baris
    SA->>SA: refreshRows() dan applyStatus()
    SA->>U: Ringkasan "x dari y izin wajib sudah aktif"

    U->>SA: Ketuk baris izin
    alt Izin notifikasi
        alt API 33+ dan belum diberikan
            SA->>OS: requestPermissions(POST_NOTIFICATIONS)
            OS-->>SA: onRequestPermissionsResult()
            SA->>SA: refreshRows()
        else Sudah diberikan atau API lebih lama
            SA->>PH: openAppNotificationSettings(context)
            PH->>OS: ACTION_APP_NOTIFICATION_SETTINGS
        end
    else Full-screen intent
        alt Android 14+
            SA->>PH: openFullScreenIntentSettings(context)
            PH->>OS: ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
        else Android lebih lama
            SA->>U: Toast "izin otomatis, tidak ada pengaturan tambahan"
        end
    else Overlay
        SA->>PH: openOverlaySettings(context)
        PH->>OS: ACTION_MANAGE_OVERLAY_PERMISSION
    else Baterai
        SA->>PH: openBatterySettings(context)
        PH->>OS: ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
    else Autostart MIUI
        SA->>PH: openAutostartSettings(context)
        PH->>OS: 4 komponen com.miui.securitycenter
    else Info Aplikasi
        SA->>PH: openAppDetails(context)
        PH->>OS: ACTION_APPLICATION_DETAILS_SETTINGS
    end

    U->>SA: Kembali ke halaman izin
    SA->>SA: onResume() lalu refreshRows()
    SA->>U: Status baris diperbarui
```

## 5. Uji alarm dan sirene dari dashboard

```mermaid
sequenceDiagram
    autonumber
    actor U as Pengguna
    participant MA as MainActivity
    participant PH as PermissionHelper
    participant AA as AlarmActivity
    participant SP as SirenPlayer
    participant FB as Firebase RTDB

    U->>MA: Ketuk btn_test_alarm
    MA->>MA: ensureAlarmPermissions()
    alt POST_NOTIFICATIONS belum diberikan
        MA->>U: requestNotificationPermission() + Toast
    else Full-screen intent belum aktif
        MA->>PH: openFullScreenIntentSettings()
        PH-->>U: Halaman Settings HP
    else Overlay belum aktif
        MA->>PH: openOverlaySettings()
        PH-->>U: Toast dan halaman Settings HP
    end
    MA->>AA: startActivity(EXTRA_TEST true, EXTRA_SMOKE, EXTRA_FLAME true)
    AA->>AA: testMode = true
    AA->>AA: configureLockScreenBehaviour()
    AA->>AA: updateCause(smoke, flame)
    AA->>AA: startPulseAnimation()
    AA->>SP: start()
    SP-->>U: Sirene 800-1400 Hz dan volume alarm maksimum
    AA->>AA: vibrator waveform berulang
    AA->>FB: addValueEventListener(/device)
    U->>AA: Matikan alarm dan nonaktifkan alat
    AA->>FB: updateChildren(sistem_aktif false, status_bahaya false)
    AA->>SP: stop()
    AA->>AA: AlarmState.reset(), finish()
```

## 6. Interaksi layar alarm: senyapkan atau nonaktifkan alat

```mermaid
sequenceDiagram
    autonumber
    actor U as Pengguna
    participant AA as AlarmActivity
    participant AS as AlarmState
    participant SP as SirenPlayer
    participant NM as NotificationManager
    participant FB as Firebase RTDB

    U->>AA: Ketuk btn_silence
    AA->>AS: setMuted(true)
    AA->>SP: stop()
    SP->>SP: track.pause(), flush(), release()
    AA->>AA: vibrator.cancel()
    AA->>NM: cancel(NOTIF_ID_ALARM)
    AA->>U: Tombol menjadi "HP DISENYAPKAN" dan disabled

    U->>AA: Ketuk btn_disable_all
    AA->>SP: stop()
    AA->>NM: cancel(NOTIF_ID_ALARM)
    AA->>FB: updateChildren(sistem_aktif false, status_bahaya false)
    FB-->>AA: Task selesai
    AA->>AS: reset()
    AA->>AA: finish()
    AA->>AA: onDestroy(), stopAlarmFeedback()

    alt Pengguna menekan tombol back
        AA->>AA: cek silenced
        alt Belum disenyapkan
            AA->>AA: btnSilence.performClick()
        end
        AA->>AA: super.onBackPressed()
        AA->>AA: onDestroy(), setAlarmVisible(false)
    end
```

## 7. Pemantauan dijalankan ulang setelah task ditutup atau HP reboot

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android OS
    participant FS as FireMonitorService
    participant AM as AlarmManager
    participant FR as FireGuardReceiver
    participant FB as Firebase RTDB

    OS->>FS: onTaskRemoved(rootIntent)
    FS->>AM: set(ELAPSED_REALTIME_WAKEUP, now + 2000 ms)
    AM->>FR: Broadcast ACTION_RESTART_MONITOR
    FR->>FS: startForegroundService(FireMonitorService)
    FS->>FS: onCreate(), createChannels(), startForegroundSafely()
    FS->>FB: addValueEventListener(/device)
    FS-->>OS: onStartCommand() mengembalikan START_STICKY

    alt HP dinyalakan ulang atau aplikasi diperbarui
        OS->>FR: BOOT_COMPLETED / QUICKBOOT_POWERON / MY_PACKAGE_REPLACED
        FR->>FS: startForegroundService(FireMonitorService)
        FS->>FB: addValueEventListener(/device)
    end
```
