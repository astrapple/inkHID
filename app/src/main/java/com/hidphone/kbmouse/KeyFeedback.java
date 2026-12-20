package com.hidphone.kbmouse;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;

/**
 * Key feedback: vibrate and/or short click sounds from assets (no third-party).
 */
final class KeyFeedback {

    private static SoundPool pool;
    private static int idMagic;
    private static int idBb;
    private static int idMech;
    private static boolean loaded;

    private KeyFeedback() {
    }

    static synchronized void ensureLoaded(Context context) {
        if (loaded) {
            return;
        }
        Context app = context.getApplicationContext();
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build();
        try {
            AssetFileDescriptor a1 = app.getAssets().openFd("click_magic.wav");
            AssetFileDescriptor a2 = app.getAssets().openFd("click_bb.wav");
            AssetFileDescriptor a3 = app.getAssets().openFd("click_mech.wav");
            idMagic = pool.load(a1, 1);
            idBb = pool.load(a2, 1);
            idMech = pool.load(a3, 1);
            a1.close();
            a2.close();
            a3.close();
            loaded = true;
        } catch (Throwable t) {
            loaded = false;
        }
    }

    static void tick(Context context) {
        int mode = AppPrefs.getFeedbackMode(context);
        if (mode == AppPrefs.FB_OFF) {
            return;
        }
        if (mode == AppPrefs.FB_VIBRATE || mode == AppPrefs.FB_BOTH) {
            Haptics.tickForced(context);
        }
        if (mode == AppPrefs.FB_SOUND || mode == AppPrefs.FB_BOTH) {
            playSound(context);
        }
    }

    private static void playSound(Context context) {
        ensureLoaded(context);
        if (!loaded || pool == null) {
            return;
        }
        int style = AppPrefs.getSoundStyle(context);
        int sid = idMagic;
        if (style == AppPrefs.STYLE_BB) {
            sid = idBb;
        } else if (style == AppPrefs.STYLE_MECH) {
            sid = idMech;
        }
        float vol = AppPrefs.getSoundVolume(context) / 100f;
        try {
            pool.play(sid, vol, vol, 1, 0, 1f);
        } catch (Throwable ignored) {
        }
    }
}
