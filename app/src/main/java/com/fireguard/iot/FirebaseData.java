package com.fireguard.iot;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * Akses tunggal ke Firebase Realtime Database.
 * URL diambil dari field "firebase_url" pada app/google-services.json:
 * https://fireguard-iot-16c42-default-rtdb.asia-southeast1.firebasedatabase.app
 */
public final class FirebaseData {

    public static final String DATABASE_URL =
            "https://fireguard-iot-16c42-default-rtdb.asia-southeast1.firebasedatabase.app";
    public static final String DEVICE_PATH = "device";

    private FirebaseData() {
    }

    /** Instance default (dikonfigurasi otomatis oleh plugin google-services). */
    public static FirebaseDatabase get() {
        try {
            return FirebaseDatabase.getInstance();
        } catch (IllegalStateException e) {
            return FirebaseDatabase.getInstance(DATABASE_URL);
        }
    }

    public static DatabaseReference device() {
        return get().getReference(DEVICE_PATH);
    }

    public static boolean toBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof String) {
            return "true".equalsIgnoreCase((String) value);
        }
        return false;
    }

    public static int toInt(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt((String) value);
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    public static long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }
}
