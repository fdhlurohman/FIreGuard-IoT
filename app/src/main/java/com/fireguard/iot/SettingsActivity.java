package com.fireguard.iot;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Halaman pengaturan izin FireGuard.
 *
 * Setiap baris mewakili satu izin. Mengetuk baris akan langsung membuka
 * halaman pengaturan HP yang sesuai (bukan hanya daftar teks seperti dialog).
 * Status di setiap baris diperbarui otomatis saat pengguna kembali ke halaman ini.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final int REQ_NOTIFICATION_PERMISSION = 2101;

    private static final int STATE_ON = 0;
    private static final int STATE_OFF = 1;
    private static final int STATE_AUTO = 2;
    private static final int STATE_ACTION = 3;
    private static final int STATE_INFO = 4;

    private interface StateProvider {
        int state();
    }

    private static class Row {
        final TextView status;
        final StateProvider provider;
        final boolean required;

        Row(TextView status, StateProvider provider, boolean required) {
            this.status = status;
            this.provider = provider;
            this.required = required;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private LinearLayout container;
    private TextView tvSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        container = findViewById(R.id.container_permissions);
        tvSummary = findViewById(R.id.tv_settings_summary);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        addNotificationRow();
        addFullScreenRow();
        addOverlayRow();
        addBatteryRow();
        addAutostartRow();
        addAppInfoRow();
    }

    private void addNotificationRow() {
        addRow(R.string.permission_item_notif,
                R.string.settings_desc_notif,
                () -> PermissionHelper.notificationAllowed(this) ? STATE_ON : STATE_OFF,
                true,
                this::handleNotificationClick);
    }

    private void addFullScreenRow() {
        addRow(R.string.permission_item_fullscreen,
                R.string.settings_desc_fullscreen,
                () -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        return STATE_AUTO;
                    }
                    return PermissionHelper.canUseFullScreenIntent(this) ? STATE_ON : STATE_OFF;
                },
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                () -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        Toast.makeText(this, R.string.settings_toast_fullscreen_auto,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    PermissionHelper.openFullScreenIntentSettings(this);
                });
    }

    private void addOverlayRow() {
        addRow(R.string.permission_item_overlay,
                R.string.settings_desc_overlay,
                () -> PermissionHelper.canDrawOverlays(this) ? STATE_ON : STATE_OFF,
                true,
                () -> PermissionHelper.openOverlaySettings(this));
    }

    private void addBatteryRow() {
        addRow(R.string.permission_item_battery,
                R.string.settings_desc_battery,
                () -> PermissionHelper.isIgnoringBatteryOptimizations(this) ? STATE_ON : STATE_OFF,
                true,
                () -> PermissionHelper.openBatterySettings(this));
    }

    private void addAutostartRow() {
        addRow(R.string.permission_item_autostart,
                R.string.settings_desc_autostart,
                () -> PermissionHelper.isMiui() ? STATE_ACTION : STATE_INFO,
                false,
                () -> PermissionHelper.openAutostartSettings(this));
    }

    private void addAppInfoRow() {
        addRow(R.string.permission_item_appinfo,
                R.string.settings_desc_appinfo,
                () -> STATE_INFO,
                false,
                () -> PermissionHelper.openAppDetails(this));
    }

    private void addRow(int titleRes, int descRes, StateProvider provider,
                        boolean required, Runnable action) {
        View view = getLayoutInflater().inflate(R.layout.item_permission, container, false);
        TextView title = view.findViewById(R.id.tv_permission_title);
        TextView desc = view.findViewById(R.id.tv_permission_desc);
        TextView status = view.findViewById(R.id.tv_permission_status);

        title.setText(titleRes);
        desc.setText(descRes);
        view.setOnClickListener(v -> action.run());

        container.addView(view);
        rows.add(new Row(status, provider, required));
    }

    /** Android 13+ minta izin notifikasi lewat dialog sistem, versi lain langsung ke Settings. */
    private void handleNotificationClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATION_PERMISSION);
            return;
        }
        PermissionHelper.openAppNotificationSettings(this);
    }

    private void refreshRows() {
        int requiredCount = 0;
        int grantedCount = 0;

        for (Row row : rows) {
            int state = row.provider.state();
            applyStatus(row.status, state);
            if (row.required) {
                requiredCount++;
                if (state == STATE_ON) {
                    grantedCount++;
                }
            }
        }

        if (requiredCount > 0 && grantedCount == requiredCount) {
            tvSummary.setText(R.string.settings_all_ready);
            tvSummary.setTextColor(ContextCompat.getColor(this, R.color.emerald));
        } else {
            tvSummary.setText(getString(R.string.settings_summary_progress,
                    grantedCount, requiredCount));
            tvSummary.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void applyStatus(TextView status, int state) {
        int textRes;
        int backgroundRes;
        int colorRes;

        switch (state) {
            case STATE_ON:
                textRes = R.string.settings_status_on;
                backgroundRes = R.drawable.bg_pill_green;
                colorRes = R.color.on_emerald;
                break;
            case STATE_OFF:
                textRes = R.string.settings_status_off;
                backgroundRes = R.drawable.bg_pill_amber;
                colorRes = R.color.on_amber;
                break;
            case STATE_ACTION:
                textRes = R.string.settings_status_action;
                backgroundRes = R.drawable.bg_pill_amber;
                colorRes = R.color.on_amber;
                break;
            case STATE_AUTO:
                textRes = R.string.settings_status_auto;
                backgroundRes = R.drawable.bg_pill_grey;
                colorRes = R.color.text_secondary;
                break;
            default:
                textRes = R.string.settings_status_info;
                backgroundRes = R.drawable.bg_pill_grey;
                colorRes = R.color.text_secondary;
                break;
        }

        status.setText(textRes);
        status.setBackgroundResource(backgroundRes);
        status.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshRows();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATION_PERMISSION) {
            refreshRows();
            if (grantResults.length > 0
                    && grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.settings_toast_notif_denied,
                        Toast.LENGTH_LONG).show();
            }
        }
    }
}
