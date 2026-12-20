package com.hidphone.kbmouse;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

/**
 * Landscape immersive home: Magic Keyboard + collapsible trackpad.
 * F-keys: Consumer/Mac by default; sticky Fn → real F1–F12.
 * Fn long-press → first-style fullscreen gray-mask trackpad (only fn visible).
 * 触控: tap expands/collapses dedicated pad only.
 */
public class MainActivity extends Activity {

    private static final long TAP_MS = 280;
    private static final long FN_LONG_MS = 300;
    private static final long CAPS_DOUBLE_MS = 300;
    private static final float TAP_SLOP_PX = 24f;

    private ToggleButton leftShift;
    private ToggleButton rightShift;
    private ToggleButton leftCtrl;
    private ToggleButton leftOpt;
    private ToggleButton leftCmd;
    private ToggleButton rightCmd;
    private ToggleButton rightOpt;
    private Button fnButton;
    private Button fnPadHint;
    private View padToggleBtn;
    private ImageView padToggleIcon;
    private LinearLayout bottomRow;
    private View homeRoot;
    private View fKeyRow;
    private final java.util.ArrayList<View> fKeyCells = new java.util.ArrayList<>();
    private final java.util.ArrayList<View> fKeyIcons = new java.util.ArrayList<>();
    private final java.util.ArrayList<TextView> fKeyNameLabels = new java.util.ArrayList<>();
    private final java.util.ArrayList<String> fKeyPlainLabels = new java.util.ArrayList<>();

    private View trackpadColumn;
    private View fnPadOverlay;
    private boolean padExpanded;
    /** Sticky Fn lock (Cmd-style tap toggle) for F1–F12. */
    private boolean fnSticky;
    /** Fn long-press fullscreen gray-mask trackpad. */
    private boolean fnPadActive;
    private boolean fnLongTriggered;
    private boolean lastDarkTheme;
    /** Local caps-lock lamp; host LED reports are optional and may be absent. */
    private boolean capsLockOn;
    private long lastCapsTapUp;
    private boolean capsSecondTap;
    private View capsLamp;
    private View capsCell;

    private HidController hid;
    private byte mouseButtons;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable enterFnPad = new Runnable() {
        @Override
        public void run() {
            if (!fnPadActive) {
                fnLongTriggered = true;
                fnPadActive = true;
                KeyFeedback.tick(MainActivity.this);
                updateFnPadOverlay();
            }
        }
    };

    private final Runnable capsSingleTap = new Runnable() {
        @Override
        public void run() {
            sendInputSourceShortcut();
        }
    };

    private final PadGesture dedicatedPad = new PadGesture();
    private final PadGesture fnPad = new PadGesture();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppPrefs.applyImmersive(this);
        setContentView(R.layout.activity_main);
        AppPrefs.applyDisplay(this);
        KeyFeedback.ensureLoaded(this);

        hid = HidSession.get(this);
        homeRoot = findViewById(R.id.homeRoot);
        fKeyRow = findViewById(R.id.fKeyRow);
        trackpadColumn = findViewById(R.id.trackpadColumn);
        fnPadOverlay = findViewById(R.id.fnPadOverlay);
        fnPadHint = findViewById(R.id.fnPadHint);
        bottomRow = findViewById(R.id.bottomRow);

        padExpanded = AppPrefs.isTrackpadExpanded(this);
        lastDarkTheme = AppPrefs.isDarkTheme(this);
        applyThemeChrome();
        applyPadVisibility();

        Button settings = findViewById(R.id.btnSettings);
        applyKeyBorder(settings);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeyFeedback.tick(MainActivity.this);
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });

        buildMagicKeyboard();
        wireTrackPad(findViewById(R.id.touchPad), dedicatedPad);
        // Overlay pad: gestures on semi-transparent gray mask itself
        View fnTouch = findViewById(R.id.fnTouchPad);
        fnTouch.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return fnPad.onTouch(event);
            }
        });
        setupMouseHalves();
        styleCircleMouseLabels();
        // Hint is visual only; finger stays on real fn under the overlay for UP
        if (fnPadHint != null) {
            fnPadHint.setClickable(false);
            fnPadHint.setFocusable(false);
        }
        hid.tryAutoReconnect();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppPrefs.applyImmersive(this);
        AppPrefs.applyDisplay(this);
        applyThemeChrome();
        boolean dark = AppPrefs.isDarkTheme(this);
        if (dark != lastDarkTheme && bottomRow != null && bottomRow.getChildCount() > 0) {
            lastDarkTheme = dark;
            buildMagicKeyboard();
            applyPadVisibility();
        }
        if (hid != null) {
            hid.tryAutoReconnect();
        }
        updateFnPadOverlay();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(capsSingleTap);
        lastCapsTapUp = 0;
        capsSecondTap = false;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            AppPrefs.applyImmersive(this);
        }
    }

    private void applyThemeChrome() {
        int bg = AppPrefs.bgColor(this);
        int fg = AppPrefs.fgColor(this);
        if (homeRoot != null) {
            homeRoot.setBackgroundColor(bg);
        }
        if (trackpadColumn != null) {
            trackpadColumn.setBackgroundColor(bg);
        }
        View touchPad = findViewById(R.id.touchPad);
        if (touchPad != null) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(bg);
            d.setStroke(dp(2), fg);
            touchPad.setBackground(d);
        }
        Button settings = findViewById(R.id.btnSettings);
        if (settings != null) {
            applyKeyBorder(settings);
        }
        styleCircleMouseLabels();
        if (fnPadOverlay != null) {
            fnPadOverlay.setBackgroundColor(0xB0AAAAAA);
        }
        styleFnPadHint();
    }

    private void styleCircleMouseLabels() {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        View divider = findViewById(R.id.mouseBtnDivider);
        if (divider != null) {
            divider.setBackgroundColor(fg);
        }
        applyCircleLabel((android.widget.TextView) findViewById(R.id.labelMouseLeft), "L", fg, bg);
        applyCircleLabel((android.widget.TextView) findViewById(R.id.labelMouseRight), "R", fg, bg);
    }

    private void applyCircleLabel(android.widget.TextView tv, String letter, int fg, int bg) {
        if (tv == null) {
            return;
        }
        tv.setText(letter);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(fg);
        tv.setClickable(false);
        tv.setFocusable(false);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(bg);
        d.setStroke(dp(2), fg);
        tv.setBackground(d);
    }

    private void styleFnPadHint() {
        if (fnPadHint == null) {
            return;
        }
        GradientDrawable d = new GradientDrawable();
        d.setStroke(dp(2), Color.BLACK);
        d.setColor(Color.BLACK);
        fnPadHint.setBackground(d);
        fnPadHint.setTextColor(Color.WHITE);
        fnPadHint.setAllCaps(false);
        fnPadHint.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        fnPadHint.setPadding(dp(4), 0, dp(4), 0);
    }

    /** Place the overlay fn block on top of the real Fn key. */
    private void alignFnPadHint() {
        if (fnPadHint == null || fnButton == null || fnPadOverlay == null) {
            return;
        }
        fnPadOverlay.post(new Runnable() {
            @Override
            public void run() {
                if (fnButton.getWidth() <= 0 || fnPadOverlay.getWidth() <= 0) {
                    return;
                }
                int[] fnLoc = new int[2];
                int[] ovLoc = new int[2];
                fnButton.getLocationOnScreen(fnLoc);
                fnPadOverlay.getLocationOnScreen(ovLoc);
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) fnPadHint.getLayoutParams();
                lp.width = fnButton.getWidth();
                lp.height = fnButton.getHeight();
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.leftMargin = fnLoc[0] - ovLoc[0];
                lp.topMargin = fnLoc[1] - ovLoc[1];
                lp.rightMargin = 0;
                lp.bottomMargin = 0;
                fnPadHint.setLayoutParams(lp);
            }
        });
    }

    private void applyPadVisibility() {
        trackpadColumn.setVisibility(padExpanded ? View.VISIBLE : View.GONE);
        refreshPadToggleIcon();
    }

    private void refreshPadToggleIcon() {
        if (padToggleIcon == null) {
            return;
        }
        padToggleIcon.setImageResource(padExpanded
                ? R.drawable.ic_pad_collapse
                : R.drawable.ic_pad_palm);
        padToggleIcon.setColorFilter(AppPrefs.fgColor(this));
        if (padToggleBtn != null) {
            applyKeyBorder(padToggleBtn);
        }
    }

    private void togglePad() {
        KeyFeedback.tick(this);
        padExpanded = !padExpanded;
        AppPrefs.setTrackpadExpanded(this, padExpanded);
        applyPadVisibility();
    }

    private void buildMagicKeyboard() {
        LinearLayout fRow = findViewById(R.id.fKeyRow);
        LinearLayout body = findViewById(R.id.keyboardBody);
        LinearLayout bottom = findViewById(R.id.bottomRow);
        fRow.removeAllViews();
        body.removeAllViews();
        bottom.removeAllViews();
        fKeyCells.clear();
        fKeyIcons.clear();
        fKeyNameLabels.clear();
        fKeyPlainLabels.clear();

        addKey(fRow, "esc", 1.05f, HidKeycodes.KEY_ESC);
        addFKey(fRow, "☀−", 0, "F1", HidKeycodes.KEY_F1, HidDescriptors.CONSUMER_BRIGHTNESS_DOWN);
        addFKey(fRow, "☀+", 0, "F2", HidKeycodes.KEY_F2, HidDescriptors.CONSUMER_BRIGHTNESS_UP);
        addFKey(fRow, "▦", 0, "F3", HidKeycodes.KEY_F3, HidDescriptors.CONSUMER_MISSION_CONTROL);
        addFKey(fRow, null, R.drawable.ic_fkey_search, "F4", HidKeycodes.KEY_F4, HidDescriptors.CONSUMER_SPOTLIGHT);
        addFKey(fRow, null, R.drawable.ic_fkey_mic, "F5", HidKeycodes.KEY_F5, 0);
        addFKey(fRow, null, R.drawable.ic_fkey_lock, "F6", HidKeycodes.KEY_F6, 0);
        addFKey(fRow, "⏮", 0, "F7", HidKeycodes.KEY_F7, HidDescriptors.CONSUMER_SCAN_PREV);
        addFKey(fRow, "⏯", 0, "F8", HidKeycodes.KEY_F8, HidDescriptors.CONSUMER_PLAY_PAUSE);
        addFKey(fRow, "⏭", 0, "F9", HidKeycodes.KEY_F9, HidDescriptors.CONSUMER_SCAN_NEXT);
        addFKey(fRow, null, R.drawable.ic_fkey_mute, "F10", HidKeycodes.KEY_F10, HidDescriptors.CONSUMER_MUTE);
        addFKey(fRow, null, R.drawable.ic_fkey_voldown, "F11", HidKeycodes.KEY_F11, HidDescriptors.CONSUMER_VOL_DOWN);
        addFKey(fRow, null, R.drawable.ic_fkey_volup, "F12", HidKeycodes.KEY_F12, HidDescriptors.CONSUMER_VOL_UP);
        padToggleBtn = addPadToggleKey(fRow, 0.75f);

        LinearLayout num = newRow();
        addKey(num, "~\n`", 1f, HidKeycodes.KEY_GRAVE);
        addKey(num, "!\n1", 1f, HidKeycodes.KEY_1);
        addKey(num, "@\n2", 1f, HidKeycodes.KEY_2);
        addKey(num, "#\n3", 1f, HidKeycodes.KEY_3);
        addKey(num, "$\n4", 1f, HidKeycodes.KEY_4);
        addKey(num, "%\n5", 1f, HidKeycodes.KEY_5);
        addKey(num, "^\n6", 1f, HidKeycodes.KEY_6);
        addKey(num, "&\n7", 1f, HidKeycodes.KEY_7);
        addKey(num, "*\n8", 1f, HidKeycodes.KEY_8);
        addKey(num, "(\n9", 1f, HidKeycodes.KEY_9);
        addKey(num, ")\n0", 1f, HidKeycodes.KEY_0);
        addKey(num, "_\n-", 1f, HidKeycodes.KEY_MINUS);
        addKey(num, "+\n=", 1f, HidKeycodes.KEY_EQUAL);
        addGlyphKey(num, R.drawable.ic_key_delete, 1.3f, HidKeycodes.KEY_BACKSPACE,
                Gravity.END | Gravity.CENTER_VERTICAL);
        body.addView(num);

        // Widen Tab; narrow right punctuation so letters shift toward center
        LinearLayout qwerty = newRow();
        addGlyphKey(qwerty, R.drawable.ic_key_tab, 1.55f, HidKeycodes.KEY_TAB,
                Gravity.START | Gravity.CENTER_VERTICAL);
        addKey(qwerty, "Q", 1f, HidKeycodes.KEY_Q);
        addKey(qwerty, "W", 1f, HidKeycodes.KEY_W);
        addKey(qwerty, "E", 1f, HidKeycodes.KEY_E);
        addKey(qwerty, "R", 1f, HidKeycodes.KEY_R);
        addKey(qwerty, "T", 1f, HidKeycodes.KEY_T);
        addKey(qwerty, "Y", 1f, HidKeycodes.KEY_Y);
        addKey(qwerty, "U", 1f, HidKeycodes.KEY_U);
        addKey(qwerty, "I", 1f, HidKeycodes.KEY_I);
        addKey(qwerty, "O", 1f, HidKeycodes.KEY_O);
        addKey(qwerty, "P", 1f, HidKeycodes.KEY_P);
        addKey(qwerty, "{\n[", 0.75f, HidKeycodes.KEY_LEFTBRACE);
        addKey(qwerty, "}\n]", 0.75f, HidKeycodes.KEY_RIGHTBRACE);
        addKey(qwerty, "|\n\\", 0.8f, HidKeycodes.KEY_BACKSLASH);
        body.addView(qwerty);

        LinearLayout home = newRow();
        addCapsKey(home, 1.7f);
        addKey(home, "A", 1f, HidKeycodes.KEY_A);
        addKey(home, "S", 1f, HidKeycodes.KEY_S);
        addKey(home, "D", 1f, HidKeycodes.KEY_D);
        addKey(home, "F", 1f, HidKeycodes.KEY_F);
        addKey(home, "G", 1f, HidKeycodes.KEY_G);
        addKey(home, "H", 1f, HidKeycodes.KEY_H);
        addKey(home, "J", 1f, HidKeycodes.KEY_J);
        addKey(home, "K", 1f, HidKeycodes.KEY_K);
        addKey(home, "L", 1f, HidKeycodes.KEY_L);
        addKey(home, ":\n;", 0.8f, HidKeycodes.KEY_SEMICOLON);
        addKey(home, "\"\n'", 0.8f, HidKeycodes.KEY_APOSTROPHE);
        addGlyphKey(home, R.drawable.ic_key_return, 1.1f, HidKeycodes.KEY_ENTER,
                Gravity.END | Gravity.CENTER_VERTICAL);
        body.addView(home);

        LinearLayout shiftRow = newRow();
        leftShift = addModToggle(shiftRow, "shift", 1.85f, R.drawable.ic_key_shift);
        addKey(shiftRow, "Z", 1f, HidKeycodes.KEY_Z);
        addKey(shiftRow, "X", 1f, HidKeycodes.KEY_X);
        addKey(shiftRow, "C", 1f, HidKeycodes.KEY_C);
        addKey(shiftRow, "V", 1f, HidKeycodes.KEY_V);
        addKey(shiftRow, "B", 1f, HidKeycodes.KEY_B);
        addKey(shiftRow, "N", 1f, HidKeycodes.KEY_N);
        addKey(shiftRow, "M", 1f, HidKeycodes.KEY_M);
        addKey(shiftRow, "<\n,", 0.75f, HidKeycodes.KEY_COMMA);
        addKey(shiftRow, ">\n.", 0.75f, HidKeycodes.KEY_DOT);
        addKey(shiftRow, "?\n/", 0.75f, HidKeycodes.KEY_SLASH);
        rightShift = addModToggle(shiftRow, "shift", 1.85f, R.drawable.ic_key_shift);
        body.addView(shiftRow);

        fnButton = addFnHoldKey(bottom, "fn", 1.0f);
        leftCtrl = addModToggle(bottom, "ctrl", 1.0f);
        leftOpt = addModToggle(bottom, "opt", 1.0f);
        leftCmd = addModToggle(bottom, "cmd", 1.05f);
        addKey(bottom, "space", 2.6f, HidKeycodes.KEY_SPACE);
        rightCmd = addModToggle(bottom, "cmd", 1.05f);
        rightOpt = addModToggle(bottom, "opt", 1.0f);
        addKey(bottom, "←", 0.85f, HidKeycodes.KEY_LEFT);
        addKey(bottom, "↑", 0.85f, HidKeycodes.KEY_UP);
        addKey(bottom, "↓", 0.85f, HidKeycodes.KEY_DOWN);
        addKey(bottom, "→", 0.85f, HidKeycodes.KEY_RIGHT);

        refreshFKeyLabels();
        highlightFn(fnSticky);
    }

    /** Apple-style F key: icon above, F1–F12 below. Sticky Fn hides the icon. */
    private void addFKey(LinearLayout row, String glyph, int iconRes, String plainLabel,
                         final byte fKeycode, final int consumerUsage) {
        final LinearLayout cell = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        cell.setLayoutParams(lp);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setClickable(true);
        cell.setFocusable(true);

        int fg = AppPrefs.fgColor(this);
        View icon;
        if (iconRes != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes);
            iv.setColorFilter(fg);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(18), dp(18));
            iv.setLayoutParams(ilp);
            icon = iv;
        } else {
            TextView tv = new TextView(this);
            tv.setText(glyph);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setTextColor(fg);
            tv.setIncludeFontPadding(false);
            icon = tv;
        }

        TextView name = new TextView(this);
        name.setText(plainLabel);
        name.setGravity(Gravity.CENTER);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(fg);
        name.setIncludeFontPadding(false);

        cell.addView(icon);
        cell.addView(name);
        applyKeyBorder(cell);
        wirePressHighlight(cell);
        fKeyCells.add(cell);
        fKeyIcons.add(icon);
        fKeyNameLabels.add(name);
        fKeyPlainLabels.add(plainLabel);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeyFeedback.tick(MainActivity.this);
                if (hid == null || !hid.isConnected()) {
                    Toast.makeText(MainActivity.this, "尚未连接", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (fnSticky) {
                    hid.sendKeyStroke(currentModifiers(), fKeycode);
                } else if (fKeycode == HidKeycodes.KEY_F5) {
                    sendMacDictationShortcut();
                } else if (fKeycode == HidKeycodes.KEY_F6) {
                    sendMacLockShortcut();
                } else if (consumerUsage != 0) {
                    hid.sendConsumerStroke(consumerUsage);
                } else {
                    hid.sendKeyStroke(currentModifiers(), fKeycode);
                }
            }
        });
        row.addView(cell);
    }

    private void refreshFKeyLabels() {
        int fg = AppPrefs.fgColor(this);
        for (int i = 0; i < fKeyCells.size(); i++) {
            View icon = fKeyIcons.get(i);
            TextView name = fKeyNameLabels.get(i);
            if (fnSticky) {
                icon.setVisibility(View.GONE);
                name.setText(fKeyPlainLabels.get(i));
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            } else {
                icon.setVisibility(View.VISIBLE);
                name.setText(fKeyPlainLabels.get(i));
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            }
            tintFKeyCell(fKeyCells.get(i), icon, name, fg, false);
        }
    }

    private void tintFKeyCell(View cell, View icon, TextView name, int color, boolean pressed) {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        int fill = pressed ? fg : bg;
        int ink = pressed ? bg : fg;
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(2), fg);
        cell.setBackground(d);
        name.setTextColor(ink);
        if (icon instanceof TextView) {
            ((TextView) icon).setTextColor(ink);
        } else if (icon instanceof ImageView) {
            ((ImageView) icon).setColorFilter(ink);
        }
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return row;
    }

    private Button addKey(LinearLayout row, String label, float weight, final byte keycode) {
        Button b = makeKeyButton(label, weight);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tapKey(keycode);
            }
        });
        wirePressHighlight(b);
        row.addView(b);
        return b;
    }

    /** 触控: tap only — open/close dedicated trackpad panel. */
    private Button addActionKey(LinearLayout row, String label, float weight) {
        Button b = makeKeyButton(label, weight);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePad();
            }
        });
        row.addView(b);
        return b;
    }

    private Button makeKeyButton(String label, float weight) {
        int fg = AppPrefs.fgColor(this);
        Button b = new Button(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        b.setLayoutParams(lp);
        b.setText(label);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        boolean dual = label.indexOf('\n') >= 0;
        b.setSingleLine(false);
        b.setMaxLines(dual ? 2 : 1);
        // Another step up for e-ink
        float sp = dual ? 15f : (label.length() > 3 ? 15f : 19f);
        if (label.startsWith("F") || "esc".equals(label) || "触控".equals(label) || "收起".equals(label)) {
            sp = dual ? 14f : 16f;
        }
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(fg);
        applyKeyBorder(b);
        return b;
    }

    /** Invert ordinary keys while pressed; no animation (e-ink). */
    private void wirePressHighlight(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    setOrdinaryKeyPressed(view, true);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    setOrdinaryKeyPressed(view, false);
                }
                return false;
            }
        });
    }

    private void setOrdinaryKeyPressed(View v, boolean pressed) {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        GradientDrawable d = new GradientDrawable();
        d.setStroke(dp(2), fg);
        d.setColor(pressed ? fg : bg);
        v.setBackground(d);
        int ink = pressed ? bg : fg;
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(ink);
        }
        if (v instanceof LinearLayout) {
            LinearLayout g = (LinearLayout) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = g.getChildAt(i);
                if (child instanceof TextView) {
                    ((TextView) child).setTextColor(ink);
                } else         if (child instanceof ImageView) {
                    ((ImageView) child).setColorFilter(ink);
                } else if (child == capsLamp) {
                    refreshCapsLamp(pressed);
                }
            }
        }
    }

    private View addPadToggleKey(LinearLayout row, float weight) {
        final LinearLayout cell = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        cell.setLayoutParams(lp);
        cell.setGravity(Gravity.CENTER);
        cell.setClickable(true);
        cell.setFocusable(true);
        padToggleIcon = new ImageView(this);
        padToggleIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        padToggleIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        cell.addView(padToggleIcon);
        applyKeyBorder(cell);
        wirePressHighlight(cell);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePad();
            }
        });
        refreshPadToggleIcon();
        row.addView(cell);
        return cell;
    }

    private void addGlyphKey(LinearLayout row, int iconRes, float weight, final byte keycode,
                             int gravity) {
        final LinearLayout cell = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        cell.setLayoutParams(lp);
        cell.setGravity(gravity);
        cell.setPadding(dp(4), 0, dp(4), 0);
        cell.setClickable(true);
        cell.setFocusable(true);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(AppPrefs.fgColor(this));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        cell.addView(icon);
        applyKeyBorder(cell);
        wirePressHighlight(cell);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tapKey(keycode);
            }
        });
        row.addView(cell);
    }

    private void addCapsKey(LinearLayout row, float weight) {
        final LinearLayout cell = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        cell.setLayoutParams(lp);
        cell.setOrientation(LinearLayout.HORIZONTAL);
        cell.setGravity(Gravity.CENTER);
        cell.setClickable(true);
        cell.setFocusable(true);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_key_caps);
        icon.setColorFilter(AppPrefs.fgColor(this));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));

        capsLamp = new View(this);
        LinearLayout.LayoutParams lampLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        lampLp.setMargins(dp(4), 0, 0, 0);
        capsLamp.setLayoutParams(lampLp);

        cell.addView(icon);
        cell.addView(capsLamp);
        cell.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        cell.setPadding(dp(4), 0, dp(4), 0);
        applyKeyBorder(cell);
        capsCell = cell;
        refreshCapsLamp(false);
        cell.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    setOrdinaryKeyPressed(v, true);
                    long now = SystemClock.uptimeMillis();
                    if (lastCapsTapUp > 0 && now - lastCapsTapUp <= CAPS_DOUBLE_MS) {
                        handler.removeCallbacks(capsSingleTap);
                        capsSecondTap = true;
                    } else {
                        capsSecondTap = false;
                    }
                    return true;
                }
                if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    setOrdinaryKeyPressed(v, false);
                    if (a == MotionEvent.ACTION_UP) {
                        handleCapsRelease();
                    } else {
                        capsSecondTap = false;
                    }
                    return true;
                }
                return true;
            }
        });
        row.addView(cell);
    }

    /**
     * Single Caps tap, after the double-tap window, switches input.
     * A second tap within about 300ms toggles caps lock instead.
     */
    private void handleCapsRelease() {
        if (capsSecondTap) {
            capsSecondTap = false;
            lastCapsTapUp = 0;
            handler.removeCallbacks(capsSingleTap);
            toggleCapsLock();
            return;
        }
        lastCapsTapUp = SystemClock.uptimeMillis();
        handler.removeCallbacks(capsSingleTap);
        handler.postDelayed(capsSingleTap, CAPS_DOUBLE_MS);
    }

    /** Short Caps tap: Mac input-source switch, Control + Space. */
    private void sendInputSourceShortcut() {
        KeyFeedback.tick(this);
        if (hid == null || !hid.isConnected()) {
            Toast.makeText(this, "尚未连接", Toast.LENGTH_SHORT).show();
            return;
        }
        byte mods = (byte) (currentModifiers() | HidKeycodes.MOD_LEFT_CTRL);
        hid.sendTimedChord(mods, HidKeycodes.KEY_SPACE, currentModifiers());
    }

    /** Caps double-tap: toggle Caps Lock and the lamp. */
    private void toggleCapsLock() {
        KeyFeedback.tick(this);
        if (hid == null || !hid.isConnected()) {
            Toast.makeText(this, "尚未连接", Toast.LENGTH_SHORT).show();
            return;
        }
        hid.sendKeyStroke(currentModifiers(), HidKeycodes.KEY_CAPSLOCK);
        capsLockOn = !capsLockOn;
        refreshCapsLamp(false);
    }

    private void refreshCapsLamp(boolean pressed) {
        if (capsLamp == null) {
            return;
        }
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        int ink = pressed ? bg : fg;
        GradientDrawable lamp = new GradientDrawable();
        lamp.setShape(GradientDrawable.OVAL);
        lamp.setStroke(dp(1), ink);
        lamp.setColor(capsLockOn ? ink : Color.TRANSPARENT);
        capsLamp.setBackground(lamp);
    }

    /**
     * Mac lock: timed Control + Command + Q. Previous tries were Consumer
     * AL Terminal Lock (0x019E) and an immediate Control+Command+Q report.
     */
    private void sendMacLockShortcut() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        byte mods = (byte) (currentModifiers()
                | HidKeycodes.MOD_LEFT_CTRL
                | HidKeycodes.MOD_LEFT_GUI);
        hid.sendTimedChord(mods, HidKeycodes.KEY_Q, currentModifiers());
    }

    /**
     * Mac dictation trigger that a generic HID keyboard can send: tap
     * Left Control twice. Consumer Voice Command 0x00CF was ignored.
     * Set 系统设置 → 键盘 → 听写 → 快捷键 to「连按两次 Control 键」.
     */
    private void sendMacDictationShortcut() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        byte restore = currentModifiers();
        byte ctrl = (byte) (restore | HidKeycodes.MOD_LEFT_CTRL);
        hid.sendDoubleModifierTap(ctrl, restore);
    }

    private void sendMacMissionControl() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        byte mods = (byte) (currentModifiers() | HidKeycodes.MOD_LEFT_CTRL);
        hid.sendTimedChord(mods, HidKeycodes.KEY_UP, currentModifiers());
    }

    private void sendMacAppExpose() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        byte mods = (byte) (currentModifiers() | HidKeycodes.MOD_LEFT_CTRL);
        hid.sendTimedChord(mods, HidKeycodes.KEY_DOWN, currentModifiers());
    }

    /** Show Desktop: Command + F3. */
    private void sendMacShowDesktop() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        byte mods = (byte) (currentModifiers() | HidKeycodes.MOD_LEFT_GUI);
        hid.sendTimedChord(mods, HidKeycodes.KEY_F3, currentModifiers());
    }

    /**
     * Launchpad / Apps: raw F4. Recent macOS defaults to Fn-Shift-A, which a
     * generic HID keyboard cannot emit. Assign 启动台/App to F4 if needed.
     */
    private void sendMacLaunchpad() {
        if (hid == null || !hid.isConnected()) {
            return;
        }
        hid.sendTimedChord(currentModifiers(), HidKeycodes.KEY_F4, currentModifiers());
    }

    private ToggleButton addModToggle(LinearLayout row, String label, float weight) {
        return addModToggle(row, label, weight, 0);
    }

    private ToggleButton addModToggle(LinearLayout row, String label, float weight, int iconRes) {
        ToggleButton tb = new ToggleButton(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        tb.setLayoutParams(lp);
        int align = modifierAlign(label, row);
        if (iconRes != 0) {
            tb.setText("");
            tb.setTextOn("");
            tb.setTextOff("");
            Drawable icon = getResources().getDrawable(iconRes).mutate();
            tb.setForeground(icon);
            tb.setForegroundGravity(align);
            tb.setTag(iconRes);
        } else {
            tb.setText(label);
            tb.setTextOn(label);
            tb.setTextOff(label);
        }
        tb.setAllCaps(false);
        tb.setGravity(align);
        // Shift glyphs sit 2pt farther in than the other edge-aligned keys.
        int inset = iconRes != 0 ? 6 : 4;
        tb.setPadding(dp(inset), 0, dp(inset), 0);
        tb.setMinWidth(0);
        tb.setMinimumWidth(0);
        tb.setMinHeight(0);
        tb.setMinimumHeight(0);
        tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tb.setTypeface(Typeface.DEFAULT_BOLD);
        applyKeyBorder(tb);
        tb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                refreshModAppearance((ToggleButton) buttonView);
                KeyFeedback.tick(MainActivity.this);
            }
        });
        refreshModAppearance(tb);
        row.addView(tb);
        return tb;
    }

    /**
     * Fn short tap = sticky lock like Cmd (toggle F1–F12 layer).
     * Fn long-press = fullscreen gray-mask pad; release ends pad only.
     */
    private Button addFnHoldKey(LinearLayout row, String label, float weight) {
        final Button b = makeKeyButton(label, weight);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    KeyFeedback.tick(MainActivity.this);
                    fnLongTriggered = false;
                    handler.removeCallbacks(enterFnPad);
                    handler.postDelayed(enterFnPad, FN_LONG_MS);
                    return true;
                }
                if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    handler.removeCallbacks(enterFnPad);
                    if (fnPadActive || fnLongTriggered) {
                        fnPadActive = false;
                        fnLongTriggered = false;
                        updateFnPadOverlay();
                    } else if (a == MotionEvent.ACTION_UP) {
                        fnSticky = !fnSticky;
                        highlightFn(fnSticky);
                        refreshFKeyLabels();
                    }
                    return true;
                }
                return true;
            }
        });
        row.addView(b);
        return b;
    }

    private void highlightFn(boolean on) {
        if (fnButton == null) {
            return;
        }
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        GradientDrawable d = new GradientDrawable();
        d.setStroke(dp(2), fg);
        d.setColor(on ? fg : bg);
        fnButton.setBackground(d);
        fnButton.setTextColor(on ? bg : fg);
        styleFnPadHint();
    }

    private void refreshModAppearance(ToggleButton tb) {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        GradientDrawable d = new GradientDrawable();
        d.setStroke(dp(2), fg);
        if (tb.isChecked()) {
            d.setColor(fg);
            tb.setTextColor(bg);
        } else {
            d.setColor(bg);
            tb.setTextColor(fg);
        }
        tb.setBackground(d);
        Drawable fgIcon = tb.getForeground();
        if (fgIcon != null) {
            fgIcon = fgIcon.mutate();
            fgIcon.setColorFilter(tb.isChecked() ? bg : fg, PorterDuff.Mode.SRC_IN);
            tb.setForeground(fgIcon);
        }
    }

    /**
     * First gray-mask fullscreen: overlay covers entire keyboard column
     * (F-row + body + bottom) so there is no blank bottom strip.
     * Only the overlay's bottom-left fn hint is visible; mask is the trackpad.
     */
    private void updateFnPadOverlay() {
        boolean show = fnPadActive;
        if (fnPadOverlay != null) {
            fnPadOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (!show) {
            fnPad.reset();
        }
        if (fnPadHint != null) {
            fnPadHint.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                styleFnPadHint();
                alignFnPadHint();
            }
        }
        // Hide side trackpad while fullscreen pad is up
        if (trackpadColumn != null) {
            if (show) {
                trackpadColumn.setVisibility(View.GONE);
            } else {
                applyPadVisibility();
            }
        }
        refreshFKeyLabels();
    }

    private byte currentModifiers() {
        byte m = 0;
        if (leftCtrl != null && leftCtrl.isChecked()) {
            m |= HidKeycodes.MOD_LEFT_CTRL;
        }
        if (leftOpt != null && leftOpt.isChecked()) {
            m |= HidKeycodes.MOD_LEFT_ALT;
        }
        if (rightOpt != null && rightOpt.isChecked()) {
            m |= HidKeycodes.MOD_RIGHT_ALT;
        }
        if (leftCmd != null && leftCmd.isChecked()) {
            m |= HidKeycodes.MOD_LEFT_GUI;
        }
        if (rightCmd != null && rightCmd.isChecked()) {
            m |= HidKeycodes.MOD_RIGHT_GUI;
        }
        if (leftShift != null && leftShift.isChecked()) {
            m |= HidKeycodes.MOD_LEFT_SHIFT;
        }
        if (rightShift != null && rightShift.isChecked()) {
            m |= HidKeycodes.MOD_RIGHT_SHIFT;
        }
        return m;
    }

    private void tapKey(byte keycode) {
        KeyFeedback.tick(this);
        if (hid == null || !hid.isConnected()) {
            Toast.makeText(this, "尚未连接", Toast.LENGTH_SHORT).show();
            return;
        }
        hid.sendKeyStroke(currentModifiers(), keycode);
        if (keycode != HidKeycodes.KEY_CAPSLOCK
                && ((leftShift != null && leftShift.isChecked())
                || (rightShift != null && rightShift.isChecked()))) {
            if (leftShift != null) {
                leftShift.setChecked(false);
            }
            if (rightShift != null) {
                rightShift.setChecked(false);
            }
        }
    }

    private void wireTrackPad(View pad, final PadGesture g) {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setStroke(dp(2), fg);
        pad.setBackground(d);
        pad.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return g.onTouch(event);
            }
        });
    }

    /** Whole left/right halves are hit targets; circles are visual labels only. */
    private void setupMouseHalves() {
        View left = findViewById(R.id.hitMouseLeft);
        View right = findViewById(R.id.hitMouseRight);
        if (left == null || right == null) {
            return;
        }
        styleCircleMouseLabels();
        left.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return handleMouseButton(event, (byte) 0x01);
            }
        });
        right.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return handleMouseButton(event, (byte) 0x02);
            }
        });
    }

    private boolean handleMouseButton(MotionEvent event, byte mask) {
        if (hid == null || !hid.isConnected()) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                Toast.makeText(this, "尚未连接", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            KeyFeedback.tick(this);
            mouseButtons = (byte) (mouseButtons | mask);
            hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) 0);
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mouseButtons = (byte) (mouseButtons & ~mask);
            hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) 0);
            return true;
        }
        return true;
    }

    private void applyKeyBorder(View v) {
        int fg = AppPrefs.fgColor(this);
        int bg = AppPrefs.bgColor(this);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setStroke(dp(2), fg);
        v.setBackground(d);
        if (v instanceof Button && !(v instanceof ToggleButton)) {
            ((Button) v).setTextColor(fg);
        }
    }

    /** Left-side modifiers sit left; right-side modifiers sit right. */
    private int modifierAlign(String label, LinearLayout row) {
        if ("shift".equals(label)) {
            return row.getChildCount() == 0
                    ? (Gravity.START | Gravity.CENTER_VERTICAL)
                    : (Gravity.END | Gravity.CENTER_VERTICAL);
        }
        // Bottom row: fn/ctrl/opt/cmd then space then cmd/opt.
        if (row == bottomRow || row == findViewById(R.id.bottomRow)) {
            int n = row.getChildCount();
            // fn, ctrl, opt, left cmd
            if (n <= 3) {
                return Gravity.START | Gravity.CENTER_VERTICAL;
            }
            // right cmd, right opt
            if (n == 5 || n == 6) {
                return Gravity.END | Gravity.CENTER_VERTICAL;
            }
        }
        return Gravity.CENTER;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int clampByte(int v) {
        if (v > 127) {
            return 127;
        }
        if (v < -127) {
            return -127;
        }
        return v;
    }

    /**
     * One-finger move, two-finger scroll, three-finger drag, tap/double-tap.
     * Four-finger and five-finger gestures are not implemented.
     */
    private final class PadGesture {
        static final int MODE_NONE = 0;
        static final int MODE_MOVE = 1;
        static final int MODE_TWO_WAIT = 2;
        static final int MODE_SCROLL = 3;
        static final int MODE_THREE = 5;

        static final float SCROLL_SLOP_PX = 8f;

        int mode = MODE_NONE;
        float lastX = -1f;
        float lastY = -1f;
        float scrollLastY = -1f;
        boolean threeDragging;
        long downTime;
        float downX;
        float downY;
        boolean movedEnough;
        float inertiaWheel;
        int inertiaLeft;
        long lastTapTime;
        float lastTapX;
        float lastTapY;

        final Runnable inertiaRunnable = new Runnable() {
            @Override
            public void run() {
                if (inertiaLeft <= 0 || hid == null || !hid.isConnected()) {
                    inertiaLeft = 0;
                    return;
                }
                int tick = clampByte(Math.round(inertiaWheel));
                if (tick != 0) {
                    hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) tick);
                }
                inertiaWheel *= 0.55f;
                inertiaLeft--;
                if (inertiaLeft > 0 && Math.abs(inertiaWheel) >= 0.6f) {
                    handler.postDelayed(this, 40);
                } else {
                    inertiaLeft = 0;
                }
            }
        };

        void reset() {
            handler.removeCallbacks(inertiaRunnable);
            inertiaLeft = 0;
            endThreeDrag();
            mode = MODE_NONE;
            lastX = lastY = scrollLastY = -1f;
        }

        boolean onTouch(MotionEvent event) {
            if (hid == null || !hid.isConnected()) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    Toast.makeText(MainActivity.this, "尚未连接", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            float scale = AppPrefs.scrollScale(MainActivity.this);
            int action = event.getActionMasked();
            int pointers = event.getPointerCount();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    handler.removeCallbacks(inertiaRunnable);
                    inertiaLeft = 0;
                    endThreeDrag();
                    downTime = SystemClock.uptimeMillis();
                    downX = event.getX();
                    downY = event.getY();
                    lastX = downX;
                    lastY = downY;
                    movedEnough = false;
                    mode = MODE_MOVE;
                    scrollLastY = -1f;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    movedEnough = true;
                    handler.removeCallbacks(inertiaRunnable);
                    inertiaLeft = 0;
                    if (pointers >= 3) {
                        beginThreeDrag(event);
                    } else if (pointers == 2) {
                        endThreeDrag();
                        beginTwoFinger(event);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (mode == MODE_THREE || pointers >= 3) {
                        if (mode != MODE_THREE) {
                            beginThreeDrag(event);
                        }
                        moveThreeDrag(event);
                    } else if (pointers >= 2 || mode == MODE_TWO_WAIT
                            || mode == MODE_SCROLL) {
                        handleTwoFingerMove(event, scale);
                    } else {
                        float x = event.getX();
                        float y = event.getY();
                        if (Math.hypot(x - downX, y - downY) > TAP_SLOP_PX) {
                            movedEnough = true;
                        }
                        int dx = clampByte(Math.round(x - lastX));
                        int dy = clampByte(Math.round(y - lastY));
                        lastX = x;
                        lastY = y;
                        if (dx != 0 || dy != 0) {
                            hid.sendMouse(mouseButtons, (byte) dx, (byte) dy, (byte) 0);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_UP: {
                    int remaining = pointers - 1;
                    if (mode == MODE_THREE && remaining < 3) {
                        endThreeDrag();
                    }
                    if (remaining >= 3) {
                        beginThreeDrag(event, event.getActionIndex());
                    } else if (remaining == 2) {
                        beginTwoFinger(event, event.getActionIndex());
                    } else if (remaining <= 1) {
                        if (mode == MODE_SCROLL && Math.abs(inertiaWheel) >= 1f) {
                            inertiaLeft = 5;
                            handler.postDelayed(inertiaRunnable, 40);
                        }
                        mode = MODE_MOVE;
                        scrollLastY = -1f;
                        int idx = event.getActionIndex() == 0 ? 1 : 0;
                        if (idx < pointers) {
                            lastX = event.getX(idx);
                            lastY = event.getY(idx);
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean wasMulti = mode == MODE_SCROLL
                            || mode == MODE_TWO_WAIT || mode == MODE_THREE;
                    if (mode == MODE_SCROLL && Math.abs(inertiaWheel) >= 1f && inertiaLeft == 0) {
                        inertiaLeft = 5;
                        handler.postDelayed(inertiaRunnable, 40);
                    }
                    endThreeDrag();
                    mode = MODE_NONE;
                    scrollLastY = -1f;
                    lastX = -1f;
                    lastY = -1f;
                    if (action == MotionEvent.ACTION_UP && !wasMulti && !movedEnough
                            && SystemClock.uptimeMillis() - downTime < TAP_MS) {
                        long now = SystemClock.uptimeMillis();
                        boolean isDouble = (now - lastTapTime) <= TAP_MS
                                && Math.hypot(downX - lastTapX, downY - lastTapY) < TAP_SLOP_PX * 2;
                        lastTapTime = now;
                        lastTapX = downX;
                        lastTapY = downY;
                        KeyFeedback.tick(MainActivity.this);
                        hid.sendMouse((byte) 0x01, (byte) 0, (byte) 0, (byte) 0);
                        hid.sendMouse((byte) 0x00, (byte) 0, (byte) 0, (byte) 0);
                        if (isDouble) {
                            // double-tap already delivered as two clicks
                        }
                    }
                    return true;
                }
                default:
                    return true;
            }
        }

        private void beginTwoFinger(MotionEvent event) {
            beginTwoFinger(event, -1);
        }

        private void beginTwoFinger(MotionEvent event, int ignoreIndex) {
            endThreeDrag();
            mode = MODE_TWO_WAIT;
            scrollLastY = averageY(event, ignoreIndex);
        }

        private void handleTwoFingerMove(MotionEvent event, float scale) {
            if (event.getPointerCount() < 2) {
                return;
            }
            float ay = averageY(event, -1);
            if (mode == MODE_TWO_WAIT) {
                float yDelta = Math.abs(ay - scrollLastY);
                if (yDelta >= SCROLL_SLOP_PX) {
                    mode = MODE_SCROLL;
                } else {
                    return;
                }
            }
            if (mode != MODE_SCROLL) {
                mode = MODE_SCROLL;
            }
            if (scrollLastY >= 0f) {
                float dy = scrollLastY - ay;
                int wheel = clampByte(Math.round(dy * scale));
                if (wheel != 0) {
                    hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) wheel);
                    inertiaWheel = wheel;
                }
            }
            scrollLastY = ay;
        }

        private void beginThreeDrag(MotionEvent event) {
            beginThreeDrag(event, -1);
        }

        private void beginThreeDrag(MotionEvent event, int ignoreIndex) {
            mode = MODE_THREE;
            lastX = averageX(event, ignoreIndex);
            lastY = averageY(event, ignoreIndex);
            if (!threeDragging && hid != null) {
                hid.sendMouse((byte) (mouseButtons | 0x01), (byte) 0, (byte) 0, (byte) 0);
                threeDragging = true;
            }
        }

        private void moveThreeDrag(MotionEvent event) {
            float x = averageX(event, -1);
            float y = averageY(event, -1);
            int dx = clampByte(Math.round(x - lastX));
            int dy = clampByte(Math.round(y - lastY));
            lastX = x;
            lastY = y;
            if (dx != 0 || dy != 0) {
                hid.sendMouse((byte) (mouseButtons | 0x01), (byte) dx, (byte) dy, (byte) 0);
            }
        }

        private void endThreeDrag() {
            if (!threeDragging || hid == null) {
                threeDragging = false;
                return;
            }
            hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) 0);
            threeDragging = false;
        }

        private float pointerSpan(MotionEvent event, int ignoreIndex) {
            int i0 = -1;
            int i1 = -1;
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (i == ignoreIndex) {
                    continue;
                }
                if (i0 < 0) {
                    i0 = i;
                } else {
                    i1 = i;
                    break;
                }
            }
            if (i0 < 0 || i1 < 0) {
                return 0f;
            }
            float dx = event.getX(i0) - event.getX(i1);
            float dy = event.getY(i0) - event.getY(i1);
            return (float) Math.hypot(dx, dy);
        }

        private float averageY(MotionEvent event, int ignoreIndex) {
            float sum = 0f;
            int n = 0;
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (i == ignoreIndex) {
                    continue;
                }
                sum += event.getY(i);
                n++;
            }
            return n == 0 ? 0f : sum / n;
        }

        private float averageX(MotionEvent event, int ignoreIndex) {
            float sum = 0f;
            int n = 0;
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (i == ignoreIndex) {
                    continue;
                }
                sum += event.getX(i);
                n++;
            }
            return n == 0 ? 0f : sum / n;
        }
    }
}
