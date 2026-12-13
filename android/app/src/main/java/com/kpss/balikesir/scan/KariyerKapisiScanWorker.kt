package com.kpss.balikesir.scan

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

/** Telefondan (TR IP) Kariyer Kapisi'ni tarar, KPSS ilanlarini il/puan turu ile Firestore'a yazar. */
class KariyerKapisiScanWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val list = fetchList("0")
        if (list == null) {
            Log.w(TAG, "Liste alinamadi, yeniden denenecek")
            return@withContext Result.retry()
        }
        val iller = IlListesi.fromAssets(context)

        val seen = loadSeen()
        val now = LocalDateTime.now(ISTANBUL)
        var scanned = 0
        var matched = 0
        var written = 0

        try {
            val seenGuids = HashSet<String>()
            for (i in 0 until list.length()) {
                ensureActive()
                val o = list.optJSONObject(i) ?: continue
                val guid = o.optString("guid")
                if (guid.isBlank() || guid in seen.keys || !seenGuids.add(guid)) continue
                val bit = parseDate(o.optString("bitTarih"))
                if (bit != null && bit.isBefore(now)) continue

                val preview = fetchPreview(guid) ?: continue
                scanned++
                val kurum = o.optString("kurumAdi").trim()
                val baslik = o.optString("ilanBaslik").trim()
                val (altMetin, hint) = fetchAltIlan(guid)
                val ilanMetni = cleanBbcode(preview + " " + altMetin)

                val result = analyze(
                    metin = ilanMetni,
                    illerListesi = iller,
                    kurumAdi = kurum,
                    pozisyon = baslik,
                    illerHint = hint
                )
                if (!result.qualifies) {
                    markSeen(seen, guid)
                    continue
                }
                matched++

                val bas = parseDate(o.optString("basTarih"))
                if (bas == null) {
                    Log.w(TAG, "basTarih okunamadi: $guid")
                    continue
                }
                val data = hashMapOf<String, Any?>(
                    "kurumAdi" to kurum.take(290),
                    "pozisyon" to baslik.removePrefix("$kurum - ").trim().take(490),
                    "ilanTarihi" to bas.toTimestamp(),
                    "sonBasvuruTarihi" to bit?.toTimestamp(),
                    "ozetSartlar" to snippet(ilanMetni),
                    "kaynakUrl" to "https://kariyerkapisi.gov.tr/IlanDetay?i=$guid",
                    "kaynak" to "kariyerkapisi",
                    "il" to ilGoruntu(result.iller),
                    "iller" to result.iller,
                    "ilKodlari" to result.ilKodlari,
                    "puanTurleri" to result.puanTurleri.take(MAX_PT),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                when (writeIfAbsent(guid, data)) {
                    WriteResult.WRITTEN -> { written++; markSeen(seen, guid) }
                    WriteResult.EXISTS -> markSeen(seen, guid)
                    WriteResult.FAILED -> Unit
                }
                if (scanned % SAVE_EVERY == 0) saveSeen(seen)
            }
        } finally {
            // Is iptal edilse (WorkManager sure siniri) bile ilerleme kaybolmasin.
            saveSeen(seen)
            Log.i(TAG, "taranan=$scanned eslesen=$matched yazilan=$written")
        }
        Result.success()
    }

    /** "il" gorunum alani: tek il adi | "Turkiye geneli" | "N il". */
    private fun ilGoruntu(iller: List<String>): String = when (iller.size) {
        0 -> "Türkiye geneli"
        1 -> iller[0]
        else -> "${iller.size} il"
    }

    // ---- Firestore ----

    private enum class WriteResult { WRITTEN, EXISTS, FAILED }

    private suspend fun writeIfAbsent(guid: String, data: Map<String, Any?>): WriteResult {
        return try {
            val ref = FirebaseFirestore.getInstance().collection("ilanlar").document(docId(guid))
            val snap = withTimeoutOrNull(FIRESTORE_TIMEOUT_MS) { ref.get().await() }
                ?: return WriteResult.FAILED.also { Log.w(TAG, "get zaman asimi: $guid") }
            if (snap.exists()) return WriteResult.EXISTS
            withTimeoutOrNull(FIRESTORE_TIMEOUT_MS) { ref.set(data).await() }
                ?: return WriteResult.FAILED.also { Log.w(TAG, "set zaman asimi: $guid") }
            WriteResult.WRITTEN
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore hatasi ($guid): ${e.message}")
            WriteResult.FAILED
        }
    }

    private fun docId(guid: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("kariyerkapisi|$guid".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(40)

    // ---- HTTP ----

    private fun fetchList(il: String): JSONArray? {
        val body = JSONObject()
            .put("krM_ID", 0).put("searchText", "").put("il", il).put("ilanTuru", "0")
            .toString()
        val resp = post("/ilan/SearchIlanPublic", body) ?: return null
        return try { JSONArray(resp) } catch (e: Exception) {
            Log.w(TAG, "Liste JSON hatasi: ${e.message}"); null
        }
    }

    private fun fetchPreview(guid: String): String? {
        val resp = post("/ilan/GetIlanPreviewPublic", JSONObject().put("ilanGuid", guid).toString())
            ?: return null
        return try { JSONObject(resp).optString("ilanMetni") } catch (e: Exception) {
            Log.w(TAG, "Onizleme JSON hatasi ($guid): ${e.message}"); null
        }
    }

    /** Alt ilanlar: (ilanMetni + unvan birlesimi, kontenjanList il adlari). Hata halinde ipucusuz devam. */
    private fun fetchAltIlan(guid: String): Pair<String, List<String>> {
        val resp = post("/altilan/GetAltIlanInfoByIlanIdPublic", JSONObject().put("ilanGuid", guid).toString())
            ?: return "" to emptyList()
        return try {
            val t = resp.trim()
            val arr = if (t.startsWith("[")) JSONArray(t) else JSONArray().put(JSONObject(t))
            val text = StringBuilder()
            val hint = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                text.append(a.optString("ilanMetni")).append(' ').append(a.optString("unvan")).append(' ')
                val k = a.optJSONArray("kontenjanList") ?: continue
                for (j in 0 until k.length()) {
                    val il = k.optJSONObject(j)?.optString("il").orEmpty().trim()
                    if (il.isNotEmpty()) hint.add(il)
                }
            }
            text.toString() to hint.toList()
        } catch (e: Exception) {
            Log.w(TAG, "Alt ilan JSON hatasi ($guid): ${e.message}")
            "" to emptyList()
        }
    }

    private fun post(path: String, body: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "HTTP $code $path")
                return null
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            Log.w(TAG, "Ag hatasi $path: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ---- Seen set ("<epochMillis>|<guid>" girdileri; en yeni MAX_SEEN tutulur) ----

    private fun loadSeen(): LinkedHashMap<String, Long> {
        val m = LinkedHashMap<String, Long>()
        for (entry in prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty()) {
            val i = entry.indexOf('|')
            if (i <= 0) continue
            val ts = entry.substring(0, i).toLongOrNull() ?: continue
            m[entry.substring(i + 1)] = ts
        }
        return m
    }

    private fun markSeen(seen: MutableMap<String, Long>, guid: String) {
        seen[guid] = System.currentTimeMillis()
    }

    private fun saveSeen(seen: Map<String, Long>) {
        val kept = seen.entries.sortedByDescending { it.value }.take(MAX_SEEN)
        prefs.edit()
            .putStringSet(KEY_SEEN, kept.map { "${it.value}|${it.key}" }.toSet())
            .apply()
    }

    // ---- Metin / eslesme ----

    private fun parseDate(s: String): LocalDateTime? = try {
        if (s.isBlank()) null else LocalDateTime.parse(s.trim().take(19))
    } catch (e: Exception) { null }

    private fun LocalDateTime.toTimestamp(): Timestamp =
        Timestamp(Date.from(atZone(ISTANBUL).toInstant()))

    private fun cleanBbcode(s: String): String =
        s.replace(Regex("\\[url=([^\\]]*)\\]", RegexOption.IGNORE_CASE), " $1 ")
            .replace(Regex("\\[/?[a-zA-Z*]+(=[^\\]]*)?\\]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** ozetSartlar: "kpss" / P-kodu cevresinden ~400 karakter. ilanMetni bosluklari tekillestirilmis olmali. */
    private fun snippet(ilanMetni: String): String {
        if (ilanMetni.isBlank()) return ""
        val n = foldTr(ilanMetni) // uzunluk korunur
        val idx = n.indexOf("kpss").takeIf { it >= 0 }
            ?: P_KODU.find(n)?.range?.first
        val start = if (idx == null) 0 else maxOf(0, idx - 150)
        return ilanMetni.substring(start, minOf(ilanMetni.length, start + 400)).trim()
    }

    private companion object {
        const val TAG = "KKScan"
        const val BASE = "https://api.kariyerkapisi.gov.tr/api"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36"
        const val TIMEOUT_MS = 20_000
        const val FIRESTORE_TIMEOUT_MS = 45_000L
        const val PREFS = "kk_prefs"
        const val KEY_SEEN = "kk_seen_v2"
        const val MAX_SEEN = 5_000
        const val SAVE_EVERY = 20
        const val MAX_PT = 30
        val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")
        val P_KODU = Regex("(?<![a-z0-9])p\\s*-?\\s*\\d{1,3}(?!\\d)")
    }
}
