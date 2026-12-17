package com.padlink.model

import org.json.JSONArray
import org.json.JSONObject

enum class PadTheme(val title: String) {
    DARK_CARBON("Dark Carbon"),
    CYBER_NEON("Cyber Neon"),
    GLACIER_WHITE("Glacier White")
}

enum class IconStyle(val title: String) {
    XBOX("Xbox (A B X Y)"),
    PLAYSTATION("PlayStation (✕ ○ □ △)")
}

enum class TriggerMode(val title: String) {
    DIGITAL("Digital Button"),
    ANALOG_SLIDER("Analog Slider")
}

enum class TriggerSwipeDirection(val title: String) {
    VERTICAL_DOWN("Slide Down"),
    VERTICAL_UP("Slide Up"),
    HORIZONTAL_OUTWARD("Slide Sideways")
}

enum class GyroTarget(val title: String) {
    LEFT_STICK("Left Stick (Steering)"),
    RIGHT_STICK("Right Stick (Aiming)")
}

enum class HapticPattern(val title: String) {
    SMOOTH("Smooth"),
    HEAVY("Heavy"),
    PULSE("Pulse"),
    STUTTER("Stutter"),
    WAVE("Wave")
}

data class SavedDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 5555,
    val lastConnectedMs: Long = 0L
)

data class DiscoveredDevice(
    val name: String,
    val host: String,
    val port: Int,
    val serviceType: String,
    val requiresPairing: Boolean
)

data class PadSettings(
    val theme: PadTheme = PadTheme.DARK_CARBON,
    val iconStyle: IconStyle = IconStyle.XBOX,
    val triggerMode: TriggerMode = TriggerMode.DIGITAL,
    val triggerSwipeDirection: TriggerSwipeDirection = TriggerSwipeDirection.VERTICAL_DOWN,
    val triggerSensitivity: Float = 1.0f,
    val gyroEnabled: Boolean = false,
    val gyroTarget: GyroTarget = GyroTarget.RIGHT_STICK,
    val gyroSensitivity: Float = 1.2f,
    val gyroDeadZone: Float = 0.04f,
    val gyroInvertX: Boolean = false,
    val gyroInvertY: Boolean = false,
    val gyroHoldButton: Int = -1,
    val hapticsEnabled: Boolean = true,
    val hapticIntensity: Int = 160,
    val hapticDurationMs: Int = 24,
    val hapticPattern: HapticPattern = HapticPattern.SMOOTH,
    val compatibilityDeviceId: Int = -1,
    val macros: List<MacroConfig> = MacroKeyPresets.defaults()
)

object SettingsJsonCodec {
    fun encodeDevices(devices: List<SavedDevice>): String {
        val arr = JSONArray()
        for (d in devices) {
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("host", d.host)
                    put("port", d.port)
                    put("lastConnectedMs", d.lastConnectedMs)
                }
            )
        }
        return arr.toString()
    }

    fun decodeDevices(json: String?): List<SavedDevice> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val list = ArrayList<SavedDevice>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val host = o.optString("host", "").trim()
                if (host.isNotEmpty()) {
                    list.add(
                        SavedDevice(
                            id = o.optString("id", "$host:${o.optInt("port", 5555)}"),
                            name = o.optString("name", host),
                            host = host,
                            port = o.optInt("port", 5555),
                            lastConnectedMs = o.optLong("lastConnectedMs", 0L)
                        )
                    )
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeSettings(s: PadSettings): String {
        val macrosArr = JSONArray()
        for (m in s.macros) {
            val codesArr = JSONArray()
            for (c in m.keyCodes) codesArr.put(c)
            macrosArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("label", m.label)
                    put("keyCodes", codesArr)
                }
            )
        }
        return JSONObject().apply {
            put("theme", s.theme.name)
            put("iconStyle", s.iconStyle.name)
            put("triggerMode", s.triggerMode.name)
            put("triggerSwipeDirection", s.triggerSwipeDirection.name)
            put("triggerSensitivity", s.triggerSensitivity.toDouble())
            put("gyroEnabled", s.gyroEnabled)
            put("gyroTarget", s.gyroTarget.name)
            put("gyroSensitivity", s.gyroSensitivity.toDouble())
            put("gyroDeadZone", s.gyroDeadZone.toDouble())
            put("gyroInvertX", s.gyroInvertX)
            put("gyroInvertY", s.gyroInvertY)
            put("gyroHoldButton", s.gyroHoldButton)
            put("hapticsEnabled", s.hapticsEnabled)
            put("hapticIntensity", s.hapticIntensity)
            put("hapticDurationMs", s.hapticDurationMs)
            put("hapticPattern", s.hapticPattern.name)
            put("compatibilityDeviceId", s.compatibilityDeviceId)
            put("macros", macrosArr)
        }.toString()
    }

    fun decodeSettings(json: String?): PadSettings {
        if (json.isNullOrBlank()) return PadSettings()
        return try {
            val o = JSONObject(json)
            val defaults = MacroKeyPresets.defaults()
            val macrosArr = o.optJSONArray("macros")
            val macros = if (macrosArr != null && macrosArr.length() == 4) {
                (0 until 4).map { idx ->
                    val mo = macrosArr.getJSONObject(idx)
                    val codesArr = mo.optJSONArray("keyCodes")
                    val codes = if (codesArr != null) {
                        (0 until codesArr.length()).map { ci -> codesArr.getInt(ci) }
                    } else {
                        defaults[idx].keyCodes
                    }
                    MacroConfig(
                        id = mo.optInt("id", idx + 1),
                        label = mo.optString("label", "M${idx + 1}").take(6),
                        keyCodes = codes
                    )
                }
            } else {
                defaults
            }

            PadSettings(
                theme = enumOrDefault(o.optString("theme"), PadTheme.DARK_CARBON),
                iconStyle = enumOrDefault(o.optString("iconStyle"), IconStyle.XBOX),
                triggerMode = enumOrDefault(o.optString("triggerMode"), TriggerMode.DIGITAL),
                triggerSwipeDirection = enumOrDefault(o.optString("triggerSwipeDirection"), TriggerSwipeDirection.VERTICAL_DOWN),
                triggerSensitivity = o.optDouble("triggerSensitivity", 1.0).toFloat().coerceIn(0.4f, 3.0f),
                gyroEnabled = o.optBoolean("gyroEnabled", false),
                gyroTarget = enumOrDefault(o.optString("gyroTarget"), GyroTarget.RIGHT_STICK),
                gyroSensitivity = o.optDouble("gyroSensitivity", 1.2).toFloat().coerceIn(0.2f, 4.0f),
                gyroDeadZone = o.optDouble("gyroDeadZone", 0.04).toFloat().coerceIn(0.0f, 0.25f),
                gyroInvertX = o.optBoolean("gyroInvertX", false),
                gyroInvertY = o.optBoolean("gyroInvertY", false),
                gyroHoldButton = o.optInt("gyroHoldButton", -1),
                hapticsEnabled = o.optBoolean("hapticsEnabled", true),
                hapticIntensity = o.optInt("hapticIntensity", 160).coerceIn(1, 255),
                hapticDurationMs = o.optInt("hapticDurationMs", 24).coerceIn(8, 100),
                hapticPattern = enumOrDefault(o.optString("hapticPattern"), HapticPattern.SMOOTH),
                compatibilityDeviceId = o.optInt("compatibilityDeviceId", -1).coerceIn(-1, 1),
                macros = macros
            )
        } catch (_: Exception) {
            PadSettings()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T {
        return try {
            enumValueOf<T>(name)
        } catch (_: Exception) {
            fallback
        }
    }
}
