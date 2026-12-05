package com.fireguard.iot;

/** Status alarm global agar service tidak meluncurkan AlarmActivity berulang kali. */
public final class AlarmState {

    private static final Object LOCK = new Object();

    private static boolean alarmVisible = false;
    private static boolean muted = false;

    private AlarmState() {
    }

    public static boolean isAlarmVisible() {
        synchronized (LOCK) {
            return alarmVisible;
        }
    }

    public static void setAlarmVisible(boolean visible) {
        synchronized (LOCK) {
            alarmVisible = visible;
        }
    }

    public static boolean isMuted() {
        synchronized (LOCK) {
            return muted;
        }
    }

    public static void setMuted(boolean value) {
        synchronized (LOCK) {
            muted = value;
        }
    }

    public static void reset() {
        synchronized (LOCK) {
            alarmVisible = false;
            muted = false;
        }
    }
}
