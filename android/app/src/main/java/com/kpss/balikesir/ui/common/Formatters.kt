package com.kpss.balikesir.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kpss.balikesir.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object IlanFormat {
    val zone: ZoneId = ZoneId.of("Europe/Istanbul")

    private val formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr-TR"))

    private val shortFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("tr-TR"))

    fun date(instant: Instant?): String? = instant?.let { formatter.format(it.atZone(zone)) }

    /** "27 Kas" gibi kisa tarih. */
    fun shortDate(instant: Instant?): String? = instant?.let { shortFormatter.format(it.atZone(zone)) }
}

private val TR: Locale = Locale.forLanguageTag("tr-TR")
private val DOTTED = Regex("""(\p{L}\.){2,}""")
private val LOWER_WORDS = setOf("ve", "ile", "için", "veya", "ya", "da", "de")

/**
 * Tamamı büyük harf gelen başlıkları okunur hale getirir ("ADLİ TIP" -> "Adli Tıp").
 * Metinde küçük harf varsa, parantezli kısaltmalar ve rakam/nokta içeren jetonlar olduğu gibi kalır.
 */
fun displayCase(s: String): String {
    if (s.any { it.isLowerCase() }) return s
    var first = true
    return s.split(' ').joinToString(" ") { token ->
        val keep = token.isEmpty() || token.startsWith("(") || token.any { it.isDigit() } || DOTTED.matches(token)
        val out = when {
            keep -> token
            !first && token.lowercase(TR) in LOWER_WORDS -> token.lowercase(TR)
            else -> token.lowercase(TR).replaceFirstChar { it.titlecase(TR) }
        }
        if (token.isNotEmpty()) first = false
        out
    }
}

sealed interface DeadlineStatus {
    data object Expired : DeadlineStatus
    data object Today : DeadlineStatus
    data class DaysLeft(val days: Int) : DeadlineStatus
}

fun deadlineStatus(sonBasvuru: Instant?, soonThresholdDays: Long = 7): DeadlineStatus? {
    if (sonBasvuru == null) return null
    val days = ChronoUnit.DAYS.between(
        LocalDate.now(IlanFormat.zone),
        sonBasvuru.atZone(IlanFormat.zone).toLocalDate()
    )
    return when {
        days < 0 -> DeadlineStatus.Expired
        days == 0L -> DeadlineStatus.Today
        days <= soonThresholdDays -> DeadlineStatus.DaysLeft(days.toInt())
        else -> null
    }
}

@Composable
fun DeadlineStatus.label(): String = when (this) {
    DeadlineStatus.Expired -> stringResource(R.string.deadline_expired)
    DeadlineStatus.Today -> stringResource(R.string.deadline_today)
    is DeadlineStatus.DaysLeft -> stringResource(R.string.deadline_days_left, days)
}

/**
 * Puan türlerini kısa gösterir: "P3, P93, P94" (en çok [max], fazlası "+N"). "belirsiz" atlanır; boşsa null.
 */
fun ptListText(puanTurleri: List<String>, max: Int = 3): String? {
    val labels = puanTurleri
        .filter { !it.equals("belirsiz", ignoreCase = true) && it.isNotBlank() }
        .map { raw ->
            val n = raw.trim().removePrefix("P").removePrefix("p").toIntOrNull()
            if (n != null) n to "P$n" else Int.MAX_VALUE to raw.trim().uppercase(TR)
        }
        .distinct()
        .sortedWith(compareBy({ it.first }, { it.second }))
        .map { it.second }
    if (labels.isEmpty()) return null
    val shown = labels.take(max).joinToString(", ")
    val rest = labels.size - max
    return if (rest > 0) "$shown +$rest" else shown
}
