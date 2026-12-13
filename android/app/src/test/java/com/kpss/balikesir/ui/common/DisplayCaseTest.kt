package com.kpss.balikesir.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayCaseTest {

    @Test
    fun buyukHarfliBaslikKucultulur() {
        assertEquals("Adli Tıp Kurumu Başkanlığı", displayCase("ADLİ TIP KURUMU BAŞKANLIĞI"))
        assertEquals(
            "Sosyal Güvenlik Kurumu Başkanlığı",
            displayCase("SOSYAL GÜVENLİK KURUMU BAŞKANLIĞI")
        )
    }

    @Test
    fun karisikHarfliMetinaDokunulmaz() {
        assertEquals("Balıkesir Üniversitesi", displayCase("Balıkesir Üniversitesi"))
    }

    @Test
    fun parantezliKisaltmaKorunur() {
        assertEquals(
            "Türkiye İstatistik Kurumu (TÜİK)",
            displayCase("TÜRKİYE İSTATİSTİK KURUMU (TÜİK)")
        )
    }

    @Test
    fun rakamliJetonKorunur() {
        assertEquals(
            "2026/2 Sözleşmeli Personel Alım İlanı",
            displayCase("2026/2 SÖZLEŞMELİ PERSONEL ALIM İLANI")
        )
    }

    @Test
    fun baglaclarKucukKalir() {
        assertEquals("Sağlık ve Sosyal Hizmetler", displayCase("SAĞLIK VE SOSYAL HİZMETLER"))
        assertEquals("T.C. Sağlık Bakanlığı", displayCase("T.C. SAĞLIK BAKANLIĞI"))
    }
}

class PtListTextTest {

    @Test
    fun siralarVeKisaltir() {
        assertEquals("P94", ptListText(listOf("p94")))
        assertEquals("P3, P93, P94", ptListText(listOf("P94", "p3", "p93")))
        assertEquals("P3, P93, P94 +2", ptListText(listOf("p121", "p94", "p3", "p93", "p122")))
    }

    @Test
    fun belirsizVeBosGosterilmez() {
        assertEquals(null, ptListText(listOf("belirsiz")))
        assertEquals(null, ptListText(emptyList()))
    }
}
