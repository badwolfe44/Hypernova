package com.supernova.launcher.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.IconPackCoverage
import com.supernova.launcher.data.IconThread
import com.supernova.launcher.data.LaunchableApp
import kotlinx.coroutines.CoroutineScope

// Icons > Pack coverage (#83): the apps the applied icon pack has no icon
// for. Tapping one opens that pack's icon grid for it, as Edit's picker
// does, and the pick is saved as the app's own icon, the same edit Edit
// saves - so a close alternative from the pack stands in for the missing one.
object PackCoverageList {

    fun show(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        packPackage: String,
        coverage: IconPackCoverage.Result
    ) {
        val missing = coverage.missing
        if (missing.isEmpty()) {
            Toast.makeText(context, R.string.icon_pack_missing_none, Toast.LENGTH_SHORT).show()
            return
        }
        val packLabel = viewModel.appCatalog().iconPackLabel(packPackage)
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.icon_pack_missing_title, packLabel))
            .setAdapter(Rows(context, viewModel, coverage)) { _, which ->
                pickFor(context, scope, viewModel, packPackage, missing[which], coverage.copiesOf(missing[which]))
            }
            .setNegativeButton(R.string.ok, null)
            .showTracked()
    }

    private fun pickFor(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        packPackage: String,
        app: LaunchableApp,
        copies: List<LaunchableApp>
    ) {
        IconPickerSheet.showPack(context, scope, viewModel, packPackage, app) { pack, name ->
            if (pack == null || name == null) return@showPack
            // As Edit saves a pack icon: it replaces any photo. Saved for
            // every profile's copy the row stands for, not just this one.
            copies.forEach { copy ->
                viewModel.setAppOverride(copy) {
                    it.copy(iconPackPackage = pack, iconDrawableName = name, iconBase64 = null)
                }
            }
            Toast.makeText(context, context.getString(R.string.icon_pack_missing_saved, app.label), Toast.LENGTH_SHORT)
                .show()
        }
    }

    private class Rows(
        private val context: Context,
        private val viewModel: LauncherViewModel,
        private val coverage: IconPackCoverage.Result
    ) : BaseAdapter() {
        private val apps = coverage.missing

        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: LayoutInflater.from(context).inflate(R.layout.row_pack_missing, parent, false)
            val app = apps[position]
            bindIcon(row.findViewById(R.id.missingIcon), app)
            row.findViewById<TextView>(R.id.missingLabel).text = app.label
            // An icon picked in Edit, from any pack or a photo, already
            // stands in for the missing one - on every profile's copy.
            val own = coverage.copiesOf(app).all { copy ->
                viewModel.overrideFor(copy).let { it.iconDrawableName != null || it.iconBase64 != null }
            }
            row.findViewById<View>(R.id.missingNote).visibility = if (own) View.VISIBLE else View.GONE
            return row
        }

        // As the drawer binds (AppDrawerAdapter.bindIcon): a cached icon at
        // once, a missing one rendered on the icon thread, never here.
        private fun bindIcon(view: ImageView, app: LaunchableApp) {
            val catalog = viewModel.appCatalog()
            val key = "${app.userSerial}/${app.packageName}/${app.className}"
            val cached = catalog.cachedIcon(app)
            view.setTag(R.id.tag_icon_app, key)
            if (cached != null) {
                view.setImageDrawable(cached)
                return
            }
            view.setImageDrawable(null)
            IconThread.render(catalog, app) { icon ->
                if (view.getTag(R.id.tag_icon_app) == key) view.setImageDrawable(catalog.cachedIcon(app) ?: icon)
            }
        }
    }
}
