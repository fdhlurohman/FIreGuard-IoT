package com.fireguard.iot;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

/**
 * Foreground service yang memantau /device secara real-time walau aplikasi di latar belakang,
 * dan memicu AlarmActivity full-screen ketika status_bahaya == true && sistem_aktif == true.
 */
public class FireMonitorService extends Service {

    private static final String TAG = "FireMonitorService";

    public static final String CHANNEL_MONITOR = "fireguard_monitor";
    public static final String CHANNEL_ALARM = "fireguard_alarm";

    private static final int NOTIF_ID_MONITOR = 2001;
    private static final int NOTIF_ID_ALARM = 2002;

    private DatabaseReference deviceRef;
    private ValueEventListener deviceListener;
    private long lastAlarmLaunch = 0L;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannels();
        startForegroundSafely();
        attachListener();
    }

    private void startForegroundSafely() {
        Notification notification = buildMonitorNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID_MONITOR, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_ID_MONITOR, notification);
            }
        } catch (Exception e) {
            Log.e(TAG, "Gagal menjalankan foreground service", e);
        }
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        NotificationChannel monitor = new NotificationChannel(
                CHANNEL_MONITOR,
                getString(R.string.channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW);
        monitor.setDescription(getString(R.string.channel_monitor_desc));
        monitor.setShowBadge(false);
        manager.createNotificationChannel(monitor);

        NotificationChannel alarm = new NotificationChannel(
                CHANNEL_ALARM,
                getString(R.string.channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription(getString(R.string.channel_alarm_desc));
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        alarm.enableVibration(true);
        alarm.setBypassDnd(true);
        manager.createNotificationChannel(alarm);
    }

    private Notification buildMonitorNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_MONITOR)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.monitor_notif_title))
                .setContentText(getString(R.string.monitor_notif_text))
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void attachListener() {
        deviceRef = FirebaseData.device();
        deviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                boolean active = FirebaseData.toBoolean(snapshot.child("sistem_aktif").getValue());
                boolean danger = FirebaseData.toBoolean(snapshot.child("status_bahaya").getValue());
                int smoke = FirebaseData.toInt(snapshot.child("kadar_asap").getValue());
                boolean flame = FirebaseData.toBoolean(snapshot.child("terdeteksi_api").getValue());

                if (!active || !danger) {
                    AlarmState.reset();
                    cancelAlarmNotification();
                    return;
                }
                if (AlarmState.isAlarmVisible() || AlarmState.isMuted()) {
                    return;
                }
                long now = System.currentTimeMillis();
                if (now - lastAlarmLaunch < 15000L) {
                    return;
                }
                lastAlarmLaunch = now;
                launchAlarm(smoke, flame);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.w(TAG, "Listener dibatalkan: " + error.getMessage());
            }
        };
        deviceRef.addValueEventListener(deviceListener);
    }

    private void launchAlarm(int smoke, boolean flame) {
        Intent alarmIntent = new Intent(this, AlarmActivity.class);
        alarmIntent.putExtra(AlarmActivity.EXTRA_SMOKE, smoke);
        alarmIntent.putExtra(AlarmActivity.EXTRA_FLAME, flame);
        alarmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent fullScreenIntent = PendingIntent.getActivity(
                this, 1, alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.alarm_notif_title))
                .setContentText(getString(R.string.alarm_notif_text))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(0xFFEF4444)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(true)
                .setFullScreenIntent(fullScreenIntent, true)
                .setContentIntent(fullScreenIntent);

        try {
            NotificationManagerCompat.from(this).notify(NOTIF_ID_ALARM, builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "Izin notifikasi belum diberikan", e);
        }

        try {
            startActivity(alarmIntent);
        } catch (Exception e) {
            Log.e(TAG, "Gagal membuka AlarmActivity, mengandalkan full-screen intent", e);
        }
    }

    private void cancelAlarmNotification() {
        try {
            NotificationManagerCompat.from(this).cancel(NOTIF_ID_ALARM);
        } catch (Exception ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    /**
     * Saat pengguna menutup aplikasi dari Recent Apps, jadwalkan service hidup lagi
     * supaya notifikasi dan alarm tidak ikut mati (terutama di MIUI/HyperOS).
     */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        try {
            AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            Intent restart = new Intent(this, FireGuardReceiver.class)
                    .setAction(FireGuardReceiver.ACTION_RESTART_MONITOR);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                    this, 3, restart,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (alarmManager != null) {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 2000L, pendingIntent);
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal menjadwalkan ulang monitoring", e);
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (deviceRef != null && deviceListener != null) {
            deviceRef.removeEventListener(deviceListener);
        }
    }
}
