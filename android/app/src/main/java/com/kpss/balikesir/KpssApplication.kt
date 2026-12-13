package com.kpss.balikesir

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.kpss.balikesir.data.Prefs
import com.kpss.balikesir.data.TopicSync
import com.kpss.balikesir.scan.KariyerKapisiScanWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class KpssApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        NotificationConfig.createChannel(this)
        Prefs.init(this)
        appScope.launch { TopicSync.run(this@KpssApplication) }
        scheduleKariyerKapisiScan()
    }

    private fun scheduleKariyerKapisiScan() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val wm = WorkManager.getInstance(this)
        wm.enqueueUniquePeriodicWork(
            "kk_tarama",
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<KariyerKapisiScanWorker>(3, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
        )
        wm.enqueueUniqueWork(
            "kk_tarama_ilk",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<KariyerKapisiScanWorker>()
                .setConstraints(constraints)
                .build()
        )
    }
}
