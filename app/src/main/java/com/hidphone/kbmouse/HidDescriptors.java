package com.hidphone.kbmouse;

/**
 * Keyboard (ID 1) + mouse (ID 2) + Consumer Control (ID 3) HID descriptors.
 */
final class HidDescriptors {

    static final int REPORT_ID_KEYBOARD = 1;
    static final int REPORT_ID_MOUSE = 2;
    static final int REPORT_ID_CONSUMER = 3;

    static final int KEYBOARD_REPORT_LEN = 8;
    static final int MOUSE_REPORT_LEN = 4;
    static final int CONSUMER_REPORT_LEN = 2;

    // Consumer Control usages (Usage Page 0x0C)
    static final int CONSUMER_BRIGHTNESS_DOWN = 0x0070;
    static final int CONSUMER_BRIGHTNESS_UP = 0x006F;
    /** AC Desktop Show All Windows — often Mission Control / Exposé on Mac. */
    static final int CONSUMER_MISSION_CONTROL = 0x029F;
    static final int CONSUMER_SCAN_PREV = 0x00B6;
    static final int CONSUMER_PLAY_PAUSE = 0x00CD;
    static final int CONSUMER_SCAN_NEXT = 0x00B5;
    static final int CONSUMER_MUTE = 0x00E2;
    static final int CONSUMER_VOL_DOWN = 0x00EA;
    static final int CONSUMER_VOL_UP = 0x00E9;
    /** AC Search — best-effort Spotlight / Search on macOS. */
    static final int CONSUMER_SPOTLIGHT = 0x0221;
    /**
     * Voice Command. Latest macOS often ignores this from a generic
     * Bluetooth HID device; F5 no longer sends it.
     */
    static final int CONSUMER_DICTATION = 0x00CF;
    /**
     * AL Terminal Lock. Previously tried for F6; latest macOS ignored it
     * from this generic HID device.
     */
    static final int CONSUMER_FOCUS_DND = 0x019E;

    private HidDescriptors() {
    }

    static byte[] combinedDescriptor() {
        return new byte[]{
                // ===== Keyboard =====
                0x05, 0x01,
                0x09, 0x06,
                (byte) 0xA1, 0x01,
                (byte) 0x85, 0x01,
                0x05, 0x07,
                0x19, (byte) 0xE0,
                0x29, (byte) 0xE7,
                0x15, 0x00,
                0x25, 0x01,
                0x75, 0x01,
                (byte) 0x95, 0x08,
                (byte) 0x81, 0x02,
                (byte) 0x95, 0x01,
                0x75, 0x08,
                (byte) 0x81, 0x01,
                (byte) 0x95, 0x06,
                0x75, 0x08,
                0x15, 0x00,
                0x25, 0x65,
                0x05, 0x07,
                0x19, 0x00,
                0x29, 0x65,
                (byte) 0x81, 0x00,
                (byte) 0xC0,

                // ===== Mouse =====
                0x05, 0x01,
                0x09, 0x02,
                (byte) 0xA1, 0x01,
                (byte) 0x85, 0x02,
                0x09, 0x01,
                (byte) 0xA1, 0x00,
                0x05, 0x09,
                0x19, 0x01,
                0x29, 0x03,
                0x15, 0x00,
                0x25, 0x01,
                (byte) 0x95, 0x03,
                0x75, 0x01,
                (byte) 0x81, 0x02,
                (byte) 0x95, 0x01,
                0x75, 0x05,
                (byte) 0x81, 0x01,
                0x05, 0x01,
                0x09, 0x30,
                0x09, 0x31,
                0x09, 0x38,
                0x15, (byte) 0x81,
                0x25, 0x7F,
                0x75, 0x08,
                (byte) 0x95, 0x03,
                (byte) 0x81, 0x06,
                (byte) 0xC0,
                (byte) 0xC0,

                // ===== Consumer Control (Mac media / brightness) =====
                0x05, 0x0C,
                0x09, 0x01,
                (byte) 0xA1, 0x01,
                (byte) 0x85, 0x03,
                0x15, 0x00,
                0x26, (byte) 0xFF, 0x03,
                0x19, 0x00,
                0x2A, (byte) 0xFF, 0x03,
                0x75, 0x10,
                (byte) 0x95, 0x01,
                (byte) 0x81, 0x00,
                (byte) 0xC0
        };
    }
}
