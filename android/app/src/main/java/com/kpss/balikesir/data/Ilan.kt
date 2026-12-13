package com.kpss.balikesir.data

import java.time.Instant

data class Ilan(
    val id: String,
    val kurumAdi: String,
    val pozisyon: String,
    val ilanTarihi: Instant?,
    val sonBasvuruTarihi: Instant?,
    val ozetSartlar: String,
    val kaynakUrl: String,
    val kaynak: String,
    val il: String,
    val iller: List<String> = emptyList(),
    val ilKodlari: List<String> = emptyList(),
    val puanTurleri: List<String> = emptyList()
)
