package io.github.catadoxy.disketarr.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.network.ApiClient
import io.github.catadoxy.disketarr.data.network.DisketarrApiService
import io.github.catadoxy.disketarr.viewmodel.asSeasonSummaries
import io.github.catadoxy.disketarr.viewmodel.buildTrackRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Marks one episode watched through Floppy, then refreshes every widget instance. */
class MarkWatchedWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val source = inputData.getString(WidgetActionReceiver.EXTRA_SOURCE) ?: return Result.failure()
        val mediaType = inputData.getString(WidgetActionReceiver.EXTRA_MEDIA_TYPE) ?: return Result.failure()
        val mediaId = inputData.getString(WidgetActionReceiver.EXTRA_MEDIA_ID) ?: return Result.failure()
        val library = LibraryType.apiParam(inputData.getString(WidgetActionReceiver.EXTRA_LIBRARY))
            ?: LibraryType.TV
        val season = inputData.getInt(WidgetActionReceiver.EXTRA_SEASON, -1)
        val episode = inputData.getInt(WidgetActionReceiver.EXTRA_EPISODE, -1)
        if (season < 0 || episode < 0) return Result.failure()

        val settings = SettingsStore(applicationContext)
        val pendingKey = inputData.getString(WidgetActionReceiver.EXTRA_PENDING_KEY)
            ?: widgetWatchKey(source, mediaId, library, season, episode)
        if (!settings.isConfigured) {
            WidgetPendingWatches.remove(applicationContext, pendingKey)
            return Result.failure()
        }

        val marked = runCatching {
            val service = ApiClient.getService(settings)
            // Floppy files a watch in the library that already tracks the season,
            // so an untracked season has to be created there first - otherwise
            // it lands in the TV Seasons library together with a stray copy of
            // the show.
            ensureSeasonTracked(service, source, mediaId, season, library)
            service.markEpisodeWatched(
                mediaType = widgetMediaType(mediaType),
                source = source,
                mediaId = mediaId,
                seasonNumber = season,
                episodeNumber = episode,
                libraryMediaType = LibraryType.apiParam(library),
            )
        }

        // Fetch the post-write list while the row is still optimistically
        // hidden. The widget can then repaint from the cache instead of waiting
        // for a network reload after the API has answered.
        val cacheReady = if (marked.isSuccess) prefetchWidgets(settings) else emptySet()

        // The row was hidden optimistically when the tap came in. Stop hiding
        // it now, whether the write worked or not; on failure the refresh
        // below brings it back with an error instead of leaving a row missing.
        WidgetPendingWatches.remove(applicationContext, pendingKey)

        if (marked.isFailure) {
            toast("Could not mark watched")
            notify("Could not mark watched")
            refreshWidgets(feedback = "Could not mark watched")
            return Result.failure()
        }
        toast("Marked watched")
        notify("Marked watched")
        refreshWidgets(cacheReadyIds = cacheReady)
        return Result.success()
    }

    /**
     * Loads the post-write list into each widget's cache.
     *
     * Returns the widgets whose cache is ready. A widget that fails to prefetch
     * is left to the normal network refresh - the mark itself still succeeded.
     */
    private suspend fun prefetchWidgets(settings: SettingsStore): Set<Int> {
        val manager = AppWidgetManager.getInstance(applicationContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(applicationContext, ShowWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return emptySet()

        val started = System.currentTimeMillis()
        val ready = coroutineScope {
            ids.map { id ->
                async(Dispatchers.IO) {
                    runCatching {
                        val config = ShowWidgetData.config(applicationContext, id)
                        // The history list is a ~10s aggregate and does not
                        // advance to a next episode; leave it to the normal refresh.
                        if (config.type == "recent") {
                            null
                        } else {
                            val items = ShowWidgetData.load(settings, config)
                            ShowWidgetData.saveCache(applicationContext, id, config.type, items)
                            id
                        }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull().toSet()
        }
        android.util.Log.d(
            "ShowWidget",
            "Prefetched ${ready.size}/${ids.size} widget(s) in " +
                "${System.currentTimeMillis() - started}ms",
        )
        return ready
    }

    /**
     * Refreshes every widget instance.
     *
     * The launcher rebinds the collection view lazily, and a single update
     * right after the API call is often ignored while the app is in the
     * background - hence the second pass.
     */
    private suspend fun refreshWidgets(
        feedback: String? = null,
        cacheReadyIds: Set<Int> = emptySet(),
    ) {
        val manager = AppWidgetManager.getInstance(applicationContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(applicationContext, ShowWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return
        // One RemoteViews update, then extra collection bind passes. Re-setting
        // the adapter on every pass makes the launcher rebuild the whole list
        // and flash the posters.
        ids.forEach {
            ShowWidgetUpdater.update(
                applicationContext,
                it,
                feedback,
                preferCache = it in cacheReadyIds,
            )
        }
        kotlinx.coroutines.delay(1000)
        ids.forEach { manager.notifyAppWidgetViewDataChanged(it, io.github.catadoxy.disketarr.R.id.widget_list) }
        kotlinx.coroutines.delay(1000)
        ids.forEach { manager.notifyAppWidgetViewDataChanged(it, io.github.catadoxy.disketarr.R.id.widget_list) }
    }

    private fun toast(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun notify(message: String) {
        val manager = applicationContext.getSystemService(android.content.Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        val channel = android.app.NotificationChannel(
            "disketarr_widget",
            "Widget actions",
            android.app.NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
        val notification = android.app.Notification.Builder(applicationContext, "disketarr_widget")
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle("Disketarr")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}

/** A `season`/`episode` row is tracked against its parent `tv` endpoint. */
private fun widgetMediaType(mediaType: String): String = when (mediaType.lowercase()) {
    "season", "episode", "anime" -> "tv"
    else -> mediaType
}

/**
 * Tracks the season in the library the row came from, when it is not tracked
 * there yet.
 *
 * Floppy files an episode watch in the library that already tracks the season.
 * When no library tracks it, Floppy creates it in the TV Seasons library -
 * together with a copy of the show, which then shows up in the Shows tab.
 */
private suspend fun ensureSeasonTracked(
    service: DisketarrApiService,
    source: String,
    mediaId: String,
    season: Int,
    library: String,
) {
    // Only the Anime library needs this. For TV, Floppy's TV Seasons library
    // is where a season-level watch belongs anyway.
    if (library != LibraryType.ANIME) return

    val tracked = runCatching {
        service.listSeasonsRaw(
            mediaType = "tv",
            source = source,
            mediaId = mediaId,
            libraryMediaType = LibraryType.apiParam(library),
            limit = 100,
        ).asSeasonSummaries()
            .firstOrNull { it.seasonNumber == season }
            ?.libraryMediaType
            ?.equals(LibraryType.ANIME, ignoreCase = true) == true
    }.getOrDefault(false)
    if (tracked) return

    runCatching {
        service.trackMedia(
            mediaType = "season",
            request = buildTrackRequest(
                mediaType = "season",
                source = source,
                mediaId = mediaId,
                seasonNumber = season,
                status = MediaStatus.IN_PROGRESS,
                progress = 0.0,
                libraryMediaType = LibraryType.ANIME,
            ),
        )
    }
}
