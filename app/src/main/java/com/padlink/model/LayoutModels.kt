package com.padlink.model

import org.json.JSONArray
import org.json.JSONObject

data class ControlPlacement(
    val x: Float,
    val y: Float,
    val scale: Float = 1f,
    val visible: Boolean = true
)

data class PadLayout(
    val id: String,
    val name: String,
    val landscape: Map<ControlId, ControlPlacement>,
    val portrait: Map<ControlId, ControlPlacement>
)

object DefaultLayouts {
    const val STANDARD_ID = "default_standard"

    fun standard(): PadLayout = PadLayout(
        id = STANDARD_ID,
        name = "Standard",
        landscape = defaultLandscape(),
        portrait = defaultPortrait()
    )

    fun defaultLandscape(): Map<ControlId, ControlPlacement> = mapOf(
        ControlId.LT to ControlPlacement(0.11f, 0.14f, 1.0f, true),
        ControlId.LB to ControlPlacement(0.24f, 0.14f, 1.0f, true),
        ControlId.RB to ControlPlacement(0.76f, 0.14f, 1.0f, true),
        ControlId.RT to ControlPlacement(0.89f, 0.14f, 1.0f, true),
        ControlId.BACK to ControlPlacement(0.41f, 0.15f, 0.9f, true),
        ControlId.GUIDE to ControlPlacement(0.50f, 0.15f, 1.0f, true),
        ControlId.START to ControlPlacement(0.59f, 0.15f, 0.9f, true),
        ControlId.DPAD to ControlPlacement(0.16f, 0.44f, 1.0f, true),
        ControlId.LEFT_STICK to ControlPlacement(0.28f, 0.74f, 1.0f, true),
        ControlId.L3 to ControlPlacement(0.11f, 0.78f, 0.85f, true),
        ControlId.FACE_Y to ControlPlacement(0.84f, 0.34f, 1.0f, true),
        ControlId.FACE_X to ControlPlacement(0.76f, 0.46f, 1.0f, true),
        ControlId.FACE_B to ControlPlacement(0.92f, 0.46f, 1.0f, true),
        ControlId.FACE_A to ControlPlacement(0.84f, 0.58f, 1.0f, true),
        ControlId.RIGHT_STICK to ControlPlacement(0.72f, 0.76f, 1.0f, true),
        ControlId.R3 to ControlPlacement(0.89f, 0.78f, 0.85f, true),
        ControlId.MACRO_1 to ControlPlacement(0.41f, 0.86f, 0.85f, true),
        ControlId.MACRO_2 to ControlPlacement(0.47f, 0.86f, 0.85f, true),
        ControlId.MACRO_3 to ControlPlacement(0.53f, 0.86f, 0.85f, true),
        ControlId.MACRO_4 to ControlPlacement(0.59f, 0.86f, 0.85f, true)
    )

    fun defaultPortrait(): Map<ControlId, ControlPlacement> = mapOf(
        ControlId.LT to ControlPlacement(0.16f, 0.16f, 0.95f, true),
        ControlId.LB to ControlPlacement(0.34f, 0.16f, 0.95f, true),
        ControlId.RB to ControlPlacement(0.66f, 0.16f, 0.95f, true),
        ControlId.RT to ControlPlacement(0.84f, 0.16f, 0.95f, true),
        ControlId.BACK to ControlPlacement(0.30f, 0.27f, 0.85f, true),
        ControlId.GUIDE to ControlPlacement(0.50f, 0.27f, 0.95f, true),
        ControlId.START to ControlPlacement(0.70f, 0.27f, 0.85f, true),
        ControlId.DPAD to ControlPlacement(0.24f, 0.46f, 0.92f, true),
        ControlId.FACE_Y to ControlPlacement(0.76f, 0.39f, 0.90f, true),
        ControlId.FACE_X to ControlPlacement(0.62f, 0.47f, 0.90f, true),
        ControlId.FACE_B to ControlPlacement(0.90f, 0.47f, 0.90f, true),
        ControlId.FACE_A to ControlPlacement(0.76f, 0.55f, 0.90f, true),
        ControlId.LEFT_STICK to ControlPlacement(0.26f, 0.72f, 0.95f, true),
        ControlId.RIGHT_STICK to ControlPlacement(0.74f, 0.72f, 0.95f, true),
        ControlId.L3 to ControlPlacement(0.14f, 0.87f, 0.80f, true),
        ControlId.R3 to ControlPlacement(0.86f, 0.87f, 0.80f, true),
        ControlId.MACRO_1 to ControlPlacement(0.32f, 0.90f, 0.80f, true),
        ControlId.MACRO_2 to ControlPlacement(0.44f, 0.90f, 0.80f, true),
        ControlId.MACRO_3 to ControlPlacement(0.56f, 0.90f, 0.80f, true),
        ControlId.MACRO_4 to ControlPlacement(0.68f, 0.90f, 0.80f, true)
    )
}

object LayoutJsonCodec {
    fun encodeLayouts(layouts: List<PadLayout>): String {
        val arr = JSONArray()
        for (layout in layouts) {
            val obj = JSONObject()
            obj.put("id", layout.id)
            obj.put("name", layout.name)
            obj.put("landscape", encodeMap(layout.landscape))
            obj.put("portrait", encodeMap(layout.portrait))
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeLayouts(json: String?): List<PadLayout> {
        if (json.isNullOrBlank()) return listOf(DefaultLayouts.standard())
        return try {
            val arr = JSONArray(json)
            val list = ArrayList<PadLayout>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "layout_$i")
                val name = obj.optString("name", "Layout ${i + 1}")
                val landscape = decodeMap(obj.optJSONObject("landscape"), DefaultLayouts.defaultLandscape())
                val portrait = decodeMap(obj.optJSONObject("portrait"), DefaultLayouts.defaultPortrait())
                list.add(PadLayout(id, name, landscape, portrait))
            }
            list.ifEmpty { listOf(DefaultLayouts.standard()) }
        } catch (_: Exception) {
            listOf(DefaultLayouts.standard())
        }
    }

    private fun encodeMap(map: Map<ControlId, ControlPlacement>): JSONObject {
        val obj = JSONObject()
        for ((id, p) in map) {
            val item = JSONObject()
            item.put("x", p.x.toDouble())
            item.put("y", p.y.toDouble())
            item.put("scale", p.scale.toDouble())
            item.put("visible", p.visible)
            obj.put(id.name, item)
        }
        return obj
    }

    private fun decodeMap(
        obj: JSONObject?,
        fallback: Map<ControlId, ControlPlacement>
    ): Map<ControlId, ControlPlacement> {
        val out = LinkedHashMap<ControlId, ControlPlacement>()
        for (control in ControlId.entries) {
            val base = fallback[control] ?: ControlPlacement(0.5f, 0.5f)
            val item = obj?.optJSONObject(control.name)
            if (item != null) {
                out[control] = ControlPlacement(
                    x = item.optDouble("x", base.x.toDouble()).toFloat().coerceIn(0.04f, 0.96f),
                    y = item.optDouble("y", base.y.toDouble()).toFloat().coerceIn(0.05f, 0.95f),
                    scale = item.optDouble("scale", base.scale.toDouble()).toFloat().coerceIn(0.55f, 1.85f),
                    visible = item.optBoolean("visible", base.visible)
                )
            } else {
                out[control] = base
            }
        }
        return out
    }
}
