package com.hypernova.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.PinItemRequest
import android.os.Bundle
import android.os.UserManager
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.hypernova.launcher.widget.HypernovaWidgetHost
import com.hypernova.launcher.data.WorkspaceGeometry
import com.hypernova.launcher.widget.WidgetSizing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.ui.theme.AccentColor

// Handles "add to home screen" requests from other apps. The system routes
// these here only while Hypernova is the default launcher.
class PinRequestActivity : AppCompatActivity() {

    private val repository get() = appGraph.repository
    private val preferences get() = appGraph.preferences
    // The launcher's own host: a widget id allocated under any other would
    // never receive its updates in the launcher.
    private val widgetHost by lazy { AppWidgetHost(applicationContext, HypernovaWidgetHost.HOST_ID) }

    // A widget waiting on the system's bind dialog, and the spans it will
    // take. Kept across a recreate: the dialog's answer can come back to a
    // new instance of this screen.
    private var pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingSpanX = 2
    private var pendingSpanY = 2
    // This instance opened the bind dialog and its answer has not come. A
    // new instance starts without one: the answer reaches it before onResume.
    private var answerOut = false

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        answerOut = false
        val widgetId = pendingWidgetId
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        val request = pinRequest()
        val info = request?.let { runCatching { it.getAppWidgetProviderInfo(this) }.getOrNull() }
        if (result.resultCode == RESULT_OK && request != null && info != null &&
            widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        ) {
            acceptWidget(request, info, widgetId, pendingSpanX, pendingSpanY)
        } else {
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteAppWidgetId(widgetId)
            finish()
        }
    }

    // The request travels in another app's intent: anything about it may
    // throw (a malformed parcel), which is read as no request at all.
    private fun pinRequest(): PinItemRequest? =
        runCatching { getSystemService(LauncherApps::class.java)?.getPinItemRequest(intent) }.getOrNull()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Guest mode (#133) keeps the desktop locked: another app's Add to
        // Home screen waits for it to end. A widget id held from a bind
        // dialog answered before guest mode began is let go.
        if (com.hypernova.launcher.data.GuestModeStore.get(this).state.value.active) {
            val held = savedInstanceState?.getInt(KEY_PENDING_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
            if (held != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteAppWidgetId(held)
            say(getString(R.string.guest_mode_pin_blocked))
            finish()
            return
        }
        // The accent overlay is what sets colorAccent, which the dialog's
        // colours resolve through: without it MaterialAlertDialogBuilder
        // found no theme colours and this screen crashed on open.
        val prefs = runBlocking { preferences.flow.first() }
        ThemeEngine.applyAccent(this, prefs.accentColor)
        com.hypernova.launcher.ui.theme.PureBlack.applyTo(this, prefs)

        if (savedInstanceState != null) {
            pendingWidgetId = savedInstanceState.getInt(KEY_PENDING_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            pendingSpanX = savedInstanceState.getInt(KEY_SPAN_X, 2)
            pendingSpanY = savedInstanceState.getInt(KEY_SPAN_Y, 2)
            // The bind dialog's answer is on its way to bindLauncher.
            if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) return
        }

        val request = pinRequest()
        if (request == null || !runCatching { request.isValid }.getOrDefault(false)) {
            finish()
            return
        }

        when (runCatching { request.requestType }.getOrNull()) {
            PinItemRequest.REQUEST_TYPE_SHORTCUT -> confirmShortcut(request)
            PinItemRequest.REQUEST_TYPE_APPWIDGET -> confirmWidget(request)
            else -> finish()
        }
    }

    private fun confirmShortcut(request: PinItemRequest) {
        val shortcut = runCatching { request.shortcutInfo }.getOrNull()
        if (shortcut == null) {
            finish()
            return
        }
        val label = shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.`package`

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.pin_shortcut_title, label))
            .setPositiveButton(R.string.add_to_home) { _, _ ->
                if (runCatching { request.accept() }.getOrDefault(false)) {
                    // The shortcut's own picture (a contact's photo, say), as
                    // the create-shortcut path keeps it; without it the icon
                    // fell back to the app's.
                    val icon = runCatching {
                        getSystemService(LauncherApps::class.java)
                            ?.getShortcutIconDrawable(shortcut, resources.displayMetrics.densityDpi)
                    }.getOrNull()
                    val icon64 = icon?.let { com.hypernova.launcher.data.GalleryIconCodec.encode(it) }
                    // The request is accepted already: the item is written
                    // even if this screen goes meanwhile, or the shortcut is
                    // pinned to the launcher with no icon (B138).
                    lifecycleScope.launch {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            val placement = findPlacement(spanX = 1, spanY = 1)
                            repository.addShortcutToWorkspace(
                                app = com.hypernova.launcher.data.LaunchableApp(
                                    packageName = shortcut.`package`,
                                    className = shortcut.activity?.className.orEmpty(),
                                    label = label.toString(),
                                    // A work app's shortcut opens in the work
                                    // profile; saved as personal it failed to.
                                    userSerial = getSystemService(UserManager::class.java)
                                        ?.getSerialNumberForUser(shortcut.userHandle) ?: 0L
                                ),
                                shortcutId = shortcut.id,
                                label = label.toString(),
                                page = placement.page,
                                cellX = placement.cellX,
                                cellY = placement.cellY,
                                cols = placement.cols,
                                rows = placement.rows,
                                iconBase64 = icon64,
                                // The cell is free by the items' real positions. A
                                // merge goes by stored cells, stale on a free-form
                                // icon, and folded the new icon into a folder.
                                mergeFolders = false
                            )
                            say(getString(R.string.added_to_page, placement.page + 1))
                            finish()
                        }
                    }
                } else {
                    say(getString(R.string.shortcut_unusable))
                    finish()
                }
            }
            .setNegativeButton(R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun confirmWidget(request: PinItemRequest) {
        val info = runCatching { request.getAppWidgetProviderInfo(this) }.getOrNull()
        if (info == null) {
            finish()
            return
        }
        val label = info.loadLabel(packageManager).orEmpty().ifBlank { getString(R.string.widget) }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.pin_widget_title, label))
            .setPositiveButton(R.string.add_to_home) { _, _ -> lifecycleScope.launch { bindWidget(request, info) } }
            .setNegativeButton(R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    // Bind, then accept. Accepting only hands the id back to the app that
    // asked; the widget is only live once bound to its provider, and a
    // pinned widget used to stay an empty placeholder for good. Binding
    // needs the user's say-so once per launcher, through the system's
    // dialog, unless it was given before.
    private suspend fun bindWidget(request: PinItemRequest, info: AppWidgetProviderInfo) {
        val prefs = preferences.flow.first()
        val (cellWidth, cellHeight) = estimatedCellSizePx(prefs.gridCols, prefs.gridRows, prefs.desktopPaddingH, prefs.desktopPaddingV)
        val (spanX, spanY) = WidgetSizing.defaultSpans(this, info, cellWidth, cellHeight, prefs.gridCols, prefs.gridRows)
        val widgetId = widgetHost.allocateAppWidgetId()
        val options = WidgetSizing.initialBindOptions(spanX, spanY, cellWidth, cellHeight, resources.displayMetrics.density)
        val bound = runCatching {
            AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(widgetId, info.profile, info.provider, options)
        }.getOrDefault(false)
        if (bound) {
            acceptWidget(request, info, widgetId, spanX, spanY)
            return
        }
        pendingWidgetId = widgetId
        pendingSpanX = spanX
        pendingSpanY = spanY
        val launched = runCatching {
            bindLauncher.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                }
            )
        }.isSuccess
        if (launched) answerOut = true
        if (!launched) {
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetHost.deleteAppWidgetId(widgetId)
            say(getString(R.string.widget_bind_failed))
            finish()
        }
    }

    private fun acceptWidget(request: PinItemRequest, info: AppWidgetProviderInfo, widgetId: Int, spanX: Int, spanY: Int) {
        val extras = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId) }
        if (!runCatching { request.isValid }.getOrDefault(false) || !runLogged("accept pin request") { request.accept(extras) }.getOrDefault(false)) {
            widgetHost.deleteAppWidgetId(widgetId)
            say(getString(R.string.widget_bind_failed))
            finish()
            return
        }
        val label = info.loadLabel(packageManager).orEmpty().ifBlank { getString(R.string.widget) }
        val userManager = getSystemService(android.os.UserManager::class.java)
        val serial = info.profile?.let { userManager?.getSerialNumberForUser(it) } ?: 0L
        // Accepted: written even if this screen goes meanwhile (B138).
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val placement = findPlacement(spanX, spanY)
                repository.addWidget(
                    page = placement.page,
                    cellX = placement.cellX,
                    cellY = placement.cellY,
                    cols = placement.cols,
                    rows = placement.rows,
                    appWidgetId = widgetId,
                    provider = info.provider?.flattenToString().orEmpty(),
                    label = label,
                    spanX = spanX,
                    spanY = spanY,
                    userSerial = serial
                )
                say(getString(R.string.added_to_page, placement.page + 1))
                finish()
            }
        }
    }

    // Where the item went, or why nothing did, as the launcher's own adds
    // say it; the app context, as this screen is finishing.
    private fun say(text: String) {
        android.widget.Toast.makeText(applicationContext, text, android.widget.Toast.LENGTH_SHORT).show()
    }

    // This screen has no workspace to measure, so a cell is estimated from
    // the window: the grid across the width, and down the part of the
    // height the pages get (the status bar, dock and search bar take the
    // rest). Only the choice of spans rests on it.
    private fun estimatedCellSizePx(cols: Int, rows: Int, paddingHDp: Int, paddingVDp: Int): Pair<Int, Int> {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels - 2 * paddingHDp * metrics.density
        val height = metrics.heightPixels * PAGE_HEIGHT_SHARE - 2 * paddingVDp * metrics.density
        return (width / cols.coerceAtLeast(1)).toInt().coerceAtLeast(1) to
            (height / rows.coerceAtLeast(1)).toInt().coerceAtLeast(1)
    }

    // Back holding a widget id with the bind dialog's answer lost (a process
    // death under it): the id is released and, while the asking app's
    // request still stands, its "Add to Home" question is asked again, so the
    // add is finished or dropped instead of this screen waiting on nothing
    // with the id allocated (#107).
    override fun onResume() {
        super.onResume()
        // Posted: recreated behind the see-through bind dialog, this screen
        // is resumed and paused at once with the answer still to come.
        window.decorView.post {
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) finishCutShortBind()
        }
    }

    private fun finishCutShortBind() {
        val held = pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        if (!com.hypernova.launcher.ui.InterruptedAdd.cutShort(held, answerOut, placing = false, prompting = false)) return
        widgetHost.deleteAppWidgetId(pendingWidgetId)
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        val request = pinRequest()?.takeIf {
            runCatching { it.isValid && it.requestType == PinItemRequest.REQUEST_TYPE_APPWIDGET }.getOrDefault(false)
        }
        if (request != null) confirmWidget(request) else finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_PENDING_ID, pendingWidgetId)
        outState.putInt(KEY_SPAN_X, pendingSpanX)
        outState.putInt(KEY_SPAN_Y, pendingSpanY)
    }

    private data class Placement(val page: Int, val cellX: Int, val cellY: Int, val cols: Int, val rows: Int)

    // Span-aware free area, searching the default page first and then the
    // rest; the repository relocates again as a backstop if things moved.
    // With every page full a new page takes it: the request is already
    // accepted, and the repository drops an item that has no room.
    private suspend fun findPlacement(spanX: Int, spanY: Int): Placement {
        val model = repository.modelFlow.first()
        val prefs = preferences.flow.first()
        val defaultPage = model.defaultPage.coerceIn(0, (model.pageCount - 1).coerceAtLeast(0))
        val pages = listOf(defaultPage) + (0 until model.pageCount).filterNot { it == defaultPage }

        for (page in pages) {
            val cell = WorkspaceGeometry.findFreeCell(model, page, spanX, spanY, prefs.gridCols, prefs.gridRows)
            if (cell != null) {
                return Placement(page, cell.first, cell.second, prefs.gridCols, prefs.gridRows)
            }
        }
        repository.addPage()
        val newPage = (repository.modelFlow.first().pageCount - 1).coerceAtLeast(0)
        return Placement(newPage, 0, 0, prefs.gridCols, prefs.gridRows)
    }

    private companion object {
        const val KEY_PENDING_ID = "pending_widget_id"
        const val KEY_SPAN_X = "pending_span_x"
        const val KEY_SPAN_Y = "pending_span_y"
        const val PAGE_HEIGHT_SHARE = 0.72f
    }
}
