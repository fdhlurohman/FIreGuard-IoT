package com.fireguard.iot;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_NOTIFICATION_PERMISSION = 1201;
    private static final String PREFS_NAME = "fireguard_prefs";
    private static final String KEY_ONBOARDING_SHOWN = "permission_onboarding_shown";

    private MaterialSwitch switchSystem;
    private TextView tvConnection;
    private TextView tvSystemState;
    private TextView tvSystemDesc;
    private TextView tvDeviceStatus;
    private TextView tvSmokeValue;
    private TextView tvSmokeBadge;
    private TextView tvFlameState;
    private ProgressBar progressSmoke;
    private ImageView ivFlame;
    private View containerHero;
    private View heroIconWrap;
    private MaterialCardView cardSmoke;
    private MaterialCardView cardFlame;
    private ImageView ivSettings;

    private DatabaseReference deviceRef;
    private ValueEventListener deviceListener;
    private ValueEventListener connectionListener;

    private boolean bindingSwitch = false;
    private boolean systemActive = true;
    private boolean flameDetected = false;
    private int smokeValue = 0;
    private long lastDataElapsed = 0L;
    private boolean hasDeviceData = false;
    private boolean permissionRequested = false;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateDeviceStatusLine();
            ticker.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        setupSwitch();
        setupTestAlarmButton();
        setupSettingsButton();
        attachRealtimeListeners();
        renderDashboard();
    }

    private void bindViews() {
        switchSystem = findViewById(R.id.switch_system);
        tvConnection = findViewById(R.id.tv_connection);
        tvSystemState = findViewById(R.id.tv_system_state);
        tvSystemDesc = findViewById(R.id.tv_system_desc);
        tvDeviceStatus = findViewById(R.id.tv_device_status);
        tvSmokeValue = findViewById(R.id.tv_smoke_value);
        tvSmokeBadge = findViewById(R.id.tv_smoke_badge);
        tvFlameState = findViewById(R.id.tv_flame_state);
        progressSmoke = findViewById(R.id.progress_smoke);
        ivFlame = findViewById(R.id.iv_flame);
        containerHero = findViewById(R.id.container_hero);
        heroIconWrap = findViewById(R.id.hero_icon_wrap);
        cardSmoke = findViewById(R.id.card_smoke);
        cardFlame = findViewById(R.id.card_flame);
        ivSettings = findViewById(R.id.btn_settings);
    }

    private void setupSwitch() {
        switchSystem.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingSwitch) {
                return;
            }
            systemActive = isChecked;
            renderDashboard();
            deviceRef.child("sistem_aktif")
                    .setValue(isChecked)
                    .addOnFailureListener(e -> Toast.makeText(
                            MainActivity.this,
                            getString(R.string.toast_control_failed),
                            Toast.LENGTH_SHORT).show());
        });
    }

    private void setupTestAlarmButton() {
        MaterialButton testButton = findViewById(R.id.btn_test_alarm);
        testButton.setOnClickListener(v -> {
            ensureAlarmPermissions();
            Intent intent = new Intent(MainActivity.this, AlarmActivity.class);
            intent.putExtra(AlarmActivity.EXTRA_TEST, true);
            intent.putExtra(AlarmActivity.EXTRA_SMOKE, smokeValue > 0 ? smokeValue : 2450);
            intent.putExtra(AlarmActivity.EXTRA_FLAME, true);
            startActivity(intent);
        });
    }

    private void attachRealtimeListeners() {
        deviceRef = FirebaseData.device();

        deviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Object active = snapshot.child("sistem_aktif").getValue();
                Object smoke = snapshot.child("kadar_asap").getValue();
                Object flame = snapshot.child("terdeteksi_api").getValue();

                systemActive = active == null || FirebaseData.toBoolean(active);
                smokeValue = Math.max(0, Math.min(4095, FirebaseData.toInt(smoke)));
                flameDetected = FirebaseData.toBoolean(flame);
                hasDeviceData = true;
                lastDataElapsed = SystemClock.elapsedRealtime();

                renderDashboard();
                updateDeviceStatusLine();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                setConnectionState(false);
            }
        };
        deviceRef.addValueEventListener(deviceListener);

        connectionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                setConnectionState(FirebaseData.toBoolean(snapshot.getValue()));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                setConnectionState(false);
            }
        };
        FirebaseData.get().getReference(".info/connected").addValueEventListener(connectionListener);
    }

    private void renderDashboard() {
        bindingSwitch = true;
        switchSystem.setChecked(systemActive);
        bindingSwitch = false;

        boolean active = systemActive;
        containerHero.setAlpha(active ? 1f : 0.55f);
        cardSmoke.setAlpha(active ? 1f : 0.45f);
        cardFlame.setAlpha(active ? 1f : 0.45f);

        tvSystemState.setText(active ? R.string.system_active : R.string.system_inactive);
        tvSystemState.setTextColor(color(active ? R.color.emerald : R.color.text_secondary));
        tvSystemDesc.setText(active ? R.string.system_active_desc : R.string.system_inactive_desc);
        heroIconWrap.setBackgroundResource(
                active ? R.drawable.bg_circle_emerald : R.drawable.bg_circle_off);

        tvSmokeValue.setText(String.valueOf(smokeValue));
        progressSmoke.setProgress(smokeValue);

        String badgeText;
        int badgeBackground;
        int badgeTextColor;
        int progressColor;

        if (smokeValue > 2000) {
            badgeText = getString(R.string.badge_danger);
            badgeBackground = R.drawable.bg_pill_red;
            badgeTextColor = color(R.color.on_crimson);
            progressColor = color(R.color.crimson);
        } else if (smokeValue >= 1500) {
            badgeText = getString(R.string.badge_warning);
            badgeBackground = R.drawable.bg_pill_amber;
            badgeTextColor = color(R.color.on_amber);
            progressColor = color(R.color.amber);
        } else {
            badgeText = getString(R.string.badge_normal);
            badgeBackground = R.drawable.bg_pill_green;
            badgeTextColor = color(R.color.on_emerald);
            progressColor = color(R.color.emerald);
        }

        if (!active) {
            badgeText = getString(R.string.badge_inactive);
            badgeBackground = R.drawable.bg_pill_grey;
            badgeTextColor = color(R.color.text_secondary);
            progressColor = color(R.color.border_slate);
        }

        tvSmokeBadge.setText(badgeText);
        tvSmokeBadge.setBackgroundResource(badgeBackground);
        tvSmokeBadge.setTextColor(badgeTextColor);
        progressSmoke.setProgressTintList(ColorStateList.valueOf(progressColor));

        if (!active) {
            ivFlame.setImageTintList(ColorStateList.valueOf(color(R.color.text_muted)));
            tvFlameState.setText(R.string.badge_inactive);
            tvFlameState.setTextColor(color(R.color.text_muted));
        } else if (flameDetected) {
            ivFlame.setImageTintList(ColorStateList.valueOf(color(R.color.crimson)));
            tvFlameState.setText(R.string.flame_detected);
            tvFlameState.setTextColor(color(R.color.crimson));
        } else {
            ivFlame.setImageTintList(ColorStateList.valueOf(color(R.color.emerald)));
            tvFlameState.setText(R.string.flame_safe);
            tvFlameState.setTextColor(color(R.color.emerald));
        }
    }

    /**
     * Status perangkat ditentukan dari kapan terakhir data Firebase berubah diterima HP,
     * bukan dari jam alat. Cara ini tidak terpengaruh jam alat yang belum sinkron
     * (firmware memakai millis() sebelum NTP siap) dan langsung kembali ONLINE
     * begitu perangkat mengirim data lagi.
     */
    private void updateDeviceStatusLine() {
        if (!hasDeviceData) {
            tvDeviceStatus.setText(R.string.device_waiting);
            tvDeviceStatus.setTextColor(color(R.color.text_muted));
            return;
        }

        boolean online = (SystemClock.elapsedRealtime() - lastDataElapsed) <= 20000L;
        tvDeviceStatus.setText(online ? R.string.device_online : R.string.device_offline);
        tvDeviceStatus.setTextColor(color(online ? R.color.emerald : R.color.crimson));
    }

    private void setConnectionState(boolean connected) {
        tvConnection.setText(connected ? R.string.status_connected : R.string.status_disconnected);
        tvConnection.setBackgroundResource(
                connected ? R.drawable.bg_pill_green : R.drawable.bg_pill_red);
        tvConnection.setTextColor(color(
                connected ? R.color.on_emerald : R.color.on_crimson));
    }

    private void startMonitoringService() {
        try {
            Intent serviceIntent = new Intent(this, FireMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception ignored) {
            // Perangkat membatasi foreground service; monitoring tetap berjalan saat aplikasi dibuka.
        }
    }

    private void setupSettingsButton() {
        ivSettings.setOnClickListener(v -> openSettingsScreen());
    }

    private void openSettingsScreen() {
        startActivity(new Intent(MainActivity.this, SettingsActivity.class));
    }

    /** Ikon gear berwarna hijau bila semua izin lengkap, kuning bila masih ada yang kurang. */
    private void updateSettingsButton() {
        boolean ready = permissionsReady();
        ImageViewCompat.setImageTintList(ivSettings, ColorStateList.valueOf(
                color(ready ? R.color.emerald : R.color.amber)));
        ivSettings.setContentDescription(ready
                ? getString(R.string.btn_settings)
                : getString(R.string.btn_settings) + " \u00b7 " + getString(R.string.onboarding_title));
    }

    /**
     * Dialog pemandu izin sekali saja saat aplikasi pertama kali dibuka.
     * @return true bila dialog ditampilkan (sehingga prompt notifikasi sistem ditunda).
     */
    private boolean maybeShowPermissionOnboarding() {
        if (permissionsReady()) {
            return false;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(KEY_ONBOARDING_SHOWN, false)) {
            return false;
        }
        prefs.edit().putBoolean(KEY_ONBOARDING_SHOWN, true).apply();

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.onboarding_title)
                .setMessage(R.string.onboarding_message)
                .setPositiveButton(R.string.onboarding_start,
                        (dialog, which) -> openSettingsScreen())
                .setNegativeButton(R.string.onboarding_later, null)
                .show();
        return true;
    }

    private boolean permissionsReady() {
        boolean notification = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        return notification
                && PermissionHelper.canUseFullScreenIntent(this)
                && PermissionHelper.canDrawOverlays(this)
                && PermissionHelper.isIgnoringBatteryOptimizations(this);
    }

    private void ensureAlarmPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestNotificationPermission();
            Toast.makeText(this, R.string.toast_permission_needed, Toast.LENGTH_LONG).show();
            return;
        }
        if (!PermissionHelper.canUseFullScreenIntent(this)) {
            Toast.makeText(this, R.string.toast_permission_needed, Toast.LENGTH_LONG).show();
            PermissionHelper.openFullScreenIntentSettings(this);
            return;
        }
        if (!PermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_overlay_needed, Toast.LENGTH_LONG).show();
            PermissionHelper.openOverlaySettings(this);
        }
    }

    private void requestNotificationPermission() {
        if (permissionRequested || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        permissionRequested = true;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATION_PERMISSION);
        }
    }

    private int color(int resourceId) {
        return ContextCompat.getColor(this, resourceId);
    }

    @Override
    protected void onStart() {
        super.onStart();
        startMonitoringService();
        ticker.removeCallbacks(tick);
        ticker.post(tick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateSettingsButton();
        if (!maybeShowPermissionOnboarding()) {
            requestNotificationPermission();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        ticker.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ticker.removeCallbacks(tick);
        if (deviceRef != null && deviceListener != null) {
            deviceRef.removeEventListener(deviceListener);
        }
        if (connectionListener != null) {
            FirebaseData.get().getReference(".info/connected").removeEventListener(connectionListener);
        }
    }
}
