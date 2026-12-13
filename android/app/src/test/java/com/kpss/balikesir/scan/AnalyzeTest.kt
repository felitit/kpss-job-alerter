package com.kpss.balikesir.scan

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AnalyzeTest {

    // Birim testin calisma dizini android/app.
    private val iller = IlListesi.fromJson(File("../../contract/iller.json").readText(Charsets.UTF_8))

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

    @Test
    fun ortakVektorlerinHepsiGecer() {
        val root = JSONObject(File("../../contract/vectors.json").readText(Charsets.UTF_8))
        val cases = root.getJSONArray("cases")
        assertTrue("vaka bulunamadi", cases.length() > 0)

        val failures = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val hint = c.optJSONArray("illerHint")?.strings().orEmpty()
            val exp = c.getJSONObject("beklenen")
            val got = analyze(metin = c.getString("metin"), illerListesi = iller, illerHint = hint)

            fun check(field: String, expected: Any, actual: Any) {
                if (expected != actual) failures += "$name.$field: beklenen=$expected gelen=$actual"
            }
            check("qualifies", exp.getBoolean("qualifies"), got.qualifies)
            check("ilKodlari", exp.getJSONArray("ilKodlari").strings(), got.ilKodlari)
            check("iller", exp.getJSONArray("iller").strings(), got.iller)
            check("puanTurleri", exp.getJSONArray("puanTurleri").strings(), got.puanTurleri)
        }
        assertEquals("Basarisiz vektorler:\n" + failures.joinToString("\n"), 0, failures.size)
    }

    @Test
    fun normalizeKontratKurallari() {
        assertEquals("istanbul izmir", normalize("İSTANBUL  İZMİR"))
        assertEquals("k.maras'ta", normalize("K.Maraş'ta"))
        assertEquals("a b", normalize("a \n\t b"))
    }
}
