package com.kpss.balikesir.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.time.Instant

object IlanRepository {

    private const val COLLECTION = "ilanlar"
    private const val LIST_LIMIT = 200L
    private const val FIRST_RESULT_TIMEOUT_MS = 10_000L

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()

    /** PT suzgeci istemci tarafinda: kesisim dolu VEYA (belirsiz acik ve ilan "belirsiz" iceriyor). */
    internal fun Ilan.matchesPt(t: Tercihler): Boolean {
        val pts = puanTurleri.map { it.lowercase() }
        return pts.any { it in t.ptCodes } || (t.belirsiz && "belirsiz" in pts)
    }

    fun observeIlanlar(t: Tercihler): Flow<List<Ilan>> = callbackFlow<List<Ilan>> {
        // whereArrayContainsAny bos liste kabul etmez ve en fazla 30 deger alir.
        val kodlar = t.ilKodlari.take(Prefs.MAX_SECIM)
        if (kodlar.isEmpty()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        // Sunucudan (veya dolu onbellekten) ilk yanit gelmezse Failure'a dusur.
        val timeout = launch {
            delay(FIRST_RESULT_TIMEOUT_MS)
            close(IOException("No result from server or cache"))
        }
        val registration = db.collection(COLLECTION)
            .whereArrayContainsAny("ilKodlari", kodlar)
            .orderBy("ilanTarihi", Query.Direction.DESCENDING)
            .limit(LIST_LIMIT)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                // Bos onbellek yanitini yok say: sunucunun gercek yanitini bekle (Loading kalir).
                if (snapshot.metadata.isFromCache && snapshot.isEmpty) return@addSnapshotListener
                timeout.cancel()
                trySend(
                    snapshot.documents
                        .mapNotNull { runCatching { it.toIlan() }.getOrNull() }
                        .filter { it.matchesPt(t) }
                )
            }
        awaitClose {
            timeout.cancel()
            registration.remove()
        }
    }.distinctUntilChanged()

    suspend fun getIlan(id: String): Ilan? {
        if (id.isBlank()) return null
        return db.collection(COLLECTION).document(id).get().await().toIlan()
    }

    private fun DocumentSnapshot.toIlan(): Ilan? {
        if (!exists()) return null
        return Ilan(
            id = id,
            kurumAdi = getString("kurumAdi").orEmpty(),
            pozisyon = getString("pozisyon").orEmpty(),
            ilanTarihi = getTimestamp("ilanTarihi")?.asInstant()
                ?: getTimestamp("createdAt")?.asInstant(),
            sonBasvuruTarihi = getTimestamp("sonBasvuruTarihi")?.asInstant(),
            ozetSartlar = getString("ozetSartlar").orEmpty(),
            kaynakUrl = getString("kaynakUrl").orEmpty(),
            kaynak = getString("kaynak").orEmpty(),
            il = getString("il").orEmpty(),
            iller = stringList("iller"),
            ilKodlari = stringList("ilKodlari"),
            puanTurleri = stringList("puanTurleri")
        )
    }

    private fun DocumentSnapshot.stringList(field: String): List<String> =
        (get(field) as? List<*>)?.filterIsInstance<String>().orEmpty()

    private fun Timestamp.asInstant(): Instant =
        Instant.ofEpochSecond(seconds, nanoseconds.toLong())
}
