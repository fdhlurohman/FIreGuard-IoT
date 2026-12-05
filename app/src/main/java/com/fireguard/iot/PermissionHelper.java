package com.fireguard.iot;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * Membantu membuka halaman pengaturan sistem yang dibutuhkan agar alarm
 * full-screen tetap muncul saat aplikasi ditutup / di latar belakang,
 * termasuk halaman khusus MIUI (Redmi / HyperOS).
 */
public final class PermissionHelper {

    private PermissionHelper() {
    }

    public static boolean notificationAllowed(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        return manager != null && manager.areNotificationsEnabled();
    }

    public static boolean canUseFullScreenIntent(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return true;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        return manager == null || manager.canUseFullScreenIntent();
    }

    public static boolean canDrawOverlays(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context);
    }

    public static boolean isIgnoringBatteryOptimizations(Context context) {
        PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return manager != null && manager.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    public static boolean isMiui() {
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase();
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase();
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
                || manufacturer.contains("xiaomi");
    }

    public static void openAppNotificationSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
            context.startActivity(intent);
            return;
        } catch (Exception ignored) {
        }
        openAppDetails(context);
    }

    public static void openFullScreenIntentSettings(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                context.startActivity(new Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + context.getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        openOverlaySettings(context);
    }

    public static void openOverlaySettings(Context context) {
        try {
            context.startActivity(new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.getPackageName())));
            return;
        } catch (Exception ignored) {
        }
        openAppDetails(context);
    }

    public static void openBatterySettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            context.startActivity(intent);
            return;
        } catch (Exception ignored) {
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            return;
        } catch (Exception ignored) {
        }
        openAppDetails(context);
    }

    /** Halaman Autostart MIUI/HyperOS; jatuh ke halaman izin aplikasi bila tidak tersedia. */
    public static void openAutostartSettings(Context context) {
        String[][] candidates = new String[][]{
                {"com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.miui.securitycenter",
                        "com.miui.powercenter.PowerSettings"},
                {"com.miui.securitycenter",
                        "com.miui.permcenter.permissions.PermissionsEditorActivity"},
                {"com.miui.securitycenter",
                        "com.miui.permcenter.permissions.AppPermissionsEditorActivity"}
        };
        for (String[] candidate : candidates) {
            try {
                ComponentName component = new ComponentName(candidate[0], candidate[1]);
                Intent intent = new Intent();
                intent.setComponent(component);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            } catch (Exception ignored) {
            }
        }
        openAppDetails(context);
    }

    public static void openAppDetails(Context context) {
        try {
            context.startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName())));
        } catch (Exception ignored) {
        }
    }
}
