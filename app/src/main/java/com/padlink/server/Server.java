package com.padlink.server;

import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.lang.reflect.Method;
import java.net.DatagramPacket;
import java.net.DatagramSocket;

/**
 * Runs ON THE TV with shell privileges, started by the phone over ADB:
 *   CLASSPATH=/data/local/tmp/padlink.apk app_process / com.padlink.server.Server [deviceId]
 *
 * Security note:
 *   UDP port 7777 accepts input packets from the local Wi-Fi network without per-packet crypto
 *   to keep latency minimal. Always stop this server when the phone disconnects.
 */
public class Server {
    static final int PORT = 7777;
    static final int DEFAULT_DEVICE_ID = -1;

    static final int SRC_GAMEPAD = InputDevice.SOURCE_GAMEPAD;
    static final int SRC_DPAD = InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_DPAD;
    static final int SRC_JOYSTICK = InputDevice.SOURCE_JOYSTICK;
    static final int SRC_KEYBOARD = InputDevice.SOURCE_KEYBOARD;

    static final int[] KEYS = {
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_MODE,
        KeyEvent.KEYCODE_BUTTON_THUMBL,
        KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT
    };

    static int deviceId = DEFAULT_DEVICE_ID;
    static Object inputManager;
    static Method injectMethod;

    static final MotionEvent.PointerProperties[] PROPS = new MotionEvent.PointerProperties[1];
    static final MotionEvent.PointerCoords[] COORDS = new MotionEvent.PointerCoords[1];

    static {
        PROPS[0] = new MotionEvent.PointerProperties();
        PROPS[0].id = 0;
        PROPS[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;
        COORDS[0] = new MotionEvent.PointerCoords();
    }

    public static void main(String[] args) throws Exception {
        if (args != null && args.length > 0) {
            try {
                deviceId = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                deviceId = DEFAULT_DEVICE_ID;
            }
        }

        initInput();
        DatagramSocket socket = new DatagramSocket(PORT);
        System.out.println("PadLink server listening on UDP " + PORT + " (deviceId=" + deviceId + ")");

        byte[] buf = new byte[64];
        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
        int lastSeq = -1;
        int buttons = 0;
        float[] axes = new float[6];
        float[] nextAxes = new float[6];

        while (true) {
            pkt.setLength(buf.length);
            socket.receive(pkt);
            int len = pkt.getLength();

            if (len == 1 && buf[0] == (byte) 0xFF) {
                break;
            }

            if (len == 4 && buf[0] == 0x02) {
                int keyCode = ((buf[1] & 0xFF) << 8) | (buf[2] & 0xFF);
                boolean down = (buf[3] & 0xFF) != 0;
                try {
                    sendKeyboardKey(keyCode, down);
                } catch (Exception ignored) {
                }
                continue;
            }

            if (len < 10) {
                continue;
            }

            try {
                int seq = ((buf[0] & 0xFF) << 8) | (buf[1] & 0xFF);
                if (lastSeq >= 0 && ((seq - lastSeq) & 0xFFFF) >= 0x8000) {
                    continue;
                }
                lastSeq = seq;

                int newButtons = ((buf[2] & 0xFF) << 8) | (buf[3] & 0xFF);
                nextAxes[0] = clampAxis(buf[4] / 127f);
                nextAxes[1] = clampAxis(buf[5] / 127f);
                nextAxes[2] = clampAxis(buf[6] / 127f);
                nextAxes[3] = clampAxis(buf[7] / 127f);
                nextAxes[4] = (buf[8] & 0xFF) / 255f;
                nextAxes[5] = (buf[9] & 0xFF) / 255f;

                int changed = newButtons ^ buttons;
                if (changed != 0) {
                    for (int i = 0; i < KEYS.length; i++) {
                        if (((changed >> i) & 1) != 0) {
                            sendGamepadKey(KEYS[i], ((newButtons >> i) & 1) != 0);
                        }
                    }
                    buttons = newButtons;
                }

                boolean axesChanged = false;
                for (int i = 0; i < 6; i++) {
                    if (nextAxes[i] != axes[i]) {
                        axesChanged = true;
                        axes[i] = nextAxes[i];
                    }
                }
                if (axesChanged) {
                    sendAxes(axes);
                }
            } catch (Exception ignored) {
            }
        }

        for (int i = 0; i < KEYS.length; i++) {
            if (((buttons >> i) & 1) != 0) {
                try {
                    sendGamepadKey(KEYS[i], false);
                } catch (Exception ignored) {
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            axes[i] = 0f;
        }
        try {
            sendAxes(axes);
        } catch (Exception ignored) {
        }

        socket.close();
    }

    static float clampAxis(float v) {
        if (v < -1f) return -1f;
        if (v > 1f) return 1f;
        return v;
    }

    static void initInput() throws Exception {
        try {
            Class<?> c = Class.forName("android.hardware.input.InputManager");
            inputManager = c.getDeclaredMethod("getInstance").invoke(null);
            injectMethod = c.getMethod("injectInputEvent", InputEvent.class, int.class);
            return;
        } catch (Throwable ignored) {
        }

        try {
            Class<?> global = Class.forName("android.hardware.input.InputManagerGlobal");
            inputManager = global.getDeclaredMethod("getInstance").invoke(null);
            injectMethod = global.getMethod("injectInputEvent", InputEvent.class, int.class);
            return;
        } catch (Throwable ignored) {
        }

        Class<?> sm = Class.forName("android.os.ServiceManager");
        IBinder binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "input");
        Class<?> stub = Class.forName("android.hardware.input.IInputManager$Stub");
        inputManager = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
        injectMethod = inputManager.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
    }

    static void inject(InputEvent e) throws Exception {
        injectMethod.invoke(inputManager, e, 0);
    }

    static void sendGamepadKey(int code, boolean down) throws Exception {
        long now = SystemClock.uptimeMillis();
        boolean dpad = code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT;
        KeyEvent e = new KeyEvent(
                now, now,
                down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                code, 0, 0, deviceId, 0, 0,
                dpad ? SRC_DPAD : SRC_GAMEPAD
        );
        inject(e);
    }

    static void sendKeyboardKey(int code, boolean down) throws Exception {
        long now = SystemClock.uptimeMillis();
        KeyEvent e = new KeyEvent(
                now, now,
                down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                code, 0, 0, deviceId, 0, 0,
                SRC_KEYBOARD
        );
        inject(e);
    }

    static void sendAxes(float[] a) throws Exception {
        MotionEvent.PointerCoords c = COORDS[0];
        c.setAxisValue(MotionEvent.AXIS_X, a[0]);
        c.setAxisValue(MotionEvent.AXIS_Y, a[1]);
        c.setAxisValue(MotionEvent.AXIS_Z, a[2]);
        c.setAxisValue(MotionEvent.AXIS_RZ, a[3]);
        c.setAxisValue(MotionEvent.AXIS_LTRIGGER, a[4]);
        c.setAxisValue(MotionEvent.AXIS_RTRIGGER, a[5]);
        c.setAxisValue(MotionEvent.AXIS_BRAKE, a[4]);
        c.setAxisValue(MotionEvent.AXIS_GAS, a[5]);

        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_MOVE,
                1, PROPS, COORDS, 0, 0, 1f, 1f,
                deviceId, 0, SRC_JOYSTICK, 0
        );
        try {
            inject(e);
        } finally {
            e.recycle();
        }
    }
}
