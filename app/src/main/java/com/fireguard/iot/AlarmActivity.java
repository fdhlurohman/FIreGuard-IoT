package com.fireguard.iot;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * Layar darurat full-screen: sirene AudioTrack, getaran berulang, dan aksi
 * mematikan alarm & menonaktifkan alat lewat Firebase.
 */
public class AlarmActivity extends AppCompatActivity {

    public static final String EXTRA_TEST = "extra_test";
    public static final String EXTRA_SMOKE = "extra_smoke";
    public static final String EXTRA_FLAME = "extra_flame";

    private static final int NOTIF_ID_ALARM = 2002;

    private SirenPlayer siren;
    private Vibrator vibrator;
    private TextView tvCause;
    private MaterialButton btnSilence;
    private DatabaseReference deviceRef;
    private ValueEventListener deviceListener;

    private boolean testMode = false;
    private boolean silenced = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm);

        AlarmState.setAlarmVisible(true);
        AlarmState.setMuted(false);

        testMode = getIntent().getBooleanExtra(EXTRA_TEST, false);
        int initialSmoke = getIntent().getIntExtra(EXTRA_SMOKE, 0);
        boolean initialFlame = getIntent().getBooleanExtra(EXTRA_FLAME, false);

        configureLockScreenBehaviour();

        tvCause = findViewById(R.id.tv_alarm_cause);
        btnSilence = findViewById(R.id.btn_silence);

        updateCause(initialSmoke, initialFlame);
        startPulseAnimation();
        startAlarmFeedback();
        attachRealtimeDetails();
        setupButtons();
    }

    private void configureLockScreenBehaviour() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager keyguardManager =
                    (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguardManager != null) {
                keyguardManager.requestDismissKeyguard(this, null);
            }
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
    }

    private void startPulseAnimation() {
        View pulse = findViewById(R.id.pulse_overlay);
        AlphaAnimation animation = new AlphaAnimation(0.05f, 0.5f);
        animation.setDuration(650);
        animation.setRepeatMode(Animation.REVERSE);
        animation.setRepeatCount(Animation.INFINITE);
        pulse.startAnimation(animation);
    }

    private void startAlarmFeedback() {
        siren = new SirenPlayer(this);
        siren.start();

        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        long[] pattern = {0, 700, 250, 700, 250, 1200, 400};
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
        } else {
            vibrator.vibrate(pattern, 0);
        }
    }

    private void stopAlarmFeedback() {
        if (siren != null) {
            siren.stop();
        }
        if (vibrator != null) {
            vibrator.cancel();
        }
    }

    private void attachRealtimeDetails() {
        deviceRef = FirebaseData.device();
        deviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int smoke = FirebaseData.toInt(snapshot.child("kadar_asap").getValue());
                boolean flame = FirebaseData.toBoolean(
                        snapshot.child("terdeteksi_api").getValue());
                boolean danger = FirebaseData.toBoolean(
                        snapshot.child("status_bahaya").getValue());
                boolean active = FirebaseData.toBoolean(
                        snapshot.child("sistem_aktif").getValue());

                updateCause(smoke, flame);

                if (!testMode && (!danger || !active) && !isFinishing()) {
                    finish();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Biarkan layar alarm tetap tampil walau data gagal dimuat.
            }
        };
        deviceRef.addValueEventListener(deviceListener);
    }

    private void updateCause(int smoke, boolean flame) {
        String smokeText = smoke > 2000
                ? getString(R.string.alarm_cause_smoke_high, smoke)
                : getString(R.string.alarm_cause_smoke, smoke);
        String flameText = flame
                ? getString(R.string.alarm_cause_flame)
                : getString(R.string.alarm_cause_flame_safe);
        tvCause.setText(smokeText + " | " + flameText);
    }

    private void setupButtons() {
        MaterialButton disableAll = findViewById(R.id.btn_disable_all);
        disableAll.setOnClickListener(v -> disableDeviceAndStop());

        btnSilence.setOnClickListener(v -> {
            silenced = true;
            AlarmState.setMuted(true);
            stopAlarmFeedback();
            cancelAlarmNotification();
            btnSilence.setText(R.string.btn_silenced);
            btnSilence.setEnabled(false);
        });
    }

    private void disableDeviceAndStop() {
        stopAlarmFeedback();
        cancelAlarmNotification();

        Map<String, Object> updates = new HashMap<>();
        updates.put("sistem_aktif", false);
        updates.put("status_bahaya", false);
        FirebaseData.device().updateChildren(updates);

        AlarmState.reset();
        finish();
    }

    private void cancelAlarmNotification() {
        try {
            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(NOTIF_ID_ALARM);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        // Tombol back diperlakukan sebagai "senyapkan HP saja" agar tidak terjebak di layar alarm.
        if (!silenced) {
            btnSilence.performClick();
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAlarmFeedback();
        if (deviceRef != null && deviceListener != null) {
            deviceRef.removeEventListener(deviceListener);
        }
        AlarmState.setAlarmVisible(false);
        cancelAlarmNotification();
    }
}
