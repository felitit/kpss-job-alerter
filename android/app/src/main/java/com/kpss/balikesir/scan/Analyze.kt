package com.kpss.balikesir.scan

import android.content.Context
import org.json.JSONArray
import java.util.Locale

/** contract/KONTRAT.md ile birebir: normalize + analyze (puan turu, KPSS eslesmesi, iller). */

data class Il(val ad: String, val slug: String, val aliases: List<String>)

data class AnalyzeResult(
    val qualifies: Boolean,
    val puanTurleri: List<String>,
    val iller: List<String>,
    val ilKodlari: List<String>
)

/** 81 il listesi (contract/iller.json ile ayni bicim). */
class IlListesi(val iller: List<Il>) {

    private val bySlug: Map<String, Il> = iller.associateBy { it.slug }

    /** normalize(slug|alias) -> il (yapisal ipuclari icin). */
    private val byName: Map<String, Il> = buildMap {
        for (il in iller) {
            put(normalize(il.slug), il)
            for (a in il.aliases) put(normalize(a), il)
        }
    }

    /** Metin taramasi icin sinirli (lookbehind/lookahead) regex'ler; bir kez derlenir. */
    private val textMatchers: List<Pair<Il, List<Regex>>> = iller.map { il ->
        il to (listOf(il.slug) + il.aliases).map { boundary(Regex.escape(normalize(it))) }
    }

    fun bySlug(slug: String): Il? = bySlug[slug]

    internal fun fromHints(hints: List<String>): Set<Il> {
        val out = LinkedHashSet<Il>()
        for (h in hints) {
            val key = normalize(h).trim()
            if (key in PSEUDO_HINTS) continue
            byName[key]?.let { out.add(it) }
        }
        return out
    }

    internal fun fromText(n: String): Set<Il> {
        val out = LinkedHashSet<Il>()
        for ((il, regexes) in textMatchers) {
            if (regexes.any { it.containsMatchIn(n) }) out.add(il)
        }
        return out
    }

    companion object {
        private val PSEUDO_HINTS =
            setOf("turkiye geneli", "bakanlik merkez teskilati", "yurt disi teskilati")

        fun fromJson(json: String): IlListesi {
            val arr = JSONArray(json)
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val aliases = o.optJSONArray("aliases")
                Il(
                    ad = o.getString("ad"),
                    slug = o.getString("slug"),
                    aliases = if (aliases == null) emptyList()
                    else (0 until aliases.length()).map { aliases.getString(it) }
                )
            }
            return IlListesi(list)
        }

        @Volatile
        private var cached: IlListesi? = null

        /** Uygulamada assets/iller.json'dan yuklenir (bir kez). */
        fun fromAssets(context: Context): IlListesi =
            cached ?: synchronized(this) {
                cached ?: context.applicationContext.assets.open("iller.json").use {
                    fromJson(it.readBytes().toString(Charsets.UTF_8))
                }.also { cached = it }
            }
    }
}

private val TR = Locale("tr", "TR")
private val WHITESPACE = Regex("[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+")

private fun boundary(x: String) = Regex("(?<![a-z0-9])$x(?![a-z0-9])")

private val KPSS_PT = Regex("kpss\\s*[-–]?\\s*p\\s*-?\\s*(\\d{1,3})(?!\\d)")
private val PT_ANY = Regex("(?<![a-z0-9])p\\s*-?\\s*(\\d{1,3})(?!\\d)")
private val PT_PUAN = Regex("(?<![a-z0-9])p\\s*-?\\s*(\\d{1,3})(?!\\d)\\s*puan")

/** Karakter esleme (uzunluk korunur): tr-TR kucuk harf + Turkce karakter sadelestirme. */
fun foldTr(s: String): String =
    s.lowercase(TR)
        .replace('ı', 'i').replace('ş', 's').replace('ğ', 'g').replace('ü', 'u')
        .replace('ö', 'o').replace('ç', 'c').replace('â', 'a').replace('î', 'i').replace('û', 'u')

fun normalize(s: String): String = foldTr(s).replace(WHITESPACE, " ")

/**
 * Kural 2 penceresi: her "kpss" gecisinin bitisinden sonraki 200 karakter; eslesmenin BASLANGICI pencerede
 * olmali (regex tum N uzerinde calisir, lookbehind/lookahead pencere disina bakar).
 */
private const val PT_WINDOW = 200

fun analyze(
    metin: String,
    illerListesi: IlListesi,
    kurumAdi: String? = null,
    pozisyon: String? = null,
    illerHint: List<String> = emptyList()
): AnalyzeResult {
    val n = normalize("${kurumAdi.orEmpty()} ${pozisyon.orEmpty()} $metin")

    val codes = sortedSetOf<Int>()
    KPSS_PT.findAll(n).forEach { m -> m.groupValues[1].toIntOrNull()?.let(codes::add) }

    var from = n.indexOf("kpss")
    val hasKpss = from >= 0
    while (from >= 0) {
        val start = from + 4
        val end = start + PT_WINDOW
        for (m in PT_ANY.findAll(n, start)) {
            if (m.range.first >= end) break
            m.groupValues[1].toIntOrNull()?.let(codes::add)
        }
        from = n.indexOf("kpss", from + 1)
    }

    var rule3 = false
    PT_PUAN.findAll(n).forEach { m ->
        rule3 = true
        m.groupValues[1].toIntOrNull()?.let(codes::add)
    }

    val puanTurleri = if (codes.isEmpty()) listOf("belirsiz") else codes.map { "P$it" }

    val bulunan = if (illerHint.isNotEmpty()) illerListesi.fromHints(illerHint) else illerListesi.fromText(n)
    val sirali = bulunan.sortedBy { it.slug }
    val genel = sirali.isEmpty() || sirali.size > MAX_IL
    return AnalyzeResult(
        qualifies = hasKpss || rule3,
        puanTurleri = puanTurleri,
        iller = if (genel) emptyList() else sirali.map { it.ad },
        ilKodlari = if (genel) listOf("genel") else sirali.map { it.slug }
    )
}

private const val MAX_IL = 10
