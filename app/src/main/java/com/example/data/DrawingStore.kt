package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistent per-ticker storage for all user chart drawings (Trendlines, Rectangles,
 * Fibs, Positions, Brush strokes, Notes, etc.) including full TradingView style, text,
 * coordinate, lock, and visibility settings.
 */
class DrawingStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAllDrawings(): Map<String, List<ChartDrawing>> {
        val result = mutableMapOf<String, List<ChartDrawing>>()
        val allEntries = prefs.all
        for ((key, value) in allEntries) {
            if (!key.startsWith(KEY_PREFIX)) continue
            val symbolId = key.removePrefix(KEY_PREFIX)
            val rawJson = value as? String ?: continue
            val parsed = parseDrawingList(rawJson)
            if (parsed.isNotEmpty()) {
                result[symbolId] = parsed
            }
        }
        return result
    }

    fun saveDrawingsForTicker(symbolId: String, drawings: List<ChartDrawing>) {
        val prefKey = "$KEY_PREFIX$symbolId"
        if (drawings.isEmpty()) {
            prefs.edit().remove(prefKey).apply()
            return
        }
        val array = JSONArray()
        drawings.forEach { d ->
            array.put(serializeDrawing(d))
        }
        prefs.edit().putString(prefKey, array.toString()).apply()
    }

    fun clearDrawingsForTicker(symbolId: String) {
        prefs.edit().remove("$KEY_PREFIX$symbolId").apply()
    }

    // ---- Per-Tool Remembered Drawing Defaults ----

    fun loadAllToolDefaults(): Map<DrawingTool, DrawingStyleDefaults> {
        val result = mutableMapOf<DrawingTool, DrawingStyleDefaults>()
        val allEntries = prefs.all
        for ((key, value) in allEntries) {
            if (!key.startsWith(DEFAULTS_PREFIX)) continue
            val toolName = key.removePrefix(DEFAULTS_PREFIX)
            val tool = try {
                DrawingTool.valueOf(toolName)
            } catch (_: Throwable) {
                continue
            }
            val rawJson = value as? String ?: continue
            parseStyleDefaults(rawJson)?.let { result[tool] = it }
        }
        return result
    }

    fun saveToolDefaults(tool: DrawingTool, defaults: DrawingStyleDefaults) {
        val obj = JSONObject()
        obj.put("colorHex", defaults.colorHex)
        obj.put("strokeWidth", defaults.strokeWidth.toDouble())
        obj.put("lineStyle", defaults.lineStyle.name)
        obj.put("leftEnd", defaults.leftEnd.name)
        obj.put("rightEnd", defaults.rightEnd.name)
        obj.put("extendMode", defaults.extendMode.name)
        obj.put("showMiddlePoint", defaults.showMiddlePoint)
        obj.put("showPriceLabels", defaults.showPriceLabels)
        obj.put("statsMode", defaults.statsMode.name)
        obj.put("statsPosition", defaults.statsPosition.name)
        obj.put("alwaysShowStats", defaults.alwaysShowStats)
        obj.put("showBorder", defaults.showBorder)
        obj.put("showFill", defaults.showFill)
        obj.put("fillColorHex", defaults.fillColorHex)
        obj.put("fillAlpha", defaults.fillAlpha.toDouble())
        obj.put("showMiddleLine", defaults.showMiddleLine)
        obj.put("textColorHex", defaults.textColorHex)
        obj.put("textSizeSp", defaults.textSizeSp)
        obj.put("textBold", defaults.textBold)
        obj.put("textItalic", defaults.textItalic)
        obj.put("textVAlign", defaults.textVAlign.name)
        obj.put("textHAlign", defaults.textHAlign.name)
        obj.put("showOnSeconds", defaults.showOnSeconds)
        obj.put("showOnMinutes", defaults.showOnMinutes)
        obj.put("showOnHours", defaults.showOnHours)
        obj.put("showOnDays", defaults.showOnDays)
        obj.put("showOnWeeks", defaults.showOnWeeks)
        obj.put("showOnMonths", defaults.showOnMonths)
        prefs.edit().putString("$DEFAULTS_PREFIX${tool.name}", obj.toString()).apply()
    }

    private fun parseStyleDefaults(rawJson: String): DrawingStyleDefaults? {
        return try {
            val obj = JSONObject(rawJson)
            DrawingStyleDefaults(
                colorHex = obj.optLong("colorHex", 0xFF2962FF),
                strokeWidth = obj.optDouble("strokeWidth", 2.0).toFloat().coerceIn(1f, 6f),
                lineStyle = enumOrDefault(obj.optString("lineStyle"), ChartLineStyle.SOLID),
                leftEnd = enumOrDefault(obj.optString("leftEnd"), DrawingLineEnd.NORMAL),
                rightEnd = enumOrDefault(obj.optString("rightEnd"), DrawingLineEnd.NORMAL),
                extendMode = enumOrDefault(obj.optString("extendMode"), DrawingExtendMode.NONE),
                showMiddlePoint = obj.optBoolean("showMiddlePoint", false),
                showPriceLabels = obj.optBoolean("showPriceLabels", false),
                statsMode = enumOrDefault(obj.optString("statsMode"), DrawingStatsMode.HIDDEN),
                statsPosition = enumOrDefault(obj.optString("statsPosition"), DrawingStatsPosition.RIGHT),
                alwaysShowStats = obj.optBoolean("alwaysShowStats", false),
                showBorder = obj.optBoolean("showBorder", true),
                showFill = obj.optBoolean("showFill", true),
                fillColorHex = obj.optLong("fillColorHex", obj.optLong("colorHex", 0xFF2962FF)),
                fillAlpha = obj.optDouble("fillAlpha", 0.18).toFloat().coerceIn(0f, 0.85f),
                showMiddleLine = obj.optBoolean("showMiddleLine", false),
                textColorHex = obj.optLong("textColorHex", 0xFFFFFFFF),
                textSizeSp = obj.optInt("textSizeSp", 12).coerceIn(8, 28),
                textBold = obj.optBoolean("textBold", false),
                textItalic = obj.optBoolean("textItalic", false),
                textVAlign = enumOrDefault(obj.optString("textVAlign"), DrawingTextVAlign.TOP),
                textHAlign = enumOrDefault(obj.optString("textHAlign"), DrawingTextHAlign.RIGHT),
                showOnSeconds = obj.optBoolean("showOnSeconds", true),
                showOnMinutes = obj.optBoolean("showOnMinutes", true),
                showOnHours = obj.optBoolean("showOnHours", true),
                showOnDays = obj.optBoolean("showOnDays", true),
                showOnWeeks = obj.optBoolean("showOnWeeks", true),
                showOnMonths = obj.optBoolean("showOnMonths", true),
            )
        } catch (_: Throwable) {
            null
        }
    }

    // ---- Custom Timeframes Persistence ----

    fun loadCustomTimeframes(): List<ChartTimeframe> {
        val raw = prefs.getString(KEY_CUSTOM_TIMEFRAMES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    ChartTimeframe.fromId(id, isCustom = true)?.let { add(it) }
                }
            }.distinctBy { it.id }.sorted()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveCustomTimeframes(timeframes: List<ChartTimeframe>) {
        val arr = JSONArray()
        timeframes.filter { it.isCustom }.distinctBy { it.id }.forEach { tf ->
            arr.put(tf.id)
        }
        prefs.edit().putString(KEY_CUSTOM_TIMEFRAMES, arr.toString()).apply()
    }

    private fun serializeDrawing(d: ChartDrawing): JSONObject {
        val obj = JSONObject()
        obj.put("id", d.id)
        obj.put("tool", d.tool.name)
        obj.put("startTimeSec", d.startTimeSec)
        obj.put("startPrice", d.startPrice)
        obj.put("endTimeSec", d.endTimeSec)
        obj.put("endPrice", d.endPrice)
        if (d.stopPrice != null) obj.put("stopPrice", d.stopPrice)
        if (d.brushPoints.isNotEmpty()) {
            val pts = JSONArray()
            d.brushPoints.forEach { (ts, price) ->
                pts.put(JSONArray().put(ts).put(price))
            }
            obj.put("brushPoints", pts)
        }
        obj.put("colorHex", d.colorHex)
        obj.put("strokeWidth", d.strokeWidth.toDouble())
        obj.put("lineStyle", d.lineStyle.name)
        obj.put("leftEnd", d.leftEnd.name)
        obj.put("rightEnd", d.rightEnd.name)
        obj.put("extendMode", d.extendMode.name)
        obj.put("showMiddlePoint", d.showMiddlePoint)
        obj.put("showPriceLabels", d.showPriceLabels)
        obj.put("statsMode", d.statsMode.name)
        obj.put("statsPosition", d.statsPosition.name)
        obj.put("alwaysShowStats", d.alwaysShowStats)
        obj.put("showBorder", d.showBorder)
        obj.put("showFill", d.showFill)
        obj.put("fillColorHex", d.fillColorHex)
        obj.put("fillAlpha", d.fillAlpha.toDouble())
        obj.put("showMiddleLine", d.showMiddleLine)
        obj.put("text", d.text)
        obj.put("textColorHex", d.textColorHex)
        obj.put("textSizeSp", d.textSizeSp)
        obj.put("textBold", d.textBold)
        obj.put("textItalic", d.textItalic)
        obj.put("textVAlign", d.textVAlign.name)
        obj.put("textHAlign", d.textHAlign.name)
        obj.put("isLocked", d.isLocked)
        obj.put("showOnSeconds", d.showOnSeconds)
        obj.put("showOnMinutes", d.showOnMinutes)
        obj.put("showOnHours", d.showOnHours)
        obj.put("showOnDays", d.showOnDays)
        obj.put("showOnWeeks", d.showOnWeeks)
        obj.put("showOnMonths", d.showOnMonths)
        return obj
    }

    private fun parseDrawingList(rawJson: String): List<ChartDrawing> {
        return try {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    deserializeDrawing(obj)?.let { add(it) }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun deserializeDrawing(obj: JSONObject): ChartDrawing? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val tool = enumOrDefault(obj.optString("tool"), DrawingTool.TREND_LINE)
        val startTimeSec = obj.optLong("startTimeSec", 0L)
        val startPrice = obj.optDouble("startPrice", Double.NaN)
        val endTimeSec = obj.optLong("endTimeSec", startTimeSec)
        val endPrice = obj.optDouble("endPrice", startPrice)
        if (startPrice.isNaN() || endPrice.isNaN()) return null

        val stopPrice = if (obj.has("stopPrice") && !obj.isNull("stopPrice")) {
            obj.optDouble("stopPrice", Double.NaN).takeUnless { it.isNaN() }
        } else {
            null
        }

        val brushArr = obj.optJSONArray("brushPoints")
        val brushPoints = if (brushArr != null) {
            buildList(brushArr.length()) {
                for (j in 0 until brushArr.length()) {
                    val pair = brushArr.optJSONArray(j) ?: continue
                    if (pair.length() >= 2) {
                        val ts = pair.optLong(0, 0L)
                        val p = pair.optDouble(1, Double.NaN)
                        if (!p.isNaN()) add(ts to p)
                    }
                }
            }
        } else {
            emptyList()
        }

        return ChartDrawing(
            id = id,
            tool = tool,
            startTimeSec = startTimeSec,
            startPrice = startPrice,
            endTimeSec = endTimeSec,
            endPrice = endPrice,
            stopPrice = stopPrice,
            brushPoints = brushPoints,
            colorHex = obj.optLong("colorHex", 0xFF2962FF),
            strokeWidth = obj.optDouble("strokeWidth", 2.0).toFloat().coerceIn(1f, 6f),
            lineStyle = enumOrDefault(obj.optString("lineStyle"), ChartLineStyle.SOLID),
            leftEnd = enumOrDefault(obj.optString("leftEnd"), DrawingLineEnd.NORMAL),
            rightEnd = enumOrDefault(obj.optString("rightEnd"), DrawingLineEnd.NORMAL),
            extendMode = enumOrDefault(obj.optString("extendMode"), DrawingExtendMode.NONE),
            showMiddlePoint = obj.optBoolean("showMiddlePoint", false),
            showPriceLabels = obj.optBoolean("showPriceLabels", false),
            statsMode = enumOrDefault(obj.optString("statsMode"), DrawingStatsMode.HIDDEN),
            statsPosition = enumOrDefault(obj.optString("statsPosition"), DrawingStatsPosition.RIGHT),
            alwaysShowStats = obj.optBoolean("alwaysShowStats", false),
            showBorder = obj.optBoolean("showBorder", true),
            showFill = obj.optBoolean("showFill", true),
            fillColorHex = obj.optLong("fillColorHex", obj.optLong("colorHex", 0xFF2962FF)),
            fillAlpha = obj.optDouble("fillAlpha", 0.18).toFloat().coerceIn(0f, 0.85f),
            showMiddleLine = obj.optBoolean("showMiddleLine", false),
            text = obj.optString("text", ""),
            textColorHex = obj.optLong("textColorHex", 0xFFFFFFFF),
            textSizeSp = obj.optInt("textSizeSp", 12).coerceIn(8, 28),
            textBold = obj.optBoolean("textBold", false),
            textItalic = obj.optBoolean("textItalic", false),
            textVAlign = enumOrDefault(obj.optString("textVAlign"), DrawingTextVAlign.TOP),
            textHAlign = enumOrDefault(obj.optString("textHAlign"), DrawingTextHAlign.RIGHT),
            isLocked = obj.optBoolean("isLocked", false),
            showOnSeconds = obj.optBoolean("showOnSeconds", true),
            showOnMinutes = obj.optBoolean("showOnMinutes", true),
            showOnHours = obj.optBoolean("showOnHours", true),
            showOnDays = obj.optBoolean("showOnDays", true),
            showOnWeeks = obj.optBoolean("showOnWeeks", true),
            showOnMonths = obj.optBoolean("showOnMonths", true),
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return try {
            enumValueOf<T>(name)
        } catch (_: Throwable) {
            default
        }
    }

    companion object {
        private const val PREFS_NAME = "chartpulse_drawings_v1"
        private const val KEY_PREFIX = "ticker_"
        private const val DEFAULTS_PREFIX = "tool_defaults_"
        private const val KEY_CUSTOM_TIMEFRAMES = "custom_timeframes_v1"
    }
}
