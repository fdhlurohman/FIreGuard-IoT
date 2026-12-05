# 03 — Class Diagram FireGuard IoT

Class diagram berikut memetakan kelas Java yang benar-benar ada di
`app/src/main/java/com/fireguard/iot/`, termasuk atribut, tipe data, method,
konstanta, kelas internal, dan relasi antar kelas.

> Proyek ini **tidak** memakai ViewModel, Repository, LiveData, atau layer API
> terpisah. Akses data dilakukan langsung oleh Activity/Service melalui
> singleton `FirebaseData` ke Firebase Realtime Database. Karena itu, peran
> "repository" di sini dipegang oleh `FirebaseData`, dan peran "model" berupa
> konvensi lima field pada node `/device` (tidak ada POJO).

## Diagram kelas utama

```mermaid
classDiagram
    direction LR

    class MainActivity {
        -int REQ_NOTIFICATION_PERMISSION
        -String PREFS_NAME
        -String KEY_ONBOARDING_SHOWN
        -MaterialSwitch switchSystem
        -TextView tvConnection
        -TextView tvSystemState
        -TextView tvSystemDesc
        -TextView tvDeviceStatus
        -TextView tvSmokeValue
        -TextView tvSmokeBadge
        -TextView tvFlameState
        -ProgressBar progressSmoke
        -ImageView ivFlame
        -View containerHero
        -View heroIconWrap
        -MaterialCardView cardSmoke
        -MaterialCardView cardFlame
        -ImageView ivSettings
        -DatabaseReference deviceRef
        -ValueEventListener deviceListener
        -ValueEventListener connectionListener
        -boolean bindingSwitch
        -boolean systemActive
        -boolean flameDetected
        -int smokeValue
        -long lastDataElapsed
        -boolean hasDeviceData
        -boolean permissionRequested
        -Handler ticker
        -Runnable tick
        -void bindViews()
        -void setupSwitch()
        -void setupTestAlarmButton()
        -void attachRealtimeListeners()
        -void renderDashboard()
        -void updateDeviceStatusLine()
        -void setConnectionState(boolean connected)
        -void startMonitoringService()
        -void setupSettingsButton()
        -void openSettingsScreen()
        -void updateSettingsButton()
        -boolean maybeShowPermissionOnboarding()
        -boolean permissionsReady()
        -void ensureAlarmPermissions()
        -void requestNotificationPermission()
        -int color(int resourceId)
        #onCreate(Bundle savedInstanceState) void
        #onStart() void
        #onResume() void
        #onStop() void
        #onDestroy() void
    }

    class SettingsActivity {
        -int REQ_NOTIFICATION_PERMISSION
        -int STATE_ON
        -int STATE_OFF
        -int STATE_AUTO
        -int STATE_ACTION
        -int STATE_INFO
        -List~Row~ rows
        -LinearLayout container
        -TextView tvSummary
        -void addNotificationRow()
        -void addFullScreenRow()
        -void addOverlayRow()
        -void addBatteryRow()
        -void addAutostartRow()
        -void addAppInfoRow()
        -void addRow(int titleRes, int descRes, StateProvider provider, boolean required, Runnable action)
        -void handleNotificationClick()
        -void refreshRows()
        -void applyStatus(TextView status, int state)
        #onCreate(Bundle savedInstanceState) void
        #onResume() void
        #onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) void
    }

    class StateProvider {
        <<interface>>
        +state() int
    }

    class Row {
        +TextView status
        +StateProvider provider
        +boolean required
        +Row(TextView status, StateProvider provider, boolean required)
    }

    class AlarmActivity {
        +String EXTRA_TEST
        +String EXTRA_SMOKE
        +String EXTRA_FLAME
        -int NOTIF_ID_ALARM
        -SirenPlayer siren
        -Vibrator vibrator
        -TextView tvCause
        -MaterialButton btnSilence
        -DatabaseReference deviceRef
        -ValueEventListener deviceListener
        -boolean testMode
        -boolean silenced
        -void configureLockScreenBehaviour()
        -void startPulseAnimation()
        -void startAlarmFeedback()
        -void stopAlarmFeedback()
        -void attachRealtimeDetails()
        -void updateCause(int smoke, boolean flame)
        -void setupButtons()
        -void disableDeviceAndStop()
        -void cancelAlarmNotification()
        +onBackPressed() void
        #onCreate(Bundle savedInstanceState) void
        #onDestroy() void
    }

    class FireMonitorService {
        -String TAG
        +String CHANNEL_MONITOR
        +String CHANNEL_ALARM
        -int NOTIF_ID_MONITOR
        -int NOTIF_ID_ALARM
        -DatabaseReference deviceRef
        -ValueEventListener deviceListener
        -long lastAlarmLaunch
        -void startForegroundSafely()
        -void createChannels()
        -Notification buildMonitorNotification()
        -void attachListener()
        -void launchAlarm(int smoke, boolean flame)
        -void cancelAlarmNotification()
        #onCreate() void
        +onStartCommand(Intent intent, int flags, int startId) int
        +onTaskRemoved(Intent rootIntent) void
        +onBind(Intent intent) IBinder
        #onDestroy() void
    }

    class FireGuardReceiver {
        +String ACTION_RESTART_MONITOR
        +onReceive(Context context, Intent intent) void
    }

    class FirebaseData {
        <<final>>
        +String DATABASE_URL
        +String DEVICE_PATH
        -FirebaseData()
        +get() FirebaseDatabase
        +device() DatabaseReference
        +toBoolean(Object value) boolean
        +toInt(Object value) int
        +toLong(Object value) long
    }

    class AlarmState {
        <<final>>
        -Object LOCK
        -boolean alarmVisible
        -boolean muted
        -AlarmState()
        +isAlarmVisible() boolean
        +setAlarmVisible(boolean visible) void
        +isMuted() boolean
        +setMuted(boolean value) void
        +reset() void
    }

    class SirenPlayer {
        <<final>>
        -String TAG
        -int SAMPLE_RATE
        -double DURATION
        -double BASE_FREQ
        -double SWEEP
        -Context context
        -AudioTrack track
        -boolean playing
        +SirenPlayer(Context context)
        +isPlaying() boolean
        +start() void
        +stop() void
        -release() void
        -forceAlarmVolume() void
        -buildSirenBuffer() short[]
    }

    class PermissionHelper {
        <<final>>
        -PermissionHelper()
        +notificationAllowed(Context context) boolean
        +canUseFullScreenIntent(Context context) boolean
        +canDrawOverlays(Context context) boolean
        +isIgnoringBatteryOptimizations(Context context) boolean
        +isMiui() boolean
        +openAppNotificationSettings(Context context) void
        +openFullScreenIntentSettings(Context context) void
        +openOverlaySettings(Context context) void
        +openBatterySettings(Context context) void
        +openAutostartSettings(Context context) void
        +openAppDetails(Context context) void
    }

    class DatabaseReference {
        <<Firebase SDK>>
        +child(String path) DatabaseReference
        +setValue(Object value) Task
        +updateChildren(Map updates) Task
        +addValueEventListener(ValueEventListener listener) ValueEventListener
        +removeEventListener(ValueEventListener listener) void
    }

    class ValueEventListener {
        <<interface Firebase SDK>>
        +onDataChange(DataSnapshot snapshot) void
        +onCancelled(DatabaseError error) void
    }

    class DataSnapshot {
        <<Firebase SDK>>
        +child(String path) DataSnapshot
        +getValue() Object
    }

    class FirebaseDatabase {
        <<Firebase SDK>>
        +getInstance() FirebaseDatabase
        +getReference(String path) DatabaseReference
    }

    MainActivity --|> AppCompatActivity
    SettingsActivity --|> AppCompatActivity
    AlarmActivity --|> AppCompatActivity
    FireMonitorService --|> Service
    FireGuardReceiver --|> BroadcastReceiver

    MainActivity ..> FirebaseData : memakai
    MainActivity ..> FireMonitorService : startForegroundService
    MainActivity ..> SettingsActivity : membuka
    MainActivity ..> AlarmActivity : uji alarm
    MainActivity ..> PermissionHelper : memeriksa izin
    MainActivity --> DatabaseReference : deviceRef

    SettingsActivity ..> PermissionHelper : membuka halaman izin
    SettingsActivity *-- Row : berisi 6 baris
    Row --> StateProvider : status()

    AlarmActivity ..> FirebaseData : membaca dan menulis
    AlarmActivity *-- SirenPlayer : membuat
    AlarmActivity ..> AlarmState : visible dan muted
    AlarmActivity --> DatabaseReference : deviceRef

    FireMonitorService ..> FirebaseData : memakai
    FireMonitorService ..> AlarmActivity : meluncurkan
    FireMonitorService ..> AlarmState : mencegah alarm ganda
    FireMonitorService ..> FireGuardReceiver : menjadwalkan restart

    FireGuardReceiver ..> FireMonitorService : menghidupkan ulang

    FirebaseData ..> FirebaseDatabase : getInstance
    FirebaseData ..> DatabaseReference : getReference
    MainActivity ..> ValueEventListener : mendaftarkan
    FireMonitorService ..> ValueEventListener : mendaftarkan
    AlarmActivity ..> ValueEventListener : mendaftarkan
    ValueEventListener ..> DataSnapshot : menerima

    note for FirebaseData "Satu-satunya pintu akses data. Tidak ada Repository/ViewModel."
    note for SettingsActivity "StateProvider dan Row adalah kelas internal (nested)."
    note for FireMonitorService "Foreground service tipe dataSync, START_STICKY."
```

## Atribut konstanta penting

| Kelas | Konstanta | Nilai |
|---|---|---|
| `MainActivity` | `REQ_NOTIFICATION_PERMISSION` | `1201` |
| `MainActivity` | `PREFS_NAME` | `fireguard_prefs` |
| `MainActivity` | `KEY_ONBOARDING_SHOWN` | `permission_onboarding_shown` |
| `SettingsActivity` | `REQ_NOTIFICATION_PERMISSION` | `2101` |
| `AlarmActivity` | `EXTRA_TEST` / `EXTRA_SMOKE` / `EXTRA_FLAME` | `extra_test` / `extra_smoke` / `extra_flame` |
| `AlarmActivity` | `NOTIF_ID_ALARM` | `2002` |
| `FireMonitorService` | `CHANNEL_MONITOR` / `CHANNEL_ALARM` | `fireguard_monitor` / `fireguard_alarm` |
| `FireMonitorService` | `NOTIF_ID_MONITOR` / `NOTIF_ID_ALARM` | `2001` / `2002` |
| `FireGuardReceiver` | `ACTION_RESTART_MONITOR` | `com.fireguard.iot.action.RESTART_MONITOR` |
| `FirebaseData` | `DATABASE_URL` | `https://fireguard-iot-16c42-default-rtdb.asia-southeast1.firebasedatabase.app` |
| `FirebaseData` | `DEVICE_PATH` | `device` |
| `SirenPlayer` | `SAMPLE_RATE` / `DURATION` | `44100` Hz / `2.0` detik |
| `SirenPlayer` | `BASE_FREQ` / `SWEEP` | `1100.0` Hz / `300.0` (800–1400 Hz) |

## Relasi

| Relasi | Jenis | Keterangan |
|---|---|---|
| `MainActivity` → `SettingsActivity` | dependency | `openSettingsScreen()` dan tombol positif onboarding. |
| `MainActivity` → `AlarmActivity` | dependency | Tombol "Uji Alarm & Sirene" mengirim `EXTRA_TEST`, `EXTRA_SMOKE`, `EXTRA_FLAME`. |
| `MainActivity` → `FireMonitorService` | dependency | `startMonitoringService()` memakai `startForegroundService()` pada API 26+. |
| `FireMonitorService` → `AlarmActivity` | dependency | `launchAlarm()` memakai `PendingIntent` full-screen dan `startActivity()`. |
| `FireMonitorService` → `FireGuardReceiver` | dependency | `onTaskRemoved()` menjadwalkan broadcast `ACTION_RESTART_MONITOR` lewat `AlarmManager`. |
| `AlarmActivity` ◆→ `SirenPlayer` | composition | Siren dibuat di `startAlarmFeedback()` dan dihentikan di `onDestroy()`. |
| `SettingsActivity` ◆→ `Row` | composition | `rows` menyimpan status view dan `StateProvider` tiap baris. |
| `Row` → `StateProvider` | association | `refreshRows()` memanggil `provider.state()`. |
| Semua komponen data → `FirebaseData` | dependency | Hanya `FirebaseData` yang membuat `DatabaseReference`. |
| `FirebaseData` → `FirebaseDatabase` | dependency | `getInstance()` dengan fallback `getInstance(DATABASE_URL)`. |

## Model data `/device`

Tidak ada kelas entity; field dibaca langsung dari `DataSnapshot` dan
dikonversi oleh `FirebaseData.toBoolean()` / `toInt()` / `toLong()`.

| Field | Tipe Firebase | Dibaca oleh | Dipakai untuk |
|---|---|---|---|
| `sistem_aktif` | boolean | `MainActivity`, `FireMonitorService`, `AlarmActivity` | Sakelar siaga dan syarat alarm. |
| `kadar_asap` | number (0–4095) | `MainActivity`, `FireMonitorService`, `AlarmActivity` | Nilai ADC MQ-2, badge NORMAL/WASPADA/BAHAYA. |
| `terdeteksi_api` | boolean | `MainActivity`, `FireMonitorService`, `AlarmActivity` | Status sensor KY-026. |
| `status_bahaya` | boolean | `FireMonitorService`, `AlarmActivity` | Pemicu alarm otomatis dan auto-close layar alarm. |
| `last_update` | number (detik) | — | Ditulis alat, **tidak** dibaca aplikasi sejak v1.2. |
