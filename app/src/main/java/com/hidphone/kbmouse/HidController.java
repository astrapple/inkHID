package com.hidphone.kbmouse;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppQosSettings;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.Executor;

/**
 * Thin wrapper around {@link BluetoothHidDevice}: register combo keyboard+mouse,
 * become connectable, send reports, tear down.
 */
final class HidController {

    private static final String TAG = "HidController";
    private static final String SDP_NAME = "inkHID";
    private static final String SDP_DESC = "Phone as Bluetooth Keyboard and Mouse";
    private static final String SDP_PROVIDER = "inkHID";
    private static final String ADAPTER_NAME = "inkHID";

    interface Listener {
        void onStatus(boolean btOn, boolean profileReady, boolean registered,
                      String connectionLabel, String detail);

        void onHostChanged(BluetoothDevice host);
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final Executor callbackExecutor = new Executor() {
        @Override
        public void execute(Runnable command) {
            mainHandler.post(command);
        }
    };

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice hostDevice;
    private boolean proxyReady;
    private boolean registered;
    private boolean discoverableRequested;
    private int connectionState = BluetoothProfile.STATE_DISCONNECTED;

    private final BluetoothProfile.ServiceListener profileListener =
            new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile != BluetoothProfile.HID_DEVICE) {
                        return;
                    }
                    hidDevice = (BluetoothHidDevice) proxy;
                    proxyReady = true;
                    emitStatus("HID Device 配置文件已就绪");
                    // Auto re-register + reconnect if we were previously using HID
                    ensureNamedAdapter();
                    tryAutoReconnect();
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    if (profile != BluetoothProfile.HID_DEVICE) {
                        return;
                    }
                    proxyReady = false;
                    registered = false;
                    hidDevice = null;
                    hostDevice = null;
                    connectionState = BluetoothProfile.STATE_DISCONNECTED;
                    emitStatus("HID Device 配置文件已断开");
                }
            };

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @Override
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            HidController.this.registered = registered;
            if (!registered) {
                hostDevice = null;
                connectionState = BluetoothProfile.STATE_DISCONNECTED;
            }
            emitStatus(registered ? "已注册为 HID 设备" : "已取消 HID 注册");
            if (registered) {
                tryConnectBondedHosts();
            }
            if (listener != null) {
                listener.onHostChanged(hostDevice);
            }
        }

        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            connectionState = state;
            if (state == BluetoothProfile.STATE_CONNECTED) {
                hostDevice = device;
                // Connected: stop advertising if possible
                stopDiscoverable();
                emitStatus("已连接到主机：" + safeName(device));
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                if (hostDevice != null && hostDevice.equals(device)) {
                    hostDevice = null;
                }
                emitStatus("与主机断开");
            } else if (state == BluetoothProfile.STATE_CONNECTING) {
                emitStatus("正在连接…");
            } else if (state == BluetoothProfile.STATE_DISCONNECTING) {
                emitStatus("正在断开…");
            } else {
                emitStatus("连接状态：" + state);
            }
            if (listener != null) {
                listener.onHostChanged(hostDevice);
            }
        }

        @Override
        public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
            if (hidDevice == null) {
                return;
            }
            byte[] data;
            if (id == HidDescriptors.REPORT_ID_KEYBOARD) {
                data = new byte[HidDescriptors.KEYBOARD_REPORT_LEN];
            } else if (id == HidDescriptors.REPORT_ID_MOUSE) {
                data = new byte[HidDescriptors.MOUSE_REPORT_LEN];
            } else if (id == HidDescriptors.REPORT_ID_CONSUMER) {
                data = new byte[HidDescriptors.CONSUMER_REPORT_LEN];
            } else {
                data = new byte[Math.max(0, bufferSize)];
            }
            boolean ok = hidDevice.replyReport(device, type, id, data);
            Log.d(TAG, "onGetReport id=" + id + " reply=" + ok);
        }

        @Override
        public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
            // Keyboard LEDs etc. — acknowledge by doing nothing beyond log
            Log.d(TAG, "onSetReport id=" + id + " len=" + (data == null ? 0 : data.length));
        }

        @Override
        public void onSetProtocol(BluetoothDevice device, byte protocol) {
            Log.d(TAG, "onSetProtocol " + protocol);
        }

        @Override
        public void onInterruptData(BluetoothDevice device, byte reportId, byte[] data) {
            // Host→device output reports (e.g. LEDs); ignore
        }

        @Override
        public void onVirtualCableUnplug(BluetoothDevice device) {
            if (hostDevice != null && hostDevice.equals(device)) {
                hostDevice = null;
            }
            connectionState = BluetoothProfile.STATE_DISCONNECTED;
            emitStatus("虚拟线缆已拔出");
            if (listener != null) {
                listener.onHostChanged(null);
            }
        }
    };

    HidController(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
    }

    void start() {
        adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            proxyReady = false;
            emitStatus("本机无蓝牙适配器");
            return;
        }
        if (!adapter.isEnabled()) {
            emitStatus("蓝牙未开启");
            return;
        }
        if (proxyReady && hidDevice != null) {
            emitStatus("HID Device 配置文件已就绪");
            tryAutoReconnect();
            return;
        }
        boolean ok = adapter.getProfileProxy(appContext, profileListener,
                BluetoothProfile.HID_DEVICE);
        if (!ok) {
            proxyReady = false;
            emitStatus("getProfileProxy 失败（可能不支持 HID Device）");
        }
    }

    void stop() {
        stopAdvertisingAndUnregister();
        if (adapter != null && hidDevice != null) {
            try {
                adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice);
            } catch (Throwable ignored) {
            }
        }
        hidDevice = null;
        proxyReady = false;
        registered = false;
        hostDevice = null;
        connectionState = BluetoothProfile.STATE_DISCONNECTED;
    }

    boolean isBluetoothOn() {
        return adapter != null && adapter.isEnabled();
    }

    boolean isProfileReady() {
        return proxyReady && hidDevice != null;
    }

    boolean isRegistered() {
        return registered;
    }

    boolean isConnected() {
        return connectionState == BluetoothProfile.STATE_CONNECTED && hostDevice != null;
    }

    BluetoothDevice getHost() {
        return hostDevice;
    }

    /**
     * Register HID app and request discoverable so Mac can pair.
     *
     * @return null on success, otherwise an error message
     */
    String startConnectable() {
        if (adapter == null || !adapter.isEnabled()) {
            return "请先打开蓝牙";
        }
        if (hidDevice == null || !proxyReady) {
            return "HID Device 配置文件不可用";
        }

        ensureNamedAdapter();

        if (!registered) {
            String err = registerHidApp();
            if (err != null) {
                return err;
            }
        } else {
            tryConnectBondedHosts();
        }

        // Discoverability is requested by Settings via ACTION_REQUEST_DISCOVERABLE.
        discoverableRequested = true;
        emitStatus("已注册为「inkHID」；请在 Mac 蓝牙中添加/重连");
        return null;
    }

    private void ensureNamedAdapter() {
        if (adapter == null) {
            return;
        }
        try {
            String cur = adapter.getName();
            if (cur == null || !ADAPTER_NAME.equals(cur)) {
                adapter.setName(ADAPTER_NAME);
            }
        } catch (Throwable t) {
            Log.w(TAG, "setName failed", t);
        }
    }

    private String registerHidApp() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                SDP_NAME,
                SDP_DESC,
                SDP_PROVIDER,
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HidDescriptors.combinedDescriptor());

        BluetoothHidDeviceAppQosSettings inQos = new BluetoothHidDeviceAppQosSettings(
                BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                800, 9, 0, 11250,
                BluetoothHidDeviceAppQosSettings.MAX);
        BluetoothHidDeviceAppQosSettings outQos = new BluetoothHidDeviceAppQosSettings(
                BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                800, 9, 0, 11250,
                BluetoothHidDeviceAppQosSettings.MAX);

        boolean ok;
        try {
            ok = hidDevice.registerApp(sdp, inQos, outQos, callbackExecutor, hidCallback);
        } catch (Throwable t) {
            return "registerApp 异常：" + t.getClass().getSimpleName();
        }
        if (!ok) {
            return "registerApp 返回失败";
        }
        return null;
    }

    /**
     * After app start / BT HID ready: if a bonded host exists, register (if needed)
     * and call {@link BluetoothHidDevice#connect}. Mac tip: Cancel + reconnect, not Ignore.
     */
    void tryAutoReconnect() {
        if (adapter == null || !adapter.isEnabled() || hidDevice == null || !proxyReady) {
            return;
        }
        if (isConnected()) {
            return;
        }
        ensureNamedAdapter();
        java.util.Set<BluetoothDevice> bonded;
        try {
            bonded = adapter.getBondedDevices();
        } catch (Throwable t) {
            Log.w(TAG, "getBondedDevices", t);
            return;
        }
        if (bonded == null || bonded.isEmpty()) {
            return;
        }
        if (!registered) {
            String err = registerHidApp();
            if (err != null) {
                Log.w(TAG, "auto register: " + err);
                return;
            }
            // connect happens in onAppStatusChanged when registered becomes true
            return;
        }
        tryConnectBondedHosts();
    }

    private void tryConnectBondedHosts() {
        if (hidDevice == null || adapter == null || isConnected()) {
            return;
        }
        try {
            java.util.Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded == null || bonded.isEmpty()) {
                emitStatus("已注册；无已配对主机，请在 Mac 上连接「inkHID」");
                return;
            }
            for (BluetoothDevice d : bonded) {
                try {
                    boolean ok = hidDevice.connect(d);
                    Log.d(TAG, "connect " + d.getAddress() + " -> " + ok);
                    if (ok) {
                        emitStatus("正在重连：" + safeName(d));
                        // First successful initiate; host may also connect
                        break;
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "connect failed", t);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "tryConnectBondedHosts", t);
        }
    }

    /** Disconnect host and unregister / stop discoverable. */
    void stopAdvertisingAndUnregister() {
        stopDiscoverable();
        if (hidDevice != null) {
            try {
                if (hostDevice != null) {
                    hidDevice.disconnect(hostDevice);
                }
            } catch (Throwable ignored) {
            }
            try {
                hidDevice.unregisterApp();
            } catch (Throwable ignored) {
            }
        }
        registered = false;
        hostDevice = null;
        connectionState = BluetoothProfile.STATE_DISCONNECTED;
        emitStatus("已停止广播并注销 HID");
        if (listener != null) {
            listener.onHostChanged(null);
        }
    }

    void stopDiscoverable() {
        discoverableRequested = false;
        if (adapter == null) {
            return;
        }
        // setScanMode is not a public SDK method on API 30; best-effort via reflection.
        try {
            java.lang.reflect.Method m = BluetoothAdapter.class.getMethod(
                    "setScanMode", int.class);
            m.invoke(adapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE);
        } catch (Throwable t) {
            Log.w(TAG, "stopDiscoverable reflection failed (will expire by duration)", t);
        }
    }

    boolean sendKeyboard(byte modifiers, byte[] keys6) {
        if (!isConnected() || hidDevice == null || hostDevice == null) {
            return false;
        }
        byte[] report = new byte[HidDescriptors.KEYBOARD_REPORT_LEN];
        report[0] = modifiers;
        report[1] = 0;
        if (keys6 != null) {
            int n = Math.min(6, keys6.length);
            System.arraycopy(keys6, 0, report, 2, n);
        }
        return hidDevice.sendReport(hostDevice, HidDescriptors.REPORT_ID_KEYBOARD, report);
    }

    boolean sendKeyStroke(byte modifiers, byte keycode) {
        byte[] keys = new byte[]{keycode, 0, 0, 0, 0, 0};
        boolean down = sendKeyboard(modifiers, keys);
        boolean up = sendKeyboard(modifiers, new byte[6]);
        return down && up;
    }

    /**
     * Hold modifiers, tap {@code keycode}, then restore {@code restoreModifiers}.
     * Reports are spaced so macOS is more likely to see a real chord.
     */
    void sendTimedChord(final byte modifiers, final byte keycode, final byte restoreModifiers) {
        sendKeyboard(modifiers, new byte[6]);
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                sendKeyboard(modifiers, new byte[]{keycode, 0, 0, 0, 0, 0});
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        sendKeyboard(modifiers, new byte[6]);
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                sendKeyboard(restoreModifiers, new byte[6]);
                            }
                        }, 30);
                    }
                }, 45);
            }
        }, 25);
    }

    /** Two taps of one modifier, used as a dictation trigger Mac can bind. */
    void sendDoubleModifierTap(final byte modifier, final byte restoreModifiers) {
        sendKeyboard(modifier, new byte[6]);
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                sendKeyboard(restoreModifiers, new byte[6]);
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        sendKeyboard(modifier, new byte[6]);
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                sendKeyboard(restoreModifiers, new byte[6]);
                            }
                        }, 35);
                    }
                }, 90);
            }
        }, 35);
    }

    boolean sendMouse(byte buttons, byte dx, byte dy, byte wheel) {
        if (!isConnected() || hidDevice == null || hostDevice == null) {
            return false;
        }
        byte[] report = new byte[]{buttons, dx, dy, wheel};
        return hidDevice.sendReport(hostDevice, HidDescriptors.REPORT_ID_MOUSE, report);
    }

    /** Send a Consumer Control usage (16-bit LE), then release (0). */
    boolean sendConsumerStroke(int usage) {
        if (!isConnected() || hidDevice == null || hostDevice == null) {
            return false;
        }
        byte[] down = new byte[]{(byte) (usage & 0xFF), (byte) ((usage >> 8) & 0xFF)};
        byte[] up = new byte[]{0, 0};
        boolean a = hidDevice.sendReport(hostDevice, HidDescriptors.REPORT_ID_CONSUMER, down);
        boolean b = hidDevice.sendReport(hostDevice, HidDescriptors.REPORT_ID_CONSUMER, up);
        return a && b;
    }

    private void emitStatus(String detail) {
        if (listener == null) {
            return;
        }
        final boolean btOn = isBluetoothOn();
        final boolean ready = isProfileReady();
        final boolean reg = registered;
        final String conn = connectionLabel();
        final String d = detail;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                listener.onStatus(btOn, ready, reg, conn, d);
            }
        });
    }

    private String connectionLabel() {
        if (connectionState == BluetoothProfile.STATE_CONNECTED) {
            String name = safeName(hostDevice);
            if (name != null && name.length() > 0 && !"?".equals(name)) {
                return "已连接 " + name;
            }
            return "已连接";
        }
        if (registered && discoverableRequested
                && connectionState != BluetoothProfile.STATE_CONNECTING) {
            return "可配对";
        }
        if (connectionState == BluetoothProfile.STATE_CONNECTING) {
            return "可配对";
        }
        return "未连接";
    }

    void refreshStatus() {
        emitStatus("状态已刷新");
    }

    private static String safeName(BluetoothDevice device) {
        if (device == null) {
            return "?";
        }
        try {
            String n = device.getName();
            if (n != null && n.length() > 0) {
                return n;
            }
        } catch (Throwable ignored) {
        }
        return device.getAddress();
    }
}
