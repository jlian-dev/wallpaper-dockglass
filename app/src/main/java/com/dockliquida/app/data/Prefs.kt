package com.dockliquida.app.data

import android.content.Context
import android.content.SharedPreferences
import com.dockliquida.app.glass.GlassParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class SavedDock(val params: GlassParams, val width: Int, val height: Int) {
    fun atSize(outW: Int, outH: Int): GlassParams =
        params.resized(outW.toDouble() / width, outH.toDouble() / height)
}

/** Mantém o enquadramento da foto ao usar a geometria e o vidro da Dock compartilhada. */
internal fun Wall.homeDock(shared: SavedDock?): GlassParams {
    if (!dockEnabled || shared == null) return dock
    return shared.atSize(outW, outH).copy(zoom = dock.zoom, panX = dock.panX, panY = dock.panY, wpBlur = dock.wpBlur)
}

internal fun Wall.showsHomeDock(shared: SavedDock?): Boolean =
    dockEnabled && homeDock(shared).isDockVisibleIn(outW, outH)

/*
 * Prefs.kt
 * --------------------------------------------------------------------------
 * Preferências do app (era o objeto PREF do script.js). Cada uma é um StateFlow: quando você muda
 * o valor, a interface que o observa se redesenha sozinha, e o valor é gravado no SharedPreferences.
 */
class Prefs private constructor(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("dockPrefs", Context.MODE_PRIVATE)

    private fun <T> flow(initial: T): MutableStateFlow<T> = MutableStateFlow(initial)

    private val _theme = flow(sp.getString("tema", "auto")!!)                 // auto | claro | escuro
    private val _quality = flow(sp.getFloat("qualidade", 1f))                  // 0,6 rápida · 1 normal · 1,6 nítida
    private val _individual = flow(sp.getBoolean("dockIndividual", true))     // cada wallpaper guarda a própria dock
    private val _savedDock = flow(readSavedDock())
    private val _glassFull = flow(sp.getBoolean("glassFull", false))
    private val _dynamicColors = flow(sp.getBoolean("dynamicColors", true))   // true = Material You; false = cinzas neutros          // barra inferior com vidro mais transparente
    private val _amoled = flow(sp.getBoolean("amoled", false))                // true = fundo preto puro no tema escuro (telas OLED)
    private val _rotOn = flow(sp.getBoolean("trocaAtiva", false))
    private val _rotationOrder = flow(readRotationOrder())
    private val _rotHours = flow(sp.getInt("trocaHoras", 24))
    private val _rotTarget = flow(sp.getString("trocaAlvo", "home")!!)         // home | lock | both
    private val _lastWall = flow(sp.getString("lastWall", null))               // wallpaper aberto por último (prévia da Home)
    private val _gallerySort = flow(sp.getString("galeriaOrdem", GallerySort.RECENT.key)!!)   // recent | oldest | name | manual
    private val _dnMode = flow(sp.getString("diaNoiteModo", DN_MODE_TIME)!!)                  // time | theme
    private val _dnDayStart = flow(sp.getInt("diaNoiteDia", DN_DEFAULT_DAY_START))            // minutos desde 00:00
    private val _dnNightStart = flow(sp.getInt("diaNoiteNoite", DN_DEFAULT_NIGHT_START))

    val theme: StateFlow<String> = _theme.asStateFlow()
    val quality: StateFlow<Float> = _quality.asStateFlow()
    val individual: StateFlow<Boolean> = _individual.asStateFlow()
    internal val savedDock = _savedDock.asStateFlow()
    val glassFull: StateFlow<Boolean> = _glassFull.asStateFlow()
    val dynamicColors: StateFlow<Boolean> = _dynamicColors.asStateFlow()
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()
    val rotOn: StateFlow<Boolean> = _rotOn.asStateFlow()
    internal val rotationOrder = _rotationOrder.asStateFlow()
    val rotHours: StateFlow<Int> = _rotHours.asStateFlow()
    val rotTarget: StateFlow<String> = _rotTarget.asStateFlow()
    val lastWall: StateFlow<String?> = _lastWall.asStateFlow()
    val gallerySort: StateFlow<String> = _gallerySort.asStateFlow()
    val dnMode: StateFlow<String> = _dnMode.asStateFlow()
    val dnDayStart: StateFlow<Int> = _dnDayStart.asStateFlow()
    val dnNightStart: StateFlow<Int> = _dnNightStart.asStateFlow()

    fun setTheme(v: String) { _theme.value = v; sp.edit().putString("tema", v).apply() }
    fun setQuality(v: Float) { _quality.value = v; sp.edit().putFloat("qualidade", v).apply() }
    fun setIndividual(v: Boolean) { _individual.value = v; sp.edit().putBoolean("dockIndividual", v).apply() }
    fun setGlassFull(v: Boolean) { _glassFull.value = v; sp.edit().putBoolean("glassFull", v).apply() }
    fun setDynamicColors(v: Boolean) { _dynamicColors.value = v; sp.edit().putBoolean("dynamicColors", v).apply() }
    fun setAmoled(v: Boolean) { _amoled.value = v; sp.edit().putBoolean("amoled", v).apply() }
    fun setRotOn(v: Boolean) { _rotOn.value = v; sp.edit().putBoolean("trocaAtiva", v).apply() }
    fun setRotHours(v: Int) { _rotHours.value = v; sp.edit().putInt("trocaHoras", v).apply() }
    fun setRotTarget(v: String) { _rotTarget.value = v; sp.edit().putString("trocaAlvo", v).apply() }
    fun setLastWall(id: String?) { _lastWall.value = id; sp.edit().putString("lastWall", id).apply() }
    fun setGallerySort(v: String) { _gallerySort.value = v; sp.edit().putString("galeriaOrdem", v).apply() }
    fun setDnMode(v: String) { _dnMode.value = v; sp.edit().putString("diaNoiteModo", v).apply() }
    fun setDnDayStart(minutes: Int) { _dnDayStart.value = minutes; sp.edit().putInt("diaNoiteDia", minutes).apply() }
    fun setDnNightStart(minutes: Int) { _dnNightStart.value = minutes; sp.edit().putInt("diaNoiteNoite", minutes).apply() }

    private fun readRotationOrder(): RotationOrder {
        return try {
            val raw = sp.getString("rotationOrder", null) ?: return RotationOrder()
            val obj = JSONObject(raw)
            val array = obj.getJSONArray("ids")
            val ids = (0 until array.length()).mapNotNull { array.opt(it) as? String }.distinct()
            RotationOrder(obj.optBoolean("enabled", false), ids, obj.getString("revision"))
        } catch (_: Exception) { RotationOrder() }
    }

    @Synchronized
    internal fun setRotationOrder(enabled: Boolean? = null, ids: List<String>? = null) {
        val old = _rotationOrder.value
        val changed = old.copy(enabled = enabled ?: old.enabled, ids = ids?.distinct() ?: old.ids)
        if (changed == old) return
        val next = changed.copy(revision = UUID.randomUUID().toString())
        val json = JSONObject().put("enabled", next.enabled).put("ids", JSONArray(next.ids)).put("revision", next.revision)
        sp.edit().putString("rotationOrder", json.toString()).apply()
        _rotationOrder.value = next
    }

    /**
     * Última dock usada + o tamanho de saída em que ela foi ajustada. Serve para (1) o modo "dock
     * compartilhada" e (2) começar um wallpaper novo já com os seus ajustes de sempre (reescalados).
     */
    private fun readSavedDock(): SavedDock? {
        return try {
            val s = sp.getString("lastDock", null) ?: return null
            val o = JSONObject(s)
            SavedDock(glassFromJson(o.getJSONObject("dock")), o.getInt("outW"), o.getInt("outH"))
        } catch (e: Exception) { null }
    }
    fun saveLastDock(d: GlassParams, outW: Int, outH: Int) {
        sp.edit().putString("lastDock", JSONObject().put("dock", d.toJson()).put("outW", outW).put("outH", outH).toString()).apply()
        _savedDock.value = SavedDock(d, outW, outH)
    }

    /** Dock inicial para uma saída outW×outH: a última usada reescalada, ou a padrão se não houver. */
    fun initialDock(outW: Int, outH: Int): GlassParams {
        val saved = _savedDock.value ?: return GlassParams.initialFor(outW, outH)
        return saved.atSize(outW, outH).copy(zoom = 100, panX = 0, panY = 0)
    }

    /**
     * A dock que vale para este wallpaper: a própria dele (modo "dock individual") ou a compartilhada
     * (a última usada, reescalada para o tamanho dele). O enquadramento (zoom/pan/desfoque do fundo)
     * é SEMPRE do wallpaper.
     */
    fun dockFor(w: Wall): GlassParams = w.homeDock(if (_individual.value) null else _savedDock.value)

    // ---- backup (.dckl): todas as preferências vão e voltam como JSON, com o tipo de cada valor ----
    fun exportJson(): String {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            val item = JSONObject()
            when (v) {
                is Boolean -> item.put("t", "b").put("v", v)
                is Int -> item.put("t", "i").put("v", v)
                is Long -> item.put("t", "l").put("v", v)
                is Float -> item.put("t", "f").put("v", v.toDouble())
                is String -> item.put("t", "s").put("v", v)
                else -> continue
            }
            o.put(k, item)
        }
        return o.toString()
    }

    @Synchronized
    fun importJson(json: String) {
        val o = JSONObject(json)
        val e = sp.edit().clear()
        for (k in o.keys()) {
            val x = o.getJSONObject(k)
            when (x.getString("t")) {
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "s" -> e.putString(k, x.getString("v"))
            }
        }
        e.commit()                                                  // commit (síncrono): o reload abaixo já enxerga os valores
        reload()
    }

    /** Relê tudo do SharedPreferences e atualiza os fluxos (a interface se redesenha sozinha). */
    @Synchronized
    fun reload() {
        _rotationOrder.value = readRotationOrder()
        _savedDock.value = readSavedDock()
        _theme.value = sp.getString("tema", "auto")!!; _quality.value = sp.getFloat("qualidade", 1f)
        _individual.value = sp.getBoolean("dockIndividual", true); _glassFull.value = sp.getBoolean("glassFull", false)
        _dynamicColors.value = sp.getBoolean("dynamicColors", true); _amoled.value = sp.getBoolean("amoled", false)
        _rotOn.value = sp.getBoolean("trocaAtiva", false); _rotHours.value = sp.getInt("trocaHoras", 24)
        _rotTarget.value = sp.getString("trocaAlvo", "home")!!; _lastWall.value = sp.getString("lastWall", null)
        _gallerySort.value = sp.getString("galeriaOrdem", GallerySort.RECENT.key)!!
        _dnMode.value = sp.getString("diaNoiteModo", DN_MODE_TIME)!!
        _dnDayStart.value = sp.getInt("diaNoiteDia", DN_DEFAULT_DAY_START); _dnNightStart.value = sp.getInt("diaNoiteNoite", DN_DEFAULT_NIGHT_START)
    }

    @Synchronized
    fun resetAll() {
        sp.edit().clear().apply()
        _rotationOrder.value = RotationOrder()
        _savedDock.value = null
        _theme.value = "auto"; _quality.value = 1f; _individual.value = true; _glassFull.value = false
        _dynamicColors.value = true; _amoled.value = false
        _rotOn.value = false; _rotHours.value = 24; _rotTarget.value = "home"; _lastWall.value = null
        _gallerySort.value = GallerySort.RECENT.key; _dnMode.value = DN_MODE_TIME
        _dnDayStart.value = DN_DEFAULT_DAY_START; _dnNightStart.value = DN_DEFAULT_NIGHT_START
    }

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
