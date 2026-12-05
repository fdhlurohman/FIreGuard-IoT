package com.fireguard.iot;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/**
 * Menghidupkan kembali FireMonitorService setelah perangkat reboot, aplikasi
 * diperbarui, atau task ditutup (dijadwalkan oleh service sendiri).
 */
public class FireGuardReceiver extends BroadcastReceiver {

    public static final String ACTION_RESTART_MONITOR = "com.fireguard.iot.action.RESTART_MONITOR";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Intent service = new Intent(context, FireMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (Exception e) {
            Log.w("FireGuardReceiver", "Gagal menghidupkan monitoring", e);
        }
    }
}
