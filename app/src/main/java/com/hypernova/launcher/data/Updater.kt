package com.hypernova.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.datastore.preferences.core.edit
import com.hypernova.launcher.notification.UpdateNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

// Runs Settings > About > Check for updates (UpdateCheck). As with Scheduled
// export, nothing wakes the phone for it: the launcher asks whether a check
// is owed each time it comes to the front (runIfDue), and only while the
// user has turned checks on. Check now in About asks at once, on or off.
//
// The only network use in Hypernova. It reaches GitHub alone (api.github.com
// for the release, then GitHub's download servers for the APK), over HTTPS,
// following no redirect to anywhere else, and sends nothing but the request.
// A downloaded APK is installed only if it is this app, a newer version,
// and signed with the same key as the copy installed; Android's installer
// then asks the user and checks the signature again.
class Updater(private val context: Context) {

    // The app's own scope: a check or download runs to the end when the
    // screen that asked for it goes.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checking = Mutex()

    val flow: Flow<UpdateCheck> = context.hypernovaStore.data.map(UpdateCheck::read)
        .distinctUntilChanged()
        .onEach { latest = it }

    // The state as last read, for the settings rows, which read synchronously.
    @Volatile
    var latest: UpdateCheck = UpdateCheck()
        private set

    private val _busy = MutableStateFlow(false)

    // True while a check is under way, for the status row.
    val busy: StateFlow<Boolean> = _busy

    // Only the release build is offered updates: a release can't install
    // over the debug build, whose package is another.
    val offered: Boolean get() = context.packageName == UpdateRelease.RELEASE_PACKAGE

    // The state as last read, with an update found before set aside once
    // the version installed has caught up with it (the update installed
    // since): that check's answer is then "up to date".
    fun current(state: UpdateCheck = latest): UpdateCheck {
        val found = state.available ?: return state
        if (UpdateRelease.isNewer(found.version, installedVersion())) return state
        return state.copy(available = null, outcome = UpdateOutcome.UP_TO_DATE)
    }

    // From the launcher's onResume: a check if one is owed, else nothing.
    fun runIfDue() {
        if (!offered) return
        scope.launch {
            val state = flow.first()
            if (state.isDue(System.currentTimeMillis())) {
                check(notify = true)
            } else if (state.available != null && current(state).available == null) {
                // Updated since the last check: the APK it downloaded is spent.
                clearDownloads()
            }
        }
    }

    // Check now: whatever the switch says. `done` runs on the main thread
    // with the state the check left.
    fun checkNow(done: (UpdateCheck) -> Unit = {}) {
        if (!offered) return
        scope.launch {
            check(notify = false)
            val state = flow.first()
            withContext(Dispatchers.Main) { done(state) }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        context.hypernovaStore.edit { UpdateCheck.writeEnabled(it, on) }
    }

    private suspend fun check(notify: Boolean) {
        if (!checking.tryLock()) return
        _busy.value = true
        try {
            val now = System.currentTimeMillis()
            val installed = installedVersion()
            val result = runCatching {
                val body = fetchText(UpdateRelease.LATEST_URL)
                UpdateRelease.parse(body) ?: throw IOException("no APK in the latest release")
            }
            val update = result.getOrNull()?.takeIf { UpdateRelease.isNewer(it.version, installed) }
            val outcome = when {
                result.isFailure -> UpdateOutcome.FAILED
                update != null -> UpdateOutcome.AVAILABLE
                else -> UpdateOutcome.UP_TO_DATE
            }
            val error = result.exceptionOrNull()?.let(::describe).orEmpty()
            if (outcome == UpdateOutcome.UP_TO_DATE) clearDownloads()
            var notifyFor: AvailableUpdate? = null
            context.hypernovaStore.edit { prefs ->
                UpdateCheck.writeResult(prefs, now, outcome, update, error)
                // Each release is told about once, by the daily check only:
                // a check the user asked for shows its answer in Settings.
                if (notify && update != null && prefs[UpdateCheck.Keys.notifiedVersion] != update.version) {
                    UpdateCheck.writeNotified(prefs, update.version)
                    notifyFor = update
                }
            }
            notifyFor?.let { found ->
                com.hypernova.launcher.runLogged("post update notification") { UpdateNotification.post(context, found) }
            }
        } finally {
            _busy.value = false
            checking.unlock()
        }
    }

    // The APK downloaded and checked, ready for install(). `progress` gets
    // the bytes so far and the total (0 when unknown), on this thread.
    @Throws(IOException::class)
    fun download(update: AvailableUpdate, progress: (Long, Long) -> Unit = { _, _ -> }): File {
        val dir = File(context.cacheDir, DOWNLOADS).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "download.part")
        val target = File(dir, "Hypernova-${update.version.filter { it.isLetterOrDigit() || it == '.' }}.apk")
        val connection = open(update.apkUrl)
        try {
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.apkSize
            if (total > MAX_APK_BYTES) throw IOException(TOO_BIG)
            val copied = connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    copyLimited(input, output, MAX_APK_BYTES, TOO_BIG) { progress(it, total) }
                }
            }
            if (total > 0 && copied != total) throw IOException("the download was cut short")
        } catch (failure: IOException) {
            part.delete()
            throw failure
        } finally {
            connection.disconnect()
        }
        if (!part.renameTo(target)) {
            part.delete()
            throw IOException("couldn't keep the download")
        }
        verify(target)?.let { problem ->
            target.delete()
            throw UpdateRejected(problem)
        }
        return target
    }

    // Android's installer for the checked APK: it shows what is being
    // updated, asks the user, and refuses a different signature itself.
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        @Suppress("DEPRECATION")
        return Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    // Why a downloaded file mustn't be installed, or null when it may.
    private fun verify(apk: File): UpdateProblem? {
        val pm = context.packageManager
        val archive = archiveInfo(pm, apk) ?: return UpdateProblem.NOT_AN_APP
        if (archive.packageName != context.packageName) return UpdateProblem.WRONG_APP
        val installed = runCatching {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }.getOrNull() ?: return UpdateProblem.WRONG_SIGNATURE
        if (PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)) {
            return UpdateProblem.NOT_NEWER
        }
        val ours = signers(installed, history = false)
        val theirs = signers(archive, history = true)
        if (ours.isEmpty() || theirs.isEmpty() || !theirs.containsAll(ours)) return UpdateProblem.WRONG_SIGNATURE
        return null
    }

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, apk: File): PackageInfo? {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        return runCatching { pm.getPackageArchiveInfo(apk.path, flags) }.getOrNull()
    }

    // The certificates a package is signed with. For the download, its past
    // ones count too (a key rotated since keeps the installed copy's in its
    // history); the installed copy must match by the current ones.
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo, history: Boolean): Set<Signature> {
        val signing = info.signingInfo
        val found = when {
            signing == null -> info.signatures?.toList()
            signing.hasMultipleSigners() -> signing.apkContentsSigners?.toList()
            history -> signing.signingCertificateHistory?.toList()
            else -> signing.apkContentsSigners?.toList()
        }
        return found.orEmpty().toSet()
    }

    // A downloaded APK left from an update now installed, or one given up.
    fun clearDownloads() {
        File(context.cacheDir, DOWNLOADS).listFiles()?.forEach { it.delete() }
    }

    fun installedVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private fun fetchText(url: String): String {
        val connection = open(url, json = true)
        try {
            val out = java.io.ByteArrayOutputStream()
            connection.inputStream.use { copyLimited(it, out, MAX_JSON_BYTES, "GitHub's answer is too long") }
            return String(out.toByteArray(), Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    // `input` into `output` a chunk at a time, failing once past `limit`
    // bytes; the running count goes to `progress`. The bytes copied.
    private fun copyLimited(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        limit: Long,
        tooBig: String,
        progress: (Long) -> Unit = {}
    ): Long {
        val buffer = ByteArray(BUFFER)
        var copied = 0L
        var read = input.read(buffer)
        while (read >= 0) {
            copied += read
            if (copied > limit) throw IOException(tooBig)
            output.write(buffer, 0, read)
            progress(copied)
            read = input.read(buffer)
        }
        return copied
    }

    // An HTTPS connection with a 200 answer, following GitHub's redirects
    // by hand so that each hop is checked against the allowed hosts.
    private fun open(start: String, json: Boolean = false): HttpURLConnection {
        var url = start
        repeat(MAX_REDIRECTS) {
            if (!UpdateRelease.isAllowedHost(url)) throw IOException("refused to connect outside GitHub")
            val connection = URL(url).openConnection() as HttpsURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.useCaches = false
            // GitHub's API asks every caller to name itself. Nothing else
            // about the phone is sent.
            connection.setRequestProperty("User-Agent", "Hypernova-updater")
            if (json) connection.setRequestProperty("Accept", "application/vnd.github+json")
            val code = connection.responseCode
            when {
                code == HttpURLConnection.HTTP_OK -> return connection
                code in REDIRECTS -> {
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (location.isNullOrEmpty()) throw IOException("GitHub answered $code")
                    url = URL(URL(url), location).toString()
                }
                else -> {
                    connection.disconnect()
                    throw IOException(
                        when (code) {
                            HttpURLConnection.HTTP_NOT_FOUND -> "no release found"
                            HttpURLConnection.HTTP_FORBIDDEN, HTTP_TOO_MANY_REQUESTS ->
                                "GitHub asked to wait; try again later"
                            else -> "GitHub answered $code"
                        }
                    )
                }
            }
        }
        throw IOException("too many redirects")
    }

    private fun describe(failure: Throwable): String = when (failure) {
        is java.net.UnknownHostException -> "no connection"
        is java.net.SocketTimeoutException -> "GitHub didn't answer in time"
        is javax.net.ssl.SSLException -> "secure connection failed"
        else -> failure.message ?: failure.javaClass.simpleName
    }

    companion object {
        // Kept in the cache, which only this app reads and Android may
        // clear; exposed to the installer through the FileProvider alone.
        const val DOWNLOADS = "updates"
        private const val APK_TYPE = "application/vnd.android.package-archive"
        private const val MAX_APK_BYTES = 100L * 1024 * 1024
        private const val MAX_JSON_BYTES = 1024L * 1024
        private const val TOO_BIG = "the download is too big"
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val BUFFER = 64 * 1024
        private const val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}

// Why a download was refused after it arrived.
enum class UpdateProblem { NOT_AN_APP, WRONG_APP, NOT_NEWER, WRONG_SIGNATURE }

class UpdateRejected(val problem: UpdateProblem) : IOException(problem.name)
