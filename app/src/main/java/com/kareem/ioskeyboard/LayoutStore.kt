package com.kareem.ioskeyboard

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/** One key on the keyboard. [type] is char, spacer, shift, backspace, lang, layer, space or return. */
class KeyDef(
    @JvmField val label: String,
    @JvmField val upper: String?,
    @JvmField val type: String,
    @JvmField val width: Float,
    @JvmField val alts: List<String>
) {
    val isChar: Boolean get() = type == "char"
}

class LayoutDef(@JvmField val rows: List<List<KeyDef>>)

class Metrics(
    @JvmField val keyGapX: Float,
    @JvmField val rowGapY: Float,
    @JvmField val sideMargin: Float,
    @JvmField val topPad: Float,
    @JvmField val bottomPad: Float,
    @JvmField val keyRadius: Float,
    @JvmField val keyRadiusGlass: Float,
    @JvmField val keyAspect: Float,
    @JvmField val keyTextSize: Float,
    @JvmField val specialTextSize: Float,
    @JvmField val shadowOffset: Float,
    @JvmField val stripHeight: Float,
    @JvmField val stripTextSize: Float
)

class Theme(
    @JvmField val style: String,
    @JvmField val kbBackground: Int,
    @JvmField val keyBackground: Int,
    @JvmField val keyShadow: Int,
    @JvmField val specialKeyBackground: Int,
    @JvmField val specialKeyShadow: Int,
    @JvmField val keyText: Int,
    @JvmField val specialKeyText: Int,
    @JvmField val stripBackground: Int,
    @JvmField val stripText: Int,
    @JvmField val popupBackground: Int,
    @JvmField val popupText: Int,
    @JvmField val keyBorder: Int,
    @JvmField val glassTop: Int,
    @JvmField val glassBottom: Int
) {
    val isGlass: Boolean get() = style == "glass"
}

/** Reads keyboard.json: metrics, the four themes (flat/glass x light/dark) and the key layouts. */
class LayoutStore(context: Context) {

    @JvmField val metrics: Metrics
    private val themes = HashMap<String, Theme>()
    private val layouts = HashMap<String, HashMap<String, LayoutDef>>()

    init {
        val text = context.assets.open("keyboard.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)

        val m = root.getJSONObject("metrics")
        metrics = Metrics(
            f(m, "keyGapX"), f(m, "rowGapY"), f(m, "sideMargin"), f(m, "topPad"),
            f(m, "bottomPad"), f(m, "keyRadius"), f(m, "keyRadiusGlass"), f(m, "keyAspect"),
            f(m, "keyTextSize"), f(m, "specialTextSize"), f(m, "shadowOffset"),
            f(m, "stripHeight"), f(m, "stripTextSize")
        )

        val th = root.getJSONObject("themes")
        for (name in th.keys()) {
            val o = th.getJSONObject(name)
            themes[name] = Theme(
                o.optString("style", "flat"),
                Color.parseColor(o.getString("kbBackground")),
                Color.parseColor(o.getString("keyBackground")),
                Color.parseColor(o.getString("keyShadow")),
                Color.parseColor(o.getString("specialKeyBackground")),
                Color.parseColor(o.getString("specialKeyShadow")),
                Color.parseColor(o.getString("keyText")),
                Color.parseColor(o.getString("specialKeyText")),
                Color.parseColor(o.getString("stripBackground")),
                Color.parseColor(o.getString("stripText")),
                Color.parseColor(o.getString("popupBackground")),
                Color.parseColor(o.getString("popupText")),
                Color.parseColor(o.getString("keyBorder")),
                Color.parseColor(o.getString("glassTop")),
                Color.parseColor(o.getString("glassBottom"))
            )
        }

        val ly = root.getJSONObject("layouts")
        for (lang in ly.keys()) {
            val byLayer = HashMap<String, LayoutDef>()
            val langObj = ly.getJSONObject(lang)
            for (layer in langObj.keys()) {
                byLayer[layer] = LayoutDef(parseRows(langObj.getJSONArray(layer)))
            }
            layouts[lang] = byLayer
        }
    }

    fun theme(style: String, dark: Boolean): Theme {
        val key = style + "_" + (if (dark) "dark" else "light")
        themes[key]?.let { return it }
        return if (dark) themes.getValue("flat_dark") else themes.getValue("flat_light")
    }

    fun layout(lang: String, layer: String): LayoutDef {
        layouts[lang]?.get(layer)?.let { return it }
        return layouts.getValue("en").getValue("letters")
    }

    private fun f(o: JSONObject, name: String): Float = o.optDouble(name, 0.0).toFloat()

    private fun parseRows(arr: JSONArray): List<List<KeyDef>> {
        val rows = ArrayList<List<KeyDef>>(arr.length())
        for (i in 0 until arr.length()) {
            val rowArr = arr.getJSONArray(i)
            val row = ArrayList<KeyDef>(rowArr.length())
            for (j in 0 until rowArr.length()) {
                val o = rowArr.getJSONObject(j)
                val label = o.optString("t", "")
                val alts = ArrayList<String>()
                if (o.has("alts")) {
                    val a = o.getJSONArray("alts")
                    for (k in 0 until a.length()) alts.add(a.getString(k))
                }
                row.add(
                    KeyDef(
                        label = label,
                        upper = if (o.has("u")) o.getString("u") else null,
                        type = if (o.has("type")) o.getString("type") else "char",
                        width = o.optDouble("w", 1.0).toFloat(),
                        alts = alts
                    )
                )
            }
            rows.add(row)
        }
        return rows
    }
}
