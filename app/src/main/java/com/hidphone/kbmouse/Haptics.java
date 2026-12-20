package com.hidphone.kbmouse;

import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Vibration intensity helper (used when feedback mode includes vibrate). */
final class Haptics {

    static final int OFF = 0;
    static final int LOW = 1;
    static final int MED = 2;
    static final int HIGH = 3;

    private Haptics() {
    }

    static int getLevel(Context context) {
        return AppPrefs.getHapticLevel(context);
    }

    static void setLevel(Context context, int level) {
        AppPrefs.setHapticLevel(context, level);
    }

    static String label(int level) {
        switch (level) {
            case OFF:
                return "关";
            case LOW:
                return "低";
            case HIGH:
                return "高";
            case MED:
            default:
                return "中";
        }
    }

    /** Vibrate using stored intensity; ignores feedback mode (caller decides). */
    static void tickForced(Context context) {
        int level = getLevel(context);
        if (level == OFF) {
            return;
        }
        Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        int amplitude;
        int durationMs;
        switch (level) {
            case LOW:
                amplitude = 48;
                durationMs = 18;
                break;
            case HIGH:
                amplitude = 220;
                durationMs = 35;
                break;
            case MED:
            default:
                amplitude = 120;
                durationMs = 25;
                break;
        }
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude));
        } catch (Throwable ignored) {
            try {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs,
                        VibrationEffect.DEFAULT_AMPLITUDE));
            } catch (Throwable ignored2) {
            }
        }
    }

    /** @deprecated use {@link KeyFeedback#tick} */
    static void tick(Context context) {
        KeyFeedback.tick(context);
    }
}
