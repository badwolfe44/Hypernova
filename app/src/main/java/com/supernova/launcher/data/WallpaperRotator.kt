package com.supernova.launcher.data

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

// Runs Rotate wallpaper (WallpaperRotation). As for Scheduled export nothing
// wakes the phone for it and no permission is asked: the launcher asks
// whether a new picture is owed each time it comes to the front (runIfDue),
// and, while a rotation is on, as the screen goes off, through a receiver
// registered while the launcher runs (a screen-off broadcast needs no
// permission, and only a running app can hear it). Each time the screen
// turns on sets the next picture then, so it is in place before the screen
// is back, and the hourly and daily ones catch up there too.
//
// The folder is reached only through the grant the system's folder picker
// gave, kept with takePersistableUriPermission; setting the wallpaper uses
// the SET_WALLPAPER permission Image from files already has.
class WallpaperRotator(private val context: Context) {

    // The app's own scope: a change runs to the end when the screen that
    // asked for it goes.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    val flow: Flow<WallpaperRotation> = context.supernovaStore.data.map(WallpaperRotation::read)
        .distinctUntilChanged()
        .onEach { latest = it }

    // The state as last read, for the settings rows, which read synchronously.
    @Volatile
    var latest: WallpaperRotation = WallpaperRotation()
        private set

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) runIfDue(screenOff = true)
        }
    }
    private var listening = false

    init {
        // Listens for the screen going off while a rotation is on, and only
        // then; this also keeps `latest` current.
        scope.launch {
            flow.map { it.active }.distinctUntilChanged().collect { on ->
                withContext(Dispatchers.Main) { listen(on) }
            }
        }
    }

    private fun listen(on: Boolean) {
        if (on == listening) return
        runLogged("watch the screen for wallpaper rotation") {
            if (on) {
                ContextCompat.registerReceiver(
                    context, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } else {
                context.unregisterReceiver(screenOff)
            }
            listening = on
        }
    }

    // From the launcher's onResume, and as the screen goes off: a new
    // picture if one is owed, else nothing.
    fun runIfDue(screenOff: Boolean = false) {
        scope.launch {
            val state = flow.first()
            if (state.isDue(System.currentTimeMillis(), screenOff)) change(state)
        }
    }

    // Settings' Next wallpaper now: whatever the schedule says.
    fun runNow() {
        scope.launch {
            val state = flow.first()
            if (state.folder.isNotEmpty()) change(state)
        }
    }

    // One at a time: a second ask while one runs (a return to the home
    // screen as the screen goes off) finds the first's result.
    private suspend fun change(state: WallpaperRotation) {
        if (!running.tryLock()) return
        try {
            val now = System.currentTimeMillis()
            var set = ""
            // A folder gone or empty is said under the row, not noted in the
            // crash log: it would be again at every hourly retry.
            val failure = try {
                set = setNext(state)
                null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (expected: Expected) {
                expected
            } catch (other: Exception) {
                com.supernova.launcher.Diagnostics.caught("rotate wallpaper", other)
                other
            }
            val outcome = when (failure) {
                null -> RotationOutcome.OK
                is FolderGone -> RotationOutcome.FOLDER_GONE
                is NoImages -> RotationOutcome.NO_IMAGES
                else -> RotationOutcome.FAILED
            }
            val message = failure?.takeIf { outcome == RotationOutcome.FAILED }
                ?.let { it.message ?: it.javaClass.simpleName }.orEmpty()
            context.supernovaStore.edit {
                // A folder changed while this one was being read keeps its
                // fresh start.
                if (it[WallpaperRotation.Keys.folder] == state.folder) {
                    WallpaperRotation.writeOutcome(it, now, outcome, set, message)
                }
            }
        } finally {
            running.unlock()
        }
    }

    private open class Expected(message: String, cause: Throwable? = null) : Exception(message, cause)
    private class FolderGone(cause: Throwable? = null) : Expected("folder no longer available", cause)
    private class NoImages : Expected("no picture could be opened")

    // Sets the next picture that opens and gives its name. A file that
    // can't be read as a picture is passed over for the next.
    private fun setNext(state: WallpaperRotation): String {
        val tree = state.folder.toUri()
        val resolver = context.contentResolver
        val granted = resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }
        if (!granted) throw FolderGone()
        val files = try {
            list(tree)
        } catch (failure: Exception) {
            throw FolderGone(failure)
        }
        val ids = files.associate { it.name to it.id }
        val manager = WallpaperManager.getInstance(context)
        check(manager.isSetWallpaperAllowed) { "setting the wallpaper is not allowed" }
        val (width, height) = screenSize()
        val tries = WallpaperRotation.candidates(files.map { it.name }, state.order, state.lastFile)
            .take(WallpaperRotation.MAX_TRIES)
        for (name in tries) {
            val id = ids[name] ?: continue
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            val bitmap = try {
                decode(uri, width, height)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (unreadable: Exception) {
                continue
            } catch (tooLarge: OutOfMemoryError) {
                continue
            }
            try {
                manager.setBitmap(bitmap, null, true, flags(state.target))
            } finally {
                bitmap.recycle()
            }
            return name
        }
        throw NoImages()
    }

    private fun flags(target: RotationTarget): Int = when (target) {
        RotationTarget.HOME -> WallpaperManager.FLAG_SYSTEM
        RotationTarget.LOCK -> WallpaperManager.FLAG_LOCK
        RotationTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    // The folder's pictures (not its folders), by name and the provider's id.
    private fun list(tree: Uri): List<FolderImage> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val cursor = context.contentResolver.query(children, columns, null, null, null) ?: throw FolderGone()
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val id = it.getString(0) ?: continue
                    val name = it.getString(1) ?: continue
                    if (WallpaperRotation.isImage(name, it.getString(2))) add(FolderImage(name, id))
                }
            }
        }
    }

    private class FolderImage(val name: String, val id: String)

    // The picture decoded no larger than it needs to be to cover the
    // screen, its middle cut to the screen's shape and scaled to its size.
    private fun decode(uri: Uri, width: Int, height: Int): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(WallpaperRotation.sampleSize(info.size.width, info.size.height, width, height))
        }
        val crop = WallpaperRotation.coverCrop(decoded.width, decoded.height, width, height)
        val scale = width.toFloat() / crop.width
        val matrix = Matrix().apply { setScale(scale, scale) }
        val framed = Bitmap.createBitmap(decoded, crop.left, crop.top, crop.width, crop.height, matrix, true)
        if (framed !== decoded) decoded.recycle()
        return framed
    }

    // The screen's full size, upright on a phone, whichever way it is held
    // now; as it is held on a tablet.
    private fun screenSize(): Pair<Int, Int> {
        val windows = context.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windows.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            windows.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
        val tablet = context.resources.configuration.smallestScreenWidthDp >= TABLET_DP
        return if (tablet) w to h else min(w, h) to max(w, h)
    }

    // The folder the picker gave: its read grant kept across restarts, the
    // one for the folder it replaces let go (unless Scheduled export writes
    // to that folder too), and its name for the row. Off the main thread, as
    // Scheduled export's (E8).
    suspend fun setFolder(tree: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val name = runLogged("name the wallpaper folder") { folderName(tree) }.getOrNull().orEmpty()
        val values = context.supernovaStore.data.first()
        val previous = WallpaperRotation.read(values).folder
        context.supernovaStore.edit { WallpaperRotation.writeFolder(it, tree.toString(), name) }
        if (previous.isNotEmpty() && previous != tree.toString() && previous != ScheduledExport.read(values).folder) {
            runLogged("release the old wallpaper folder") {
                resolver.releasePersistableUriPermission(previous.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        context.supernovaStore.edit { WallpaperRotation.writeEnabled(it, on) }
    }

    suspend fun setFrequency(value: RotationFrequency) {
        context.supernovaStore.edit { WallpaperRotation.writeFrequency(it, value) }
    }

    suspend fun setOrder(value: RotationOrder) {
        context.supernovaStore.edit { WallpaperRotation.writeOrder(it, value) }
    }

    suspend fun setTarget(value: RotationTarget) {
        context.supernovaStore.edit { WallpaperRotation.writeTarget(it, value) }
    }

    private fun folderName(tree: Uri): String? {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return context.contentResolver.query(
            doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val TABLET_DP = 600
    }
}
