package com.hidphone.kbmouse;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Compact two-column settings (scrollable). */
public class SettingsActivity extends Activity implements HidController.Listener {

    private static final int REQ_ENABLE_BT = 1001;
    private static final int REQ_DISCOVERABLE = 1002;
    private static final int DISCOVERABLE_SECONDS = 300;

    private TextView statusBt;
    private TextView statusHid;
    private TextView statusConn;
    private TextView detailText;
    private TextView brightnessLabel;
    private TextView soundVolLabel;
    private SeekBar brightnessSeek;
    private SeekBar soundVolSeek;
    private HidController hid;
    private final HidController.Listener self = this;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(wrapSettingsContext(newBase));
    }

    /**
     * Ignore system font scale and map the landscape short side to 360dp
     * so the settings page scales with the screen and still fits one page.
     */
    private static Context wrapSettingsContext(Context base) {
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.fontScale = 1f;
        DisplayMetrics dm = base.getResources().getDisplayMetrics();
        int shortSide = Math.min(dm.widthPixels, dm.heightPixels);
        float density = shortSide / 360f;
        if (density < 1f) {
            density = 1f;
        }
        cfg.densityDpi = Math.round(density * 160f);
        return base.createConfigurationContext(cfg);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppPrefs.applyImmersive(this);
        setContentView(R.layout.activity_settings);
        AppPrefs.applyDisplay(this);
        applySettingsTheme();
        KeyFeedback.ensureLoaded(this);

        statusBt = findViewById(R.id.statusBt);
        statusHid = findViewById(R.id.statusHid);
        statusConn = findViewById(R.id.statusConn);
        detailText = findViewById(R.id.detailText);
        brightnessLabel = findViewById(R.id.brightnessLabel);
        soundVolLabel = findViewById(R.id.soundVolLabel);
        brightnessSeek = findViewById(R.id.brightnessSeek);
        soundVolSeek = findViewById(R.id.soundVolSeek);
        hid = HidSession.get(this);
        TextView versionText = findViewById(R.id.versionText);
        String versionName = "1.1.4";
        try {
            versionName = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        versionText.setText(getString(R.string.version_label, versionName));

        findViewById(R.id.btnStart).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startConnectableFlow();
            }
        });
        findViewById(R.id.btnStop).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hid.stopAdvertisingAndUnregister();
            }
        });
        findViewById(R.id.btnRefresh).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hid.refreshStatus();
            }
        });
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        wireMode(R.id.fbOff, AppPrefs.FB_OFF);
        wireMode(R.id.fbVib, AppPrefs.FB_VIBRATE);
        wireMode(R.id.fbSnd, AppPrefs.FB_SOUND);
        wireMode(R.id.fbBoth, AppPrefs.FB_BOTH);

        wireHaptic(R.id.hapticOff, Haptics.OFF);
        wireHaptic(R.id.hapticLow, Haptics.LOW);
        wireHaptic(R.id.hapticMed, Haptics.MED);
        wireHaptic(R.id.hapticHigh, Haptics.HIGH);

        wireStyle(R.id.styleMagic, AppPrefs.STYLE_MAGIC);
        wireStyle(R.id.styleBb, AppPrefs.STYLE_BB);
        wireStyle(R.id.styleMech, AppPrefs.STYLE_MECH);

        wireScroll(R.id.scrollLow, AppPrefs.SCROLL_LOW);
        wireScroll(R.id.scrollMed, AppPrefs.SCROLL_MED);
        wireScroll(R.id.scrollHigh, AppPrefs.SCROLL_HIGH);

        findViewById(R.id.btnKeepOn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setKeepScreenOn(SettingsActivity.this, true);
                AppPrefs.applyDisplay(SettingsActivity.this);
                refreshAll();
            }
        });
        findViewById(R.id.btnAllowDim).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setKeepScreenOn(SettingsActivity.this, false);
                AppPrefs.applyDisplay(SettingsActivity.this);
                refreshAll();
            }
        });

        findViewById(R.id.themeLight).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setDarkTheme(SettingsActivity.this, false);
                applySettingsTheme();
                refreshAll();
            }
        });
        findViewById(R.id.themeDark).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setDarkTheme(SettingsActivity.this, true);
                applySettingsTheme();
                refreshAll();
            }
        });

        brightnessSeek.setProgress(AppPrefs.getBrightnessPct(this));
        brightnessSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                AppPrefs.setBrightnessPct(SettingsActivity.this, progress);
                AppPrefs.applyDisplay(SettingsActivity.this);
                brightnessLabel.setText(getString(R.string.brightness_label, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        soundVolSeek.setProgress(AppPrefs.getSoundVolume(this));
        soundVolSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                AppPrefs.setSoundVolume(SettingsActivity.this, progress);
                soundVolLabel.setText(getString(R.string.sound_vol_label, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                KeyFeedback.tick(SettingsActivity.this);
            }
        });

        refreshAll();
    }

    private void wireMode(int id, final int mode) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setFeedbackMode(SettingsActivity.this, mode);
                refreshAll();
                KeyFeedback.tick(SettingsActivity.this);
            }
        });
    }

    private void wireHaptic(int id, final int level) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Haptics.setLevel(SettingsActivity.this, level);
                refreshAll();
                KeyFeedback.tick(SettingsActivity.this);
            }
        });
    }

    private void wireStyle(int id, final int style) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setSoundStyle(SettingsActivity.this, style);
                refreshAll();
                KeyFeedback.tick(SettingsActivity.this);
            }
        });
    }

    private void wireScroll(int id, final int sens) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppPrefs.setScrollSensitivity(SettingsActivity.this, sens);
                refreshAll();
            }
        });
    }

    private void refreshAll() {
        int mode = AppPrefs.getFeedbackMode(this);
        select(R.id.fbOff, mode == AppPrefs.FB_OFF);
        select(R.id.fbVib, mode == AppPrefs.FB_VIBRATE);
        select(R.id.fbSnd, mode == AppPrefs.FB_SOUND);
        select(R.id.fbBoth, mode == AppPrefs.FB_BOTH);

        int h = Haptics.getLevel(this);
        select(R.id.hapticOff, h == Haptics.OFF);
        select(R.id.hapticLow, h == Haptics.LOW);
        select(R.id.hapticMed, h == Haptics.MED);
        select(R.id.hapticHigh, h == Haptics.HIGH);

        int st = AppPrefs.getSoundStyle(this);
        select(R.id.styleMagic, st == AppPrefs.STYLE_MAGIC);
        select(R.id.styleBb, st == AppPrefs.STYLE_BB);
        select(R.id.styleMech, st == AppPrefs.STYLE_MECH);

        int sc = AppPrefs.getScrollSensitivity(this);
        select(R.id.scrollLow, sc == AppPrefs.SCROLL_LOW);
        select(R.id.scrollMed, sc == AppPrefs.SCROLL_MED);
        select(R.id.scrollHigh, sc == AppPrefs.SCROLL_HIGH);

        boolean keep = AppPrefs.isKeepScreenOn(this);
        select(R.id.btnKeepOn, keep);
        select(R.id.btnAllowDim, !keep);

        boolean dark = AppPrefs.isDarkTheme(this);
        select(R.id.themeLight, !dark);
        select(R.id.themeDark, dark);

        int bp = AppPrefs.getBrightnessPct(this);
        brightnessSeek.setProgress(bp);
        brightnessLabel.setText(getString(R.string.brightness_label, bp));

        int sv = AppPrefs.getSoundVolume(this);
        soundVolSeek.setProgress(sv);
        soundVolLabel.setText(getString(R.string.sound_vol_label, sv));
    }

    private void select(int id, boolean on) {
        // Settings chrome is always 浅色
        Button b = findViewById(id);
        GradientDrawable d = new GradientDrawable();
        d.setStroke(dp(2), Color.BLACK);
        d.setColor(on ? Color.BLACK : Color.WHITE);
        b.setBackground(d);
        b.setTextColor(on ? Color.WHITE : Color.BLACK);
        b.setAllCaps(false);
    }

    /** Settings page always stays light, even when home appearance is 深色. */
    private void applySettingsTheme() {
        View root = findViewById(R.id.settingsRoot);
        if (root != null) {
            root.setBackgroundColor(Color.WHITE);
        } else {
            View content = findViewById(android.R.id.content);
            if (content != null) {
                content.setBackgroundColor(Color.WHITE);
            }
        }
        getWindow().getDecorView().setBackgroundColor(Color.WHITE);
        tintTextTree(findViewById(android.R.id.content), Color.BLACK);
    }

    private void tintTextTree(View v, int fg) {
        if (v == null) {
            return;
        }
        if (v instanceof TextView && !(v instanceof Button)) {
            ((TextView) v).setTextColor(fg);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintTextTree(g.getChildAt(i), fg);
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppPrefs.applyImmersive(this);
        AppPrefs.applyDisplay(this);
        applySettingsTheme();
        HidSession.setListener(self);
        ensureBluetooth();
        refreshAll();
    }

    @Override
    protected void onPause() {
        HidSession.clearListener(self);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            AppPrefs.applyImmersive(this);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                hid.start();
            } else {
                statusBt.setText(getString(R.string.status_bt, "关"));
                statusHid.setText(getString(R.string.status_hid, "—"));
                statusConn.setText(getString(R.string.status_conn, "未连接"));
                detailText.setText("请开启蓝牙");
            }
            return;
        }
        if (requestCode == REQ_DISCOVERABLE) {
            String err = hid.startConnectable();
            if (err != null) {
                Toast.makeText(this, err, Toast.LENGTH_LONG).show();
            } else if (resultCode == RESULT_CANCELED) {
                detailText.setText("未授权可发现；仍已 registerApp");
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private void ensureBluetooth() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            statusBt.setText(getString(R.string.status_bt, "无"));
            statusHid.setText(getString(R.string.status_hid, "—"));
            statusConn.setText(getString(R.string.status_conn, "未连接"));
            return;
        }
        if (!adapter.isEnabled()) {
            try {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE_BT);
            } catch (Throwable t) {
                detailText.setText("请手动打开蓝牙");
            }
        } else {
            hid.start();
            hid.tryAutoReconnect();
        }
    }

    private void startConnectableFlow() {
        if (!hid.isBluetoothOn()) {
            ensureBluetooth();
            Toast.makeText(this, "请先打开蓝牙", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hid.isProfileReady()) {
            Toast.makeText(this, "HID Device 不可用", Toast.LENGTH_LONG).show();
            hid.refreshStatus();
            return;
        }
        Intent discover = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        discover.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_SECONDS);
        try {
            startActivityForResult(discover, REQ_DISCOVERABLE);
        } catch (Throwable t) {
            String err = hid.startConnectable();
            if (err != null) {
                Toast.makeText(this, err, Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onStatus(boolean btOn, boolean profileReady, boolean registered,
                         String connectionLabel, String detail) {
        statusBt.setText(getString(R.string.status_bt, btOn ? "开" : "关"));
        statusHid.setText(getString(R.string.status_hid,
                profileReady ? (registered ? "已注册" : "可用") : "不可用"));
        statusConn.setText(getString(R.string.status_conn, connectionLabel));
        detailText.setText(detail == null ? "" : detail);
    }

    @Override
    public void onHostChanged(BluetoothDevice host) {
    }
}
