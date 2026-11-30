package io.github.catadoxy.disketarr.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.catadoxy.disketarr.MainActivity
import io.github.catadoxy.disketarr.data.model.LibraryType

/**
 * Handles taps coming from the widget's collection.
 *
 * The rows share a single [android.app.PendingIntent] template; each row's
 * fill-in intent carries [EXTRA_ACTION] plus the media identity, and this
 * receiver dispatches on the action:
 *  - [ACTION_OPEN] opens the show in the app;
 *  - [ACTION_MARK_WATCHED] queues [MarkWatchedWorker] to mark the episode watched.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Immediate feedback: the toast is suppressed on some devices, so vibrate.
        val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }
        vibrator?.vibrate(
            android.os.VibrationEffect.createOneShot(100, android.os.VibrationEffect.DEFAULT_AMPLITUDE),
        )
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_OPEN -> openDetails(context, intent)
            ACTION_MARK_WATCHED -> {
                val appWidgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, -1)
                // No point hiding the row or queueing a write that cannot run:
                // tell the user the tap did nothing and leave the row in place.
                if (!hasNetwork(context)) {
                    if (appWidgetId != -1) {
                        ShowWidgetUpdater.update(
                            context,
                            appWidgetId,
                            "No network connection",
                        )
                    }
                    return
                }
                // Register the optimistic watch before repainting, so the
                // row can show its pending state straight away.
                val pendingKey = markWatched(context, intent)
                if (pendingKey != null && appWidgetId != -1) {
                    // The row itself shows "Marking watched..."; no bottom copy.
                    ShowWidgetUpdater.update(context, appWidgetId)
                }
            }
        }
    }

    /**
     * True when Android has an active default network.
     *
     * Deliberately does not require NET_CAPABILITY_VALIDATED: Floppy can live
     * on a LAN with no internet access, and that is still a network the app can
     * reach.
     */
    private fun hasNetwork(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return manager.activeNetwork != null
    }

    private fun openDetails(context: Context, intent: Intent) {
        val source = intent.getStringExtra(EXTRA_SOURCE)?.takeIf { it.isNotBlank() } ?: return
        val mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE)?.takeIf { it.isNotBlank() } ?: return
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID)?.takeIf { it.isNotBlank() } ?: return
        val library = intent.getStringExtra(EXTRA_LIBRARY)?.takeIf { LibraryType.isSupported(it) }

        val launch = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            val base = "disketarr://details/$source/$mediaType/$mediaId"
            data = Uri.parse(if (library == null) base else "$base?library=$library")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { context.startActivity(launch) }
    }

    /**
     * Queues the API write and returns the key registered as pending.
     *
     * The widget update that follows uses that key to hide the row at once;
     * the worker removes it when the API has answered, successful or not.
     */
    private fun markWatched(context: Context, intent: Intent): String? {
        val source = intent.getStringExtra(EXTRA_SOURCE)?.takeIf { it.isNotBlank() } ?: return null
        val mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE)?.takeIf { it.isNotBlank() } ?: return null
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID)?.takeIf { it.isNotBlank() } ?: return null
        val library = widgetLibrary(intent.getStringExtra(EXTRA_LIBRARY))
        val season = intent.getIntExtra(EXTRA_SEASON, -1)
        val episode = intent.getIntExtra(EXTRA_EPISODE, -1)
        if (season < 0 || episode < 0) return null

        val pendingKey = widgetWatchKey(source, mediaId, library, season, episode)
        WidgetPendingWatches.add(context, pendingKey)

        val request = OneTimeWorkRequestBuilder<MarkWatchedWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(
                workDataOf(
                    EXTRA_SOURCE to source,
                    EXTRA_MEDIA_TYPE to mediaType,
                    EXTRA_MEDIA_ID to mediaId,
                    EXTRA_LIBRARY to library,
                    EXTRA_SEASON to season,
                    EXTRA_EPISODE to episode,
                    EXTRA_PENDING_KEY to pendingKey,
                ),
            )
            .build()
        // A double tap must not send the same watch twice. KEEP leaves the
        // already-running job alone and starts a fresh one after it finishes.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mark_watched_$pendingKey",
            ExistingWorkPolicy.KEEP,
            request,
        )
        return pendingKey
    }

    companion object {
        const val EXTRA_ACTION = "widget_action"
        const val ACTION_OPEN = "open"
        const val ACTION_MARK_WATCHED = "mark_watched"

        const val EXTRA_SOURCE = "source"
        const val EXTRA_MEDIA_TYPE = "media_type"
        const val EXTRA_MEDIA_ID = "media_id"
        /** The Floppy library the title lives in ("tv", "anime", ...). */
        const val EXTRA_LIBRARY = "library"
        const val EXTRA_SEASON = "season"
        const val EXTRA_EPISODE = "episode"
        const val EXTRA_APPWIDGET_ID = "appwidget_id"
        /** Key registered with [WidgetPendingWatches] for this tap. */
        const val EXTRA_PENDING_KEY = "pending_key"
    }
}
