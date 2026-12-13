package com.kpss.balikesir.data

import android.content.Context
import android.content.SharedPreferences
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.tasks.await

/**
 * FCM topic'lerini tercihlerle esler: il_<slug> (+ il_genel) ve pt_<kod> (+ pt_belirsiz).
 * Abone olunan kume her topic icin yalnizca gorev basarili olunca guncellenir; offline acilista kalan fark
 * bir sonraki senkronda tekrar denenir.
 */
object TopicSync {

    private const val KEY_SUBSCRIBED = "topics_subscribed"
    private const val KEY_LEGACY_DONE = "legacy_topic_removed"
    private const val LEGACY_TOPIC = "ilanlar"

    fun desiredTopics(t: Tercihler): Set<String> = buildSet {
        t.ilSlugs.forEach { add("il_$it") }
        if (t.genel) add("il_genel")
        t.ptCodes.forEach { add("pt_$it") }
        if (t.belirsiz) add("pt_belirsiz")
    }

    /** Tercih akisini izler (uygulama acilisinda ilk deger de senkronlanir); yeni tercih eskisini keser. */
    suspend fun run(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_PRIVATE)
        Prefs.state.collectLatest { sync(sp, it) }
    }

    private suspend fun sync(sp: SharedPreferences, t: Tercihler) {
        val fcm = FirebaseMessaging.getInstance()

        if (!sp.getBoolean(KEY_LEGACY_DONE, false) && succeeded { fcm.unsubscribeFromTopic(LEGACY_TOPIC) }) {
            sp.edit().putBoolean(KEY_LEGACY_DONE, true).apply()
        }

        val desired = desiredTopics(t)
        val current = sp.getStringSet(KEY_SUBSCRIBED, emptySet()).orEmpty().toMutableSet()
        for (topic in current - desired) {
            if (succeeded { fcm.unsubscribeFromTopic(topic) }) {
                current -= topic
                sp.edit().putStringSet(KEY_SUBSCRIBED, current.toSet()).apply()
            }
        }
        for (topic in desired - current) {
            if (succeeded { fcm.subscribeToTopic(topic) }) {
                current += topic
                sp.edit().putStringSet(KEY_SUBSCRIBED, current.toSet()).apply()
            }
        }
    }

    private suspend fun succeeded(block: () -> Task<Void>): Boolean =
        try {
            block().await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
}
