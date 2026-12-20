package com.hidphone.kbmouse;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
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
    private Button padToggleBtn;
    private LinearLayout bottomRow;
    private View homeRoot;
    private View fKeyRow;
    private final java.util.ArrayList<Button> fKeyButtons = new java.util.ArrayList<>();
    private final java.util.ArrayList<String> fKeyMediaLabels = new java.util.ArrayList<>();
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
    }

    private void applyPadVisibility() {
        trackpadColumn.setVisibility(padExpanded ? View.VISIBLE : View.GONE);
        if (padToggleBtn != null && !fnPadActive) {
            padToggleBtn.setText(padExpanded ? R.string.btn_pad_hide : R.string.btn_pad_show);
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
        fKeyButtons.clear();
        fKeyMediaLabels.clear();
        fKeyPlainLabels.clear();

        addKey(fRow, "esc", 1.05f, HidKeycodes.KEY_ESC);
        addFKey(fRow, "F1\n☀−", "F1", HidKeycodes.KEY_F1, HidDescriptors.CONSUMER_BRIGHTNESS_DOWN);
        addFKey(fRow, "F2\n☀+", "F2", HidKeycodes.KEY_F2, HidDescriptors.CONSUMER_BRIGHTNESS_UP);
        addFKey(fRow, "F3\n▦", "F3", HidKeycodes.KEY_F3, HidDescriptors.CONSUMER_MISSION_CONTROL);
        addFKey(fRow, "F4\n🔍", "F4", HidKeycodes.KEY_F4, HidDescriptors.CONSUMER_SPOTLIGHT);
        addFKey(fRow, "F5\n🎤", "F5", HidKeycodes.KEY_F5, HidDescriptors.CONSUMER_DICTATION);
        addFKey(fRow, "F6\n🔒", "F6", HidKeycodes.KEY_F6, HidDescriptors.CONSUMER_FOCUS_DND);
        addFKey(fRow, "F7\n⏮", "F7", HidKeycodes.KEY_F7, HidDescriptors.CONSUMER_SCAN_PREV);
        addFKey(fRow, "F8\n⏯", "F8", HidKeycodes.KEY_F8, HidDescriptors.CONSUMER_PLAY_PAUSE);
        addFKey(fRow, "F9\n⏭", "F9", HidKeycodes.KEY_F9, HidDescriptors.CONSUMER_SCAN_NEXT);
        addFKey(fRow, "F10\n🔇", "F10", HidKeycodes.KEY_F10, HidDescriptors.CONSUMER_MUTE);
        addFKey(fRow, "F11\n🔉", "F11", HidKeycodes.KEY_F11, HidDescriptors.CONSUMER_VOL_DOWN);
        addFKey(fRow, "F12\n🔊", "F12", HidKeycodes.KEY_F12, HidDescriptors.CONSUMER_VOL_UP);
        padToggleBtn = addActionKey(fRow, padExpanded ? "收起" : "触控", 0.75f);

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
        addKey(num, "delete", 1.3f, HidKeycodes.KEY_BACKSPACE);
        body.addView(num);

        // Widen Tab; narrow right punctuation so letters shift toward center
        LinearLayout qwerty = newRow();
        addKey(qwerty, "tab", 1.55f, HidKeycodes.KEY_TAB);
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
        addKey(home, "caps", 1.7f, HidKeycodes.KEY_CAPSLOCK);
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
        addKey(home, "return", 1.1f, HidKeycodes.KEY_ENTER);
        body.addView(home);

        LinearLayout shiftRow = newRow();
        leftShift = addModToggle(shiftRow, "shift", 1.85f);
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
        rightShift = addModToggle(shiftRow, "shift", 1.85f);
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

    private void addFKey(LinearLayout row, String mediaLabel, String plainLabel,
                         final byte fKeycode, final int consumerUsage) {
        Button b = makeKeyButton(mediaLabel, 1f);
        fKeyButtons.add(b);
        fKeyMediaLabels.add(mediaLabel);
        fKeyPlainLabels.add(plainLabel);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeyFeedback.tick(MainActivity.this);
                if (hid == null || !hid.isConnected()) {
                    Toast.makeText(MainActivity.this, "尚未连接", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (fnSticky) {
                    hid.sendKeyStroke(currentModifiers(), fKeycode);
                } else if (consumerUsage != 0) {
                    hid.sendConsumerStroke(consumerUsage);
                } else {
                    hid.sendKeyStroke(currentModifiers(), fKeycode);
                }
            }
        });
        row.addView(b);
    }

    private void refreshFKeyLabels() {
        for (int i = 0; i < fKeyButtons.size(); i++) {
            fKeyButtons.get(i).setText(fnSticky ? fKeyPlainLabels.get(i) : fKeyMediaLabels.get(i));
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

    private ToggleButton addModToggle(LinearLayout row, String label, float weight) {
        ToggleButton tb = new ToggleButton(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(1), dp(1), dp(1), dp(1));
        tb.setLayoutParams(lp);
        tb.setText(label);
        tb.setTextOn(label);
        tb.setTextOff(label);
        tb.setAllCaps(false);
        tb.setGravity(Gravity.CENTER);
        tb.setPadding(0, 0, 0, 0);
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

    /** One-finger move, two-finger scroll (+inertia), tap/double-tap, drag with buttons. */
    private final class PadGesture {
        float lastX = -1f;
        float lastY = -1f;
        float scrollLastY = -1f;
        boolean scrollMode;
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
            scrollMode = false;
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
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    handler.removeCallbacks(inertiaRunnable);
                    inertiaLeft = 0;
                    downTime = SystemClock.uptimeMillis();
                    downX = event.getX();
                    downY = event.getY();
                    lastX = downX;
                    lastY = downY;
                    movedEnough = false;
                    scrollMode = false;
                    scrollLastY = -1f;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() >= 2) {
                        scrollMode = true;
                        scrollLastY = averageY(event);
                        movedEnough = true;
                        handler.removeCallbacks(inertiaRunnable);
                        inertiaLeft = 0;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scrollMode || event.getPointerCount() >= 2) {
                        scrollMode = true;
                        float ay = averageY(event);
                        if (scrollLastY >= 0f) {
                            float dy = scrollLastY - ay;
                            int wheel = clampByte(Math.round(dy * scale));
                            if (wheel != 0) {
                                hid.sendMouse(mouseButtons, (byte) 0, (byte) 0, (byte) wheel);
                                inertiaWheel = wheel;
                            }
                        }
                        scrollLastY = ay;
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
                case MotionEvent.ACTION_POINTER_UP:
                    if (event.getPointerCount() <= 2) {
                        if (scrollMode && Math.abs(inertiaWheel) >= 1f) {
                            inertiaLeft = 5;
                            handler.postDelayed(inertiaRunnable, 40);
                        }
                        scrollMode = false;
                        scrollLastY = -1f;
                        int idx = event.getActionIndex() == 0 ? 1 : 0;
                        if (idx < event.getPointerCount()) {
                            lastX = event.getX(idx);
                            lastY = event.getY(idx);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean wasScroll = scrollMode;
                    if (wasScroll && Math.abs(inertiaWheel) >= 1f && inertiaLeft == 0) {
                        inertiaLeft = 5;
                        handler.postDelayed(inertiaRunnable, 40);
                    }
                    scrollMode = false;
                    scrollLastY = -1f;
                    lastX = -1f;
                    lastY = -1f;
                    if (action == MotionEvent.ACTION_UP && !wasScroll && !movedEnough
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

        private float averageY(MotionEvent event) {
            float sum = 0f;
            int n = event.getPointerCount();
            for (int i = 0; i < n; i++) {
                sum += event.getY(i);
            }
            return sum / Math.max(1, n);
        }
    }
}
