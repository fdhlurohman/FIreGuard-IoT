package com.fireguard.iot;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;

/**
 * Generator sirene darurat dua nada (800 Hz - 1400 Hz) yang dibuat secara programatik
 * dengan AudioTrack, sehingga tidak membutuhkan file audio eksternal.
 */
public final class SirenPlayer {

    private static final String TAG = "SirenPlayer";
    private static final int SAMPLE_RATE = 44100;
    private static final double DURATION = 2.0;      // satu siklus loop (detik)
    private static final double BASE_FREQ = 1100.0;  // pusat sweep
    private static final double SWEEP = 300.0;       // 800 Hz .. 1400 Hz

    private final Context context;
    private AudioTrack track;
    private boolean playing;

    public SirenPlayer(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean isPlaying() {
        return playing;
    }

    public void start() {
        if (playing) {
            return;
        }
        forceAlarmVolume();
        try {
            short[] pcm = buildSirenBuffer();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.length * 2)
                    .build();

            track.write(pcm, 0, pcm.length);
            track.setLoopPoints(0, pcm.length, -1);
            track.setVolume(1.0f);
            track.play();
            playing = true;
        } catch (Exception e) {
            Log.e(TAG, "Gagal memulai sirene", e);
            release();
        }
    }

    public void stop() {
        playing = false;
        if (track == null) {
            return;
        }
        try {
            track.pause();
            track.flush();
        } catch (Exception ignored) {
        }
        release();
    }

    private void release() {
        if (track != null) {
            try {
                track.stop();
                track.release();
            } catch (Exception ignored) {
            }
            track = null;
        }
    }

    /** Paksa volume STREAM_ALARM ke maksimum agar sirene tetap keras walau ponsel mode senyap. */
    private void forceAlarmVolume() {
        try {
            AudioManager audioManager =
                    (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (audioManager == null) {
                return;
            }
            int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0);
        } catch (Exception e) {
            Log.w(TAG, "Tidak dapat menaikkan volume alarm: " + e.getMessage());
        }
    }

    /**
     * Satu siklus 2 detik: frekuensi naik-turun 800 Hz -> 1400 Hz -> 800 Hz.
     * Fase dihitung kontinu sehingga loop terdengar mulus tanpa klik
     * (integral frekuensi pada satu siklus = bilangan bulat gelombang).
     */
    private short[] buildSirenBuffer() {
        int totalFrames = (int) (SAMPLE_RATE * DURATION);
        short[] buffer = new short[totalFrames];
        double phase = 0.0;

        for (int i = 0; i < totalFrames; i++) {
            double t = (double) i / SAMPLE_RATE;
            double frequency = BASE_FREQ + SWEEP * Math.sin(2.0 * Math.PI * t / DURATION);
            phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;

            double sample = 0.72 * Math.sin(phase) + 0.28 * Math.sin(3.0 * phase);
            double limited = Math.tanh(sample * 1.15) * 0.92;
            buffer[i] = (short) (limited * Short.MAX_VALUE);
        }
        return buffer;
    }
}
