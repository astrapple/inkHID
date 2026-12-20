package com.hidphone.kbmouse;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.Collections;

/** Shared preferences + display / immersive helpers. */
final class AppPrefs {

    static final String PREFS = "hid_kb_mouse_prefs";

    private static final String KEY_KEEP_ON = "keep_screen_on";
    private static final String KEY_BRIGHTNESS = "brightness_pct";
    private static final String KEY_PAD_EXPANDED = "trackpad_expanded";
    private static final String KEY_FEEDBACK_MODE = "feedback_mode";
    private static final String KEY_SOUND_STYLE = "sound_style";
    private static final String KEY_SOUND_VOL = "sound_volume";
    private static final String KEY_HAPTIC = "haptic_level";
    private static final String KEY_FN_KB_PAD = "fn_keyboard_trackpad";
    private static final String KEY_SCROLL_SENS = "scroll_sensitivity";
    private static final String KEY_DARK_THEME = "dark_theme";

    /** Feedback: 0 off, 1 vibrate, 2 sound, 3 both. */
    static final int FB_OFF = 0;
    static final int FB_VIBRATE = 1;
    static final int FB_SOUND = 2;
    static final int FB_BOTH = 3;

    static final int STYLE_MAGIC = 0;
    static final int STYLE_BB = 1;
    static final int STYLE_MECH = 2;

    static final int SCROLL_LOW = 0;
    static final int SCROLL_MED = 1;
    static final int SCROLL_HIGH = 2;

    private AppPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isKeepScreenOn(Context context) {
        return prefs(context).getBoolean(KEY_KEEP_ON, true);
    }

    static void setKeepScreenOn(Context context, boolean keepOn) {
        prefs(context).edit().putBoolean(KEY_KEEP_ON, keepOn).apply();
    }

    static int getBrightnessPct(Context context) {
        return prefs(context).getInt(KEY_BRIGHTNESS, 20);
    }

    static void setBrightnessPct(Context context, int pct) {
        prefs(context).edit().putInt(KEY_BRIGHTNESS, clamp(pct, 0, 100)).apply();
    }

    static boolean isTrackpadExpanded(Context context) {
        return prefs(context).getBoolean(KEY_PAD_EXPANDED, false);
    }

    static void setTrackpadExpanded(Context context, boolean expanded) {
        prefs(context).edit().putBoolean(KEY_PAD_EXPANDED, expanded).apply();
    }

    static int getFeedbackMode(Context context) {
        return prefs(context).getInt(KEY_FEEDBACK_MODE, FB_BOTH);
    }

    static void setFeedbackMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_FEEDBACK_MODE, clamp(mode, FB_OFF, FB_BOTH)).apply();
    }

    static int getSoundStyle(Context context) {
        return prefs(context).getInt(KEY_SOUND_STYLE, STYLE_MAGIC);
    }

    static void setSoundStyle(Context context, int style) {
        prefs(context).edit().putInt(KEY_SOUND_STYLE, clamp(style, STYLE_MAGIC, STYLE_MECH)).apply();
    }

    static int getSoundVolume(Context context) {
        return prefs(context).getInt(KEY_SOUND_VOL, 70);
    }

    static void setSoundVolume(Context context, int vol) {
        prefs(context).edit().putInt(KEY_SOUND_VOL, clamp(vol, 0, 100)).apply();
    }

    static int getHapticLevel(Context context) {
        return prefs(context).getInt(KEY_HAPTIC, Haptics.LOW);
    }

    static void setHapticLevel(Context context, int level) {
        prefs(context).edit().putInt(KEY_HAPTIC, clamp(level, Haptics.OFF, Haptics.HIGH)).apply();
    }

    static boolean isFnKeyboardTrackpad(Context context) {
        return prefs(context).getBoolean(KEY_FN_KB_PAD, false);
    }

    static void setFnKeyboardTrackpad(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_FN_KB_PAD, on).apply();
    }

    /** 深色：反转浅色的前景/背景。默认浅色。 */
    static boolean isDarkTheme(Context context) {
        return prefs(context).getBoolean(KEY_DARK_THEME, false);
    }

    static void setDarkTheme(Context context, boolean dark) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, dark).apply();
    }

    static int bgColor(Context context) {
        return isDarkTheme(context) ? Color.BLACK : Color.WHITE;
    }

    static int fgColor(Context context) {
        return isDarkTheme(context) ? Color.WHITE : Color.BLACK;
    }

    static int getScrollSensitivity(Context context) {
        return prefs(context).getInt(KEY_SCROLL_SENS, SCROLL_LOW);
    }

    static void setScrollSensitivity(Context context, int sens) {
        prefs(context).edit().putInt(KEY_SCROLL_SENS, clamp(sens, SCROLL_LOW, SCROLL_HIGH)).apply();
    }

    /** Scale for HID wheel from finger pixels. Default low — prior 0.12 felt too strong. */
    static float scrollScale(Context context) {
        switch (getScrollSensitivity(context)) {
            case SCROLL_HIGH:
                return 0.10f;
            case SCROLL_MED:
                return 0.055f;
            case SCROLL_LOW:
            default:
                return 0.028f;
        }
    }

    static void applyDisplay(Activity activity) {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        if (isKeepScreenOn(activity)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.screenBrightness = getBrightnessPct(activity) / 100f;
        window.setAttributes(lp);
    }

    /** Immersive sticky fullscreen — hide status (and nav) bar. */
    static void applyImmersive(Activity activity) {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        View decor = window.getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        applyGestureExclusion(activity);
    }

    /**
     * Ask the system not to steal edge swipes. Sticky immersive mode lifts
     * the usual 200dp cap while bars stay hidden. Hisense may still run its
     * own edge gestures, and the bottom home gesture cannot be excluded.
     */
    static void applyGestureExclusion(final Activity activity) {
        if (Build.VERSION.SDK_INT < 29) {
            return;
        }
        final View decor = activity.getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                int w = decor.getWidth();
                int h = decor.getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                decor.setSystemGestureExclusionRects(
                        Collections.singletonList(new Rect(0, 0, w, h)));
            }
        });
    }

    private static int clamp(int v, int lo, int hi) {
        if (v < lo) {
            return lo;
        }
        if (v > hi) {
            return hi;
        }
        return v;
    }
}
