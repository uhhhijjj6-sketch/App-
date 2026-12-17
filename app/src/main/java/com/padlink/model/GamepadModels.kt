package com.padlink.model

import android.view.KeyEvent

object Btn {
    const val A = 0
    const val B = 1
    const val X = 2
    const val Y = 3
    const val LB = 4
    const val RB = 5
    const val BACK = 6
    const val START = 7
    const val GUIDE = 8
    const val L3 = 9
    const val R3 = 10
    const val UP = 11
    const val DOWN = 12
    const val LEFT = 13
    const val RIGHT = 14

    val holdOptions: List<Pair<Int, String>> = listOf(
        -1 to "Always active",
        LB to "Hold LB",
        RB to "Hold RB",
        L3 to "Hold L3",
        R3 to "Hold R3",
        A to "Hold A",
        B to "Hold B"
    )
}

enum class ControlId(val displayName: String) {
    LEFT_STICK("Left Stick"),
    RIGHT_STICK("Right Stick"),
    DPAD("D-Pad"),
    FACE_A("A / Cross"),
    FACE_B("B / Circle"),
    FACE_X("X / Square"),
    FACE_Y("Y / Triangle"),
    LB("LB / L1"),
    RB("RB / R1"),
    LT("LT / L2"),
    RT("RT / R2"),
    BACK("Back / Select"),
    START("Start"),
    GUIDE("Guide"),
    L3("L3"),
    R3("R3"),
    MACRO_1("Macro M1"),
    MACRO_2("Macro M2"),
    MACRO_3("Macro M3"),
    MACRO_4("Macro M4")
}

data class MacroConfig(
    val id: Int,
    val label: String,
    val keyCodes: List<Int>
)

data class KeyPreset(
    val title: String,
    val keyCodes: List<Int>
)

object MacroKeyPresets {
    val all: List<KeyPreset> = listOf(
        KeyPreset("Escape (Esc)", listOf(KeyEvent.KEYCODE_ESCAPE)),
        KeyPreset("Enter / Return", listOf(KeyEvent.KEYCODE_ENTER)),
        KeyPreset("Space", listOf(KeyEvent.KEYCODE_SPACE)),
        KeyPreset("Tab", listOf(KeyEvent.KEYCODE_TAB)),
        KeyPreset("Back (Android)", listOf(KeyEvent.KEYCODE_BACK)),
        KeyPreset("Home (Android)", listOf(KeyEvent.KEYCODE_HOME)),
        KeyPreset("Menu", listOf(KeyEvent.KEYCODE_MENU)),
        KeyPreset("F1", listOf(KeyEvent.KEYCODE_F1)),
        KeyPreset("F2", listOf(KeyEvent.KEYCODE_F2)),
        KeyPreset("F3", listOf(KeyEvent.KEYCODE_F3)),
        KeyPreset("F4", listOf(KeyEvent.KEYCODE_F4)),
        KeyPreset("F11 (Fullscreen)", listOf(KeyEvent.KEYCODE_F11)),
        KeyPreset("F12", listOf(KeyEvent.KEYCODE_F12)),
        KeyPreset("Ctrl + G (Overlay)", listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_G)),
        KeyPreset("Ctrl + Alt + F6 (Stats)", listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_F6)),
        KeyPreset("Alt + Tab", listOf(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_TAB)),
        KeyPreset("Volume Up", listOf(KeyEvent.KEYCODE_VOLUME_UP)),
        KeyPreset("Volume Down", listOf(KeyEvent.KEYCODE_VOLUME_DOWN)),
        KeyPreset("Play / Pause", listOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)),
        KeyPreset("Screenshot (PrintScr)", listOf(KeyEvent.KEYCODE_SYSRQ))
    )

    fun describeKeyCodes(codes: List<Int>): String {
        if (codes.isEmpty()) return "Unbound"
        return codes.joinToString(" + ") { code ->
            KeyEvent.keyCodeToString(code)
                .removePrefix("KEYCODE_")
                .replace("_LEFT", "")
                .replace("_", " ")
        }
    }

    fun defaults(): List<MacroConfig> = listOf(
        MacroConfig(1, "M1", listOf(KeyEvent.KEYCODE_ESCAPE)),
        MacroConfig(2, "M2", listOf(KeyEvent.KEYCODE_F11)),
        MacroConfig(3, "M3", listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_G)),
        MacroConfig(4, "M4", listOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
    )
}
