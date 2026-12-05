# FireGuard IoT

Aplikasi Android pemantau kebakaran yang menampilkan kadar asap dan status sensor
api dari perangkat ESP32 secara real-time, lalu membunyikan alarm layar penuh
otomatis ketika terdeteksi bahaya — walaupun aplikasi sedang ditutup atau HP
terkunci.

- **Package / applicationId:** `com.fireguard.iot`
- **Versi:** 1.4 (`versionCode 5`)
- **Bahasa:** Java 17, Android native (Activity + layout XML)
- **Backend:** Firebase Realtime Database langsung dari HP (tanpa server perantara)

## Fitur

| Fitur | Keterangan |
|---|---|
| Dashboard real-time | Badge koneksi (TERHUBUNG/TERPUTUS), status perangkat (ONLINE/OFFLINE), kadar asap MQ-2, dan status sensor api KY-026. |
| Sakelar siaga | Menulis `sistem_aktif` ke Firebase untuk mengaktifkan atau menghentikan pemantauan alat. |
| Alarm otomatis | `FireMonitorService` memantau `/device` di latar belakang dan membuka `AlarmActivity` layar penuh saat `status_bahaya` dan `sistem_aktif` bernilai `true`. |
| Alarm tetap hidup | Foreground service, receiver boot, dan `AlarmManager` menjaga pemantauan tetap berjalan setelah aplikasi di-swipe atau HP di-reboot. |
| Sirene & getaran | Sirene dua nada 800–1400 Hz dibangkitkan dengan `AudioTrack`, volume alarm dipaksa naik, dan pola getar berulang. |
| Halaman izin | Enam baris izin (notifikasi, full-screen intent, pop-up, baterai, autostart MIUI/HyperOS, Info Aplikasi) dengan status ✔/✖. |
| Uji alarm | Tombol simulasi layar darurat untuk keperluan demo/presentasi. |

## Cara kerja

Tidak ada backend sendiri: perangkat ESP32 menulis data sensor ke node `/device`,
aplikasi mendengarkan node yang sama lewat `ValueEventListener`, dan aplikasi
menulis balik perintah `sistem_aktif` / `status_bahaya`.

```mermaid
flowchart LR
    ESP["ESP32<br/>MQ-2 + KY-026"] -->|tulis /device| FB[("Firebase RTDB")]
    FB -->|ValueEventListener| APP["Aplikasi Android<br/>com.fireguard.iot"]
    APP -->|sistem_aktif, status_bahaya| FB
    APP --> UI["MainActivity<br/>dashboard"]
    APP --> SET["SettingsActivity<br/>halaman izin"]
    APP --> SVC["FireMonitorService<br/>foreground service"]
    SVC --> AL["AlarmActivity<br/>layar darurat"]
    RC["FireGuardReceiver<br/>boot / restart"] --> SVC
```

**Ambang status asap** (nilai ADC MQ-2, di-*clamp* 0–4095):

| Nilai | Status |
|---|---|
| `> 2000` | BAHAYA ASAP |
| `1500 – 2000` | WASPADA |
| `< 1500` | NORMAL |
| sistem nonaktif | NONAKTIF |

Status **Perangkat ONLINE/OFFLINE** dihitung dari waktu data terakhir diterima
HP (ambang **20 detik**), bukan dari field `last_update`.

## Model data `/device`

| Field | Tipe | Arah | Keterangan |
|---|---|---|---|
| `sistem_aktif` | boolean | baca/tulis | Sakelar siaga; ditulis `MainActivity` dan `AlarmActivity`. |
| `kadar_asap` | number 0–4095 | baca | Nilai ADC sensor MQ-2. |
| `terdeteksi_api` | boolean | baca | Status sensor api KY-026. |
| `status_bahaya` | boolean | baca/tulis | Pemicu alarm; direset ke `false` oleh `AlarmActivity`. |
| `last_update` | number detik | tidak dipakai | Ditulis alat, tidak dibaca aplikasi. |

## Kebutuhan

- Android Studio (Ladybug atau lebih baru) dengan **JDK 17**
- Android SDK **34** (build tools 34.0.0)
- Gradle wrapper 8.14.7 dan Android Gradle Plugin 8.6.1 (sudah disertakan)
- Perangkat/emulator **Android 7.0 (API 24)** ke atas
- Proyek Firebase dengan Realtime Database

## Cara build dan menjalankan

1. Clone repositori lalu buka foldernya di Android Studio.
2. Siapkan berkas Firebase (tidak disertakan di repositori ini):
   - Buat proyek Firebase dan aplikasi Android dengan package `com.fireguard.iot`.
   - Unduh `google-services.json` dan letakkan di `app/google-services.json`.
   - Aktifkan **Realtime Database** dan sesuaikan aturan aksesnya.
3. Sesuaikan URL database bila memakai proyek Firebase sendiri. URL saat ini
   berada di `FirebaseData.DATABASE_URL` dan di `firebase_url` pada
   `google-services.json`.
4. Build lewat Android Studio, atau dari terminal:

   ```bash
   ./gradlew assembleDebug          # APK debug di app/build/outputs/apk/debug/
   ./gradlew installDebug           # pasang ke perangkat yang terhubung
   ```

5. Untuk build release, buat `keystore.properties` di root proyek (berkas ini
   tidak ikut di-commit):

   ```properties
   storeFile=keystore/fireguard.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```

   Tanpa berkas tersebut, build release tetap berjalan tetapi tanpa tanda tangan
   rilis.

### Menjalankan uji alarm

Buka dashboard lalu ketuk **Uji Alarm & Sirene**. Aplikasi membuka
`AlarmActivity` dengan nilai asap simulasi (2450 bila data sensor belum masuk),
tanpa mengubah data di Firebase.

## Izin Android

Dideklarasikan di `AndroidManifest.xml`: `INTERNET`, `ACCESS_NETWORK_STATE`,
`POST_NOTIFICATIONS`, `SYSTEM_ALERT_WINDOW`, `USE_FULL_SCREEN_INTENT`,
`WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `VIBRATE`,
`RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`,
`MODIFY_AUDIO_SETTINGS`.

Agar alarm tetap muncul saat aplikasi ditutup atau HP terkunci, pengguna perlu
mengaktifkan izin notifikasi, full-screen intent (Android 14+), pop-up/overlay,
dan mengecualikan aplikasi dari optimasi baterai. Pada perangkat Redmi/Poco
(MIUI/HyperOS) izin **Autostart** juga wajib aktif — semuanya bisa dibuka dari
halaman **Izin & Pengaturan** di dalam aplikasi.

## Struktur proyek

```
app/src/main/java/com/fireguard/iot/
├── MainActivity.java        # dashboard, sakelar siaga, tombol uji alarm
├── SettingsActivity.java    # halaman izin & pengaturan alarm
├── AlarmActivity.java       # layar darurat, senyapkan, nonaktifkan alat
├── FireMonitorService.java  # foreground service pemantau /device
├── FireGuardReceiver.java   # restart service: boot, update, task ditutup
├── FirebaseData.java        # akses tunggal ke Firebase RTDB + konversi tipe
├── AlarmState.java          # status global alarm (tampil / disenyapkan)
├── SirenPlayer.java         # sirene AudioTrack 800–1400 Hz
└── PermissionHelper.java    # cek izin + intent ke Settings Android/MIUI

app/src/main/res/            # layout, drawable, warna, tema, string (Bahasa Indonesia)
docs/uml/                    # dokumentasi UML (use case, activity, class, sequence)
docs/presentasi/             # dokumen tanya-jawab presentasi (HTML + PDF)
```

## Dokumentasi

- **UML:** [`docs/uml/README.md`](docs/uml/README.md) — use case, 7 activity
  diagram, class diagram, 7 sequence diagram, plus hasil render
  [`FireGuard-IoT-UML.pdf`](docs/uml/FireGuard-IoT-UML.pdf).
- **Tanya-jawab presentasi:** [`docs/presentasi/`](docs/presentasi) — 82
  pertanyaan beserta jawaban dalam format HTML dan PDF.

## Batasan yang diketahui

- Aturan keamanan Firebase masih terbuka untuk pengembangan; belum ada
  autentikasi pengguna.
- Tidak ada lapisan ViewModel/Repository, pengujian otomatis, maupun caching
  lokal — status hanya berasal dari Firebase saat terhubung.
- Penjadwalan alarm memakai `AlarmManager` non-exact, sehingga waktu restart
  pemantauan dapat bergeser beberapa detik.
- Perilaku OEM (MIUI/HyperOS) yang membatasi autostart atau full-screen intent
  tidak dapat dijamin sepenuhnya dari kode aplikasi.
