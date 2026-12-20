package com.hidphone.kbmouse;

/** USB HID usage IDs for keyboard keys (Usage Page 0x07). */
final class HidKeycodes {

    static final byte MOD_LEFT_CTRL = 0x01;
    static final byte MOD_LEFT_SHIFT = 0x02;
    static final byte MOD_LEFT_ALT = 0x04;   // Option on Mac
    static final byte MOD_LEFT_GUI = 0x08;   // Cmd on Mac
    static final byte MOD_RIGHT_CTRL = 0x10;
    static final byte MOD_RIGHT_SHIFT = 0x20;
    static final byte MOD_RIGHT_ALT = 0x40;
    static final byte MOD_RIGHT_GUI = (byte) 0x80;

    static final byte KEY_A = 0x04;
    static final byte KEY_B = 0x05;
    static final byte KEY_C = 0x06;
    static final byte KEY_D = 0x07;
    static final byte KEY_E = 0x08;
    static final byte KEY_F = 0x09;
    static final byte KEY_G = 0x0A;
    static final byte KEY_H = 0x0B;
    static final byte KEY_I = 0x0C;
    static final byte KEY_J = 0x0D;
    static final byte KEY_K = 0x0E;
    static final byte KEY_L = 0x0F;
    static final byte KEY_M = 0x10;
    static final byte KEY_N = 0x11;
    static final byte KEY_O = 0x12;
    static final byte KEY_P = 0x13;
    static final byte KEY_Q = 0x14;
    static final byte KEY_R = 0x15;
    static final byte KEY_S = 0x16;
    static final byte KEY_T = 0x17;
    static final byte KEY_U = 0x18;
    static final byte KEY_V = 0x19;
    static final byte KEY_W = 0x1A;
    static final byte KEY_X = 0x1B;
    static final byte KEY_Y = 0x1C;
    static final byte KEY_Z = 0x1D;

    static final byte KEY_1 = 0x1E;
    static final byte KEY_2 = 0x1F;
    static final byte KEY_3 = 0x20;
    static final byte KEY_4 = 0x21;
    static final byte KEY_5 = 0x22;
    static final byte KEY_6 = 0x23;
    static final byte KEY_7 = 0x24;
    static final byte KEY_8 = 0x25;
    static final byte KEY_9 = 0x26;
    static final byte KEY_0 = 0x27;

    static final byte KEY_ENTER = 0x28;
    static final byte KEY_ESC = 0x29;
    static final byte KEY_BACKSPACE = 0x2A;
    static final byte KEY_TAB = 0x2B;
    static final byte KEY_SPACE = 0x2C;

    static final byte KEY_MINUS = 0x2D;
    static final byte KEY_EQUAL = 0x2E;
    static final byte KEY_LEFTBRACE = 0x2F;
    static final byte KEY_RIGHTBRACE = 0x30;
    static final byte KEY_BACKSLASH = 0x31;
    static final byte KEY_SEMICOLON = 0x33;
    static final byte KEY_APOSTROPHE = 0x34;
    static final byte KEY_GRAVE = 0x35;
    static final byte KEY_COMMA = 0x36;
    static final byte KEY_DOT = 0x37;
    static final byte KEY_SLASH = 0x38;

    static final byte KEY_CAPSLOCK = 0x39;

    static final byte KEY_F1 = 0x3A;
    static final byte KEY_F2 = 0x3B;
    static final byte KEY_F3 = 0x3C;
    static final byte KEY_F4 = 0x3D;
    static final byte KEY_F5 = 0x3E;
    static final byte KEY_F6 = 0x3F;
    static final byte KEY_F7 = 0x40;
    static final byte KEY_F8 = 0x41;
    static final byte KEY_F9 = 0x42;
    static final byte KEY_F10 = 0x43;
    static final byte KEY_F11 = 0x44;
    static final byte KEY_F12 = 0x45;

    static final byte KEY_RIGHT = 0x4F;
    static final byte KEY_LEFT = 0x50;
    static final byte KEY_DOWN = 0x51;
    static final byte KEY_UP = 0x52;

    private HidKeycodes() {
    }
}
