package com.convx.music.network

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.convx.music.constants.FyAllowedExtensionsKey
import com.convx.music.constants.FyEnableFtpBackendKey
import com.convx.music.constants.FyLastSyncTimestampKey
import com.convx.music.db.MusicDatabase
import com.convx.music.utils.NetworkLibraryImporter
import com.convx.music.utils.dataStore
import com.convx.storage.data.NetworkMusicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.util.concurrent.TimeUnit
import androidx.datastore.preferences.core.edit

data class NetworkSyncStatus(
    val syncing: Boolean = false,
    val activeServerName: String? = null,
    val addedTotal: Int = 0,
    val updatedTotal: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val lastError: String? = null,
)

/**
 * Periodic & manual incremental indexer across all configured SMB, Navidrome/Subsonic,
 * WebDAV, and FTP/FTPS servers.
 */
class NetworkSyncWorker(
    private val appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val database: MusicDatabase by inject()
    private val repository: NetworkMusicRepository by inject()

    override suspend fun doWork(): Result {
        val prefs = appContext.dataStore.data.first()
        val allowedExt = NetworkLibraryImporter.parseExtensions(prefs[FyAllowedExtensionsKey])
        val ftpEnabled = prefs[FyEnableFtpBackendKey] ?: false
        repository.setFtpEnabled(ftpEnabled)

        val servers = runCatching { repository.loadServers() }.getOrElse { error ->
            mutableStatus.value = mutableStatus.value.copy(syncing = false, lastError = error.message)
            return Result.retry()
        }

        var totalAdded = 0
        var totalUpdated = 0
        var firstError: String? = null

        for (server in servers) {
            if (server.protocol == com.convx.storage.domain.NetworkProtocol.FTP && !ftpEnabled) continue
            mutableStatus.value = mutableStatus.value.copy(
                syncing = true,
                activeServerName = server.name,
                lastError = null,
            )
            runCatching {
                NetworkLibraryImporter.import(database, repository, server.id, allowedExt)
            }.onSuccess { result ->
                totalAdded += result.added
                totalUpdated += result.updated
            }.onFailure { err ->
                Timber.tag("NetworkSync").w(err, "Sync failed for ${server.name}")
                if (firstError == null) firstError = "${server.name}: ${err.message ?: "sync failed"}"
            }
        }

        val now = System.currentTimeMillis()
        appContext.dataStore.edit { it[FyLastSyncTimestampKey] = now }
        mutableStatus.value = NetworkSyncStatus(
            syncing = false,
            activeServerName = null,
            addedTotal = totalAdded,
            updatedTotal = totalUpdated,
            lastSyncedAtMillis = now,
            lastError = firstError,
        )
        return if (firstError != null && totalAdded == 0 && totalUpdated == 0 && servers.isNotEmpty()) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "fyplayer_network_periodic_sync"
        private const val MANUAL_WORK_NAME = "fyplayer_network_manual_sync"

        private val mutableStatus = MutableStateFlow(NetworkSyncStatus())
        val status = mutableStatus.asStateFlow()

        fun triggerManualSync(context: Context) {
            val request = OneTimeWorkRequestBuilder<NetworkSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(MANUAL_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun schedulePeriodic(context: Context, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            if (intervalHours <= 0) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceAtLeast(1).toLong()
            val request = PeriodicWorkRequestBuilder<NetworkSyncWorker>(safeHours, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
