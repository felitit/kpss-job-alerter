package com.kpss.balikesir.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Kullanici tercihleri. ptCodes kucuk harf ("p94"); ilSlugs il slug'lari ("balikesir"). */
data class Tercihler(
    val ilSlugs: Set<String> = setOf("balikesir"),
    val ptCodes: Set<String> = setOf("p94"),
    val genel: Boolean = false,
    val belirsiz: Boolean = false
) {
    /** Firestore whereArrayContainsAny degerleri (en fazla 30). */
    val ilKodlari: List<String>
        get() = ilSlugs.sorted() + if (genel) listOf("genel") else emptyList()
}

object Prefs {

    const val PREFS_NAME = "kpss_prefs"
    const val MAX_SECIM = 30

    private const val KEY_IL = "ilSlugs"
    private const val KEY_PT = "ptCodes"
    private const val KEY_GENEL = "genel"
    private const val KEY_BELIRSIZ = "belirsiz"

    private lateinit var sp: SharedPreferences
    private val _state = MutableStateFlow(Tercihler())
    val state: StateFlow<Tercihler> = _state.asStateFlow()

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _state.value = read()
    }

    private fun read(): Tercihler {
        val defaults = Tercihler()
        return Tercihler(
            ilSlugs = if (sp.contains(KEY_IL)) sp.getStringSet(KEY_IL, null).orEmpty().toSet() else defaults.ilSlugs,
            ptCodes = if (sp.contains(KEY_PT)) sp.getStringSet(KEY_PT, null).orEmpty().toSet() else defaults.ptCodes,
            genel = sp.getBoolean(KEY_GENEL, defaults.genel),
            belirsiz = sp.getBoolean(KEY_BELIRSIZ, defaults.belirsiz)
        )
    }

    private fun toplamSecim(t: Tercihler) = t.ilSlugs.size + if (t.genel) 1 else 0

    /** Secimi degistirir; limit asilacaksa false doner ve degismez. */
    @Synchronized
    fun setIl(slug: String, selected: Boolean): Boolean {
        val t = _state.value
        if (selected == (slug in t.ilSlugs)) return true
        if (selected && toplamSecim(t) >= MAX_SECIM) return false
        val next = if (selected) t.ilSlugs + slug else t.ilSlugs - slug
        sp.edit().putStringSet(KEY_IL, next).apply()
        _state.value = t.copy(ilSlugs = next)
        return true
    }

    @Synchronized
    fun setPt(code: String, selected: Boolean) {
        val c = code.lowercase()
        val t = _state.value
        if (selected == (c in t.ptCodes)) return
        val next = if (selected) t.ptCodes + c else t.ptCodes - c
        sp.edit().putStringSet(KEY_PT, next).apply()
        _state.value = t.copy(ptCodes = next)
    }

    /** Limit asilacaksa (30 il + genel) false doner. */
    @Synchronized
    fun setGenel(value: Boolean): Boolean {
        val t = _state.value
        if (value == t.genel) return true
        if (value && toplamSecim(t) >= MAX_SECIM) return false
        sp.edit().putBoolean(KEY_GENEL, value).apply()
        _state.value = t.copy(genel = value)
        return true
    }

    @Synchronized
    fun setBelirsiz(value: Boolean) {
        val t = _state.value
        if (value == t.belirsiz) return
        sp.edit().putBoolean(KEY_BELIRSIZ, value).apply()
        _state.value = t.copy(belirsiz = value)
    }

    /** "P12", "p 12", "12" -> "p12"; 1-999 disinda null. */
    fun normalizePt(input: String): String? {
        val digits = input.trim().removePrefix("P").removePrefix("p").trim()
        if (digits.isEmpty() || digits.length > 3 || !digits.all { it in '0'..'9' }) return null
        val n = digits.toInt()
        return if (n in 1..999) "p$n" else null
    }
}
