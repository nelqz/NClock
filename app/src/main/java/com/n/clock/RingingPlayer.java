package com.n.clock;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

public final class RingingPlayer {

    private static Ringtone ringtone;
    private static Vibrator vibrator;
    private static boolean active;
    private static int stopGeneration;

    private RingingPlayer() {
    }

    public static synchronized void start(Context ctx) {
        if (active) return;
        boolean started = false;

        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (uri != null) {
            ringtone = RingtoneManager.getRingtone(ctx.getApplicationContext(), uri);
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
                }
                try {
                    ringtone.play();
                    started = true;
                } catch (Exception ignored) {
                    ringtone = null;
                }
            }
        }

        try {
            Vibrator vibe = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibe != null && vibe.hasVibrator()) {
                vibrator = vibe;
                long[] pattern = {0, 600, 400, 600, 1200};
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibe.vibrate(VibrationEffect.createWaveform(pattern, 0));
                } else {
                    vibe.vibrate(pattern, 0);
                }
                started = true;
            }
        } catch (Exception ignored) {
            vibrator = null;
        }

        // Only mark active if something actually started; otherwise the
        // "active" guard would block every later alarm in this process.
        active = started;
        if (!started) {
            ringtone = null;
            vibrator = null;
        }
    }

    public static synchronized void stop() {
        stopGeneration++;
        active = false;
        if (ringtone != null) {
            try {
                ringtone.stop();
            } catch (Exception ignored) {
            }
            ringtone = null;
        }
        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
    }

    public static synchronized boolean isPlaying() {
        return active || (ringtone != null && ringtone.isPlaying());
    }

    /** Incremented on every stop(), so observers can notice an external stop. */
    public static synchronized int getStopGeneration() {
        return stopGeneration;
    }
}
