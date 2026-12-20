package com.hidphone.kbmouse;

import android.bluetooth.BluetoothDevice;
import android.content.Context;

/**
 * Process-wide HID controller so MainActivity and SettingsActivity share one session.
 */
final class HidSession {

    private static HidController controller;
    private static HidController.Listener activeListener;

    private static final HidController.Listener MULTIPLEX = new HidController.Listener() {
        @Override
        public void onStatus(boolean btOn, boolean profileReady, boolean registered,
                             String connectionLabel, String detail) {
            HidController.Listener l = activeListener;
            if (l != null) {
                l.onStatus(btOn, profileReady, registered, connectionLabel, detail);
            }
        }

        @Override
        public void onHostChanged(BluetoothDevice host) {
            HidController.Listener l = activeListener;
            if (l != null) {
                l.onHostChanged(host);
            }
        }
    };

    private HidSession() {
    }

    static synchronized HidController get(Context context) {
        if (controller == null) {
            controller = new HidController(context.getApplicationContext(), MULTIPLEX);
            controller.start();
        }
        return controller;
    }

    static void setListener(HidController.Listener listener) {
        activeListener = listener;
        if (controller != null && listener != null) {
            controller.refreshStatus();
        }
    }

    static void clearListener(HidController.Listener listener) {
        if (activeListener == listener) {
            activeListener = null;
        }
    }
}
