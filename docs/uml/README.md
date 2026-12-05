# Dokumentasi UML — FireGuard IoT

Dokumentasi ini dibuat dari pembacaan langsung seluruh kode sumber proyek
Android **FireGuard IoT** (`com.fireguard.iot`) versi **1.4 (versionCode 5)**.
Semua nama kelas, metode, konstanta, field Firebase, dan alur mengikuti kode
aktual di `app/src/main/java/com/fireguard/iot/`.

## Daftar diagram

| No | File | Isi |
|---|---|---|
| 1 | [01-use-case.md](01-use-case.md) | Use case diagram: aktor, fitur dashboard, izin, alarm, dan pemantauan otomatis. |
| 2 | [02-activity-diagrams.md](02-activity-diagrams.md) | 7 activity diagram: onboarding, monitoring real-time, sakelar sistem, alarm otomatis, halaman izin, interaksi alarm, restart monitoring. |
| 3 | [03-class-diagram.md](03-class-diagram.md) | Class diagram lengkap: 9 kelas aplikasi, atribut, tipe data, method, relasi, dan model data `/device`. |
| 4 | [04-sequence-diagrams.md](04-sequence-diagrams.md) | 7 sequence diagram: UI → `FirebaseData` → Firebase RTDB, service latar belakang, izin, dan aksi alarm. |
| 5 | `README.md` | Ringkasan arsitektur dan indeks ini. |

## Ringkasan arsitektur

FireGuard IoT adalah aplikasi pemantau kebakaran berbasis Android native
(Java) yang membaca dan menulis node `/device` pada Firebase Realtime Database.
Tidak ada backend perantara: HP terhubung langsung ke Firebase, sementara
perangkat ESP32 (MQ-2 dan KY-026) menulis data sensor ke node yang sama.

```mermaid
flowchart LR
    ESP32["Perangkat ESP32<br/>MQ-2 + KY-026"] -->|"tulis /device"| FB[("Firebase RTDB<br/>fireguard-iot-16c42")]
    FB -->|"ValueEventListener"| APP["Aplikasi Android<br/>com.fireguard.iot"]
    APP -->|"sistem_aktif, status_bahaya"| FB
    APP --> UI["Dashboard<br/>MainActivity"]
    APP --> SET["Halaman izin<br/>SettingsActivity"]
    APP --> AL["Layar darurat<br/>AlarmActivity"]
    APP --> SVC["Foreground service<br/>FireMonitorService"]
    SVC --> AL
    RC["FireGuardReceiver"] --> SVC
    ANDROID["Android OS<br/>Settings, notifikasi, AlarmManager"] --- APP
```

### Lapisan aktual

| Lapisan | Implementasi | Keterangan |
|---|---|---|
| Presentation | `MainActivity`, `SettingsActivity`, `AlarmActivity` | Activity + layout XML, `findViewById`, tanpa ViewBinding. |
| State | field Activity/Service + `AlarmState` | Tidak ada ViewModel/LiveData/Flow. |
| Data access | `FirebaseData` | Singleton statis: `get()`, `device()`, `toBoolean()`, `toInt()`, `toLong()`. |
| Remote | Firebase Realtime Database | `DatabaseReference`, `ValueEventListener`, `DataSnapshot`. |
| Background | `FireMonitorService`, `FireGuardReceiver` | Foreground service `dataSync`, restart via `AlarmManager` dan boot receiver. |
| Utility | `PermissionHelper`, `SirenPlayer` | Intent pengaturan izin (termasuk MIUI) dan generator sirene `AudioTrack`. |

> **Catatan penting:** permintaan dokumentasi menyebut ViewModel, Repository,
> dan API. Proyek ini tidak memiliki ketiganya sebagai kelas terpisah. Pada
> [03-class-diagram.md](03-class-diagram.md) dan
> [04-sequence-diagrams.md](04-sequence-diagrams.md) pemetaan tersebut
> dijelaskan secara eksplisit agar tidak menimbulkan kelas fiktif.

## Komponen utama

| Kelas | Peran |
|---|---|
| `MainActivity` | Dashboard: status koneksi, status perangkat, kadar asap, sensor api, sakelar `sistem_aktif`, tombol uji alarm, tombol gear. |
| `SettingsActivity` | Halaman penuh "Izin & Pengaturan" berisi 6 baris izin yang membuka halaman Settings HP masing-masing. |
| `AlarmActivity` | Layar darurat full-screen: sirene, getaran, penyebab alarm, tombol senyapkan dan nonaktifkan alat. |
| `FireMonitorService` | Memantau `/device` di latar belakang dan memicu alarm full-screen. |
| `FireGuardReceiver` | Menghidupkan service setelah reboot, update aplikasi, atau task ditutup. |
| `FirebaseData` | Konfigurasi dan akses tunggal ke Firebase RTDB. |
| `AlarmState` | Status global `alarmVisible` dan `muted` agar alarm tidak diluncurkan berulang. |
| `SirenPlayer` | Sirene dua nada 800–1400 Hz yang dibangkitkan dengan `AudioTrack`. |
| `PermissionHelper` | Pemeriksaan izin dan intent ke halaman Settings Android/MIUI. |

## Model data `/device`

| Field | Tipe | Arah | Keterangan |
|---|---|---|---|
| `sistem_aktif` | boolean | baca/tulis | Sakelar siaga; ditulis `MainActivity` dan `AlarmActivity`. |
| `kadar_asap` | number 0–4095 | baca | Nilai ADC MQ-2; di-clamp saat dibaca. |
| `terdeteksi_api` | boolean | baca | Status sensor api KY-026. |
| `status_bahaya` | boolean | baca/tulis | Pemicu alarm; direset `AlarmActivity`. |
| `last_update` | number detik | tidak dipakai | Ditulis alat, tidak dibaca aplikasi sejak v1.2. |

Status **Perangkat ONLINE/OFFLINE** dihitung dari waktu data terakhir diterima
HP (`SystemClock.elapsedRealtime()`), dengan ambang **20 detik**, bukan dari
`last_update`.

## Alur utama

1. **Masuk aplikasi** — `MainActivity.onCreate()` merangkai view, listener
   Firebase, dan dashboard. `onStart()` menjalankan `FireMonitorService` dan
   ticker 1 detik. `onResume()` memperbarui warna gear dan menampilkan
   onboarding izin sekali saja (`fireguard_prefs` / `permission_onboarding_shown`).
2. **Monitoring** — listener `/device` memperbarui `systemActive`,
   `smokeValue`, `flameDetected`, lalu `renderDashboard()`. Listener
   `/.info/connected` memperbarui badge TERHUBUNG/TERPUTUS.
3. **Kontrol sistem** — sakelar menulis `sistem_aktif` ke Firebase; kegagalan
   ditampilkan lewat Toast.
4. **Alarm otomatis** — `FireMonitorService` membaca `status_bahaya` dan
   `sistem_aktif`; bila keduanya true, alarm full-screen diluncurkan dengan
   jeda minimal 15 detik dan dicegah ganda oleh `AlarmState`.
5. **Halaman izin** — enam baris: notifikasi, full-screen, overlay, baterai,
   autostart MIUI, dan Info Aplikasi. Status dihitung ulang di `onResume()`.
6. **Aksi alarm** — senyapkan hanya mematikan sirene/getaran/notifikasi;
   nonaktifkan alat menulis `sistem_aktif=false` dan `status_bahaya=false`.

## Detail teknis

| Item | Nilai |
|---|---|
| Package / applicationId | `com.fireguard.iot` |
| Bahasa | Java 17 |
| minSdk / targetSdk / compileSdk | 24 / 34 / 34 |
| Build tools | 34.0.0 |
| Versi | `versionCode 5`, `versionName "1.4"` |
| Firebase BOM | 34.19.0 (`firebase-database`) |
| UI | AppCompat 1.7.0, Material 1.12.0, ConstraintLayout 2.1.4, CardView 1.0.0 |
| Release | `minifyEnabled false`, `shrinkResources false`, signing dari `keystore.properties` |
| Database | `https://fireguard-iot-16c42-default-rtdb.asia-southeast1.firebasedatabase.app` |

### Izin Android yang dideklarasikan

`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`,
`SYSTEM_ALERT_WINDOW`, `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`,
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `VIBRATE`,
`RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`,
`MODIFY_AUDIO_SETTINGS`.

## Hasil render: SVG dan PDF

Selain blok Mermaid di file `.md`, seluruh diagram sudah dirender menjadi berkas
yang bisa langsung dibuka:

| Berkas | Isi |
|---|---|
| [`FireGuard-IoT-UML.pdf`](FireGuard-IoT-UML.pdf) | Semua 17 diagram dalam satu PDF: halaman sampul, daftar diagram, dan satu halaman per diagram. Halaman memakai A4 landscape/portrait sesuai bentuk diagram, dan A3 landscape untuk class diagram yang besar. |
| [`svg/`](svg) | Satu file `.svg` per diagram, plus `.mmd` sumbernya dan `index.json`. |
| `uml-preview.html` | Halaman HTML hasil build yang dipakai untuk mencetak PDF. |

Membuat ulang hasil render (butuh Node.js):

```bash
cd docs/uml/.tools && npm install   # sekali saja
cd ../.. && node docs/uml/build-uml.mjs
```

Skrip `docs/uml/build-uml.mjs` membaca blok ` ```mermaid ` dari kelima file
`.md`, merender tiap diagram dengan Mermaid 11 di dalam browser headless
(Microsoft Edge/Chrome yang terpasang, lewat puppeteer di `docs/uml/.tools`),
lalu mencetaknya menjadi satu PDF. Set `UML_BROWSER_PATH` bila browser berada
di lokasi lain.

## Cara melihat diagram

- **PDF / SVG**: buka `FireGuard-IoT-UML.pdf` atau file di `svg/`; perbesar
  (zoom) bila diagram besar seperti class diagram.
- **VS Code / Cursor**: pasang ekstensi *Markdown Preview Mermaid Support*,
  lalu buka file `.md` dan tekan preview.
- **GitHub / GitLab**: blok ` ```mermaid ` dirender otomatis pada tampilan file.
- **CLI**: `npx @mermaid-js/mermaid-cli -i docs/uml/03-class-diagram.md -o class.png`
  (Markdown didukung oleh `mmdc`).
- **Mermaid Live Editor**: tempel isi blok `mermaid` ke <https://mermaid.live>.

## Batasan dokumentasi

- Diagram dibuat dari kode statis; perilaku runtime OEM (MIUI/HyperOS yang
  membatasi autostart atau full-screen intent) tidak dapat dijamin dari kode.
- `last_update` sengaja tidak dipakai, sehingga tidak muncul sebagai alur baca.
- Tidak ada pengujian otomatis di proyek; dokumentasi ini tidak menyatakan
  hasil pengujian perangkat.
