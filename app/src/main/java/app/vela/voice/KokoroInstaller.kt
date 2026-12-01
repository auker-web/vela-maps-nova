package app.vela.voice

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import android.util.Log
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads a Vela neural-voice model (a sherpa-onnx `.tar.bz2` from the `tts-models` GitHub release)
 * into a target dir under `filesDir`, extracting it, reporting 0f..1f progress. Best-effort: any
 * failure wipes the partial model. (Named for the original Kokoro voice; today it fetches the Piper
 * catalog models, and the multi-part Kokoro/Matcha plumbing is gone with those voices.)
 */
@Singleton
class KokoroInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    http: OkHttpClient,
) {
    // The shared client caps a whole CALL at 12 s to bound a hung scrape — but that also kills a
    // multi-tens-of-MB model download (it can't finish the body in 12 s). Derive a download client with
    // NO overall call timeout; a generous per-read socket timeout still catches a truly stalled connection.
    private val downloadHttp: OkHttpClient = http.newBuilder()
        .callTimeout(0, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    /** Download [url] into [destDir] (extracting the archive's single top-level folder into it).
     *  [onProgress] is 0f..1f for the download, then again 0f..1f for the install once
     *  [onExtracting] has fired.
     *
     *  Nova build (a real E4830 sat on "Installing..." with no way out): the archive is kept in
     *  `filesDir/voice.dl/` until it installs, so a retry after a failure, a cancel or a killed app
     *  resumes the download (HTTP Range) or skips straight to the install. The install reports
     *  progress by archive bytes read, honors [active] (Cancel), and gives up with an error when it
     *  makes no progress for [STALL_MS], so it can never sit on "Installing..." forever. Each phase
     *  is logged under the `VelaVoiceInstall` tag. */
    suspend fun download(
        url: String,
        destDir: File,
        sizeEst: Long,
        onExtracting: () -> Unit = {},
        active: () -> Boolean = { true },
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        val dlDir = File(context.filesDir, "voice.dl").apply { mkdirs() }
        val key = url.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val part = File(dlDir, "$key.part")
        val done = File(dlDir, key)
        val staging = File(context.filesDir, "voice.staging")
        // The old fixed temp file, from a build before this one.
        File(context.filesDir, "voice.download.tmp").delete()
        lastError = null
        val t0 = android.os.SystemClock.elapsedRealtime()
        busy = true
        try {
            if (!done.isFile) {
                if (!stream(url, part, sizeEst, active, onProgress)) {
                    Log.w(TAG, "download stopped at ${part.length()} bytes ($key): ${lastError ?: "canceled"}")
                    return@withContext false
                }
                if (!part.renameTo(done)) { part.copyTo(done, overwrite = true); part.delete() }
            }
            val t1 = android.os.SystemClock.elapsedRealtime()
            Log.i(TAG, "downloaded $key: ${done.length()} bytes in ${t1 - t0} ms; installing")
            onExtracting()
            onProgress(0f)
            staging.deleteRecursively(); staging.mkdirs()
            if (!extractTar(done, staging, active, onProgress)) {
                Log.w(TAG, "install canceled ($key)")
                return@withContext false
            }
            val inner = staging.listFiles()?.firstOrNull { it.isDirectory } ?: staging
            // The proof of a whole install; a voice dir without it is never loaded (VelaPiper).
            app.vela.core.voice.VelaPiper.writeMarker(inner)
            destDir.deleteRecursively()
            destDir.parentFile?.mkdirs()
            if (!inner.renameTo(destDir)) inner.copyRecursively(destDir, overwrite = true)
            Log.i(TAG, "installed $key in ${android.os.SystemClock.elapsedRealtime() - t1} ms")
            done.delete()
            onProgress(1f)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "install of $key failed", t)
            lastError = t.message ?: t.javaClass.simpleName
            destDir.deleteRecursively()
            // A broken archive must not be retried as-is; a stall or a full disk keeps it.
            if (t is java.util.zip.ZipException || t is java.io.EOFException ||
                (t is java.io.IOException && t.message?.contains("bzip", ignoreCase = true) == true)
            ) done.delete()
            if (t is kotlinx.coroutines.CancellationException) throw t
            false
        } finally {
            staging.deleteRecursively()
            busy = false
        }
    }

    /** Startup tidy-up (Nova): remove what a killed install leaves behind - the old fixed temp
     *  archive, a half-unpacked staging dir, and any voice dir without the installer's marker (it
     *  was never finished, and loading a cut-off model aborts the app). Downloaded archives in
     *  `voice.dl/` stay, so the next try resumes. Skipped while an install runs in this process. */
    fun cleanupStale() {
        if (busy) return
        runCatching {
            File(context.filesDir, "voice.download.tmp").delete()
            File(context.filesDir, "voice.staging").deleteRecursively()
            app.vela.core.voice.VelaPiper.rootDir(context).listFiles { f -> f.isDirectory }.orEmpty().forEach { d ->
                if (!app.vela.core.voice.VelaPiper.markerOk(d, full = false, only = setOf(app.vela.core.voice.VelaPiper.onnxName(d.name), "tokens.txt"))) {
                    Log.w(TAG, "removing unfinished voice ${d.name}")
                    d.deleteRecursively()
                }
            }
        }.onFailure { Log.w(TAG, "cleanup failed", it) }
    }

    /** Bytes of [url]'s archive already kept from an earlier try (0 if none). */
    fun keptBytes(url: String): Long {
        val key = url.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(context.filesDir, "voice.dl")
        return File(dir, key).takeIf { it.isFile }?.length() ?: File(dir, "$key.part").takeIf { it.isFile }?.length() ?: 0L
    }

    /** Why the last [download] failed, for the error line (null after a success or a cancel). */
    @Volatile var lastError: String? = null
        private set

    /** Stream [url] to [out], resuming from [out]'s length when the server honors a Range request.
     *  [active] is checked per chunk - a user cancel aborts the read within ~64 KB. */
    private fun stream(url: String, out: File, sizeEst: Long, active: () -> Boolean, onProgress: (Float) -> Unit): Boolean {
        val have = if (out.isFile) out.length() else 0L
        val req = Request.Builder().url(url).header("User-Agent", "VelaMaps")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        return downloadHttp.newCall(req).execute().use { resp ->
            val body = resp.body
            if (resp.code == 416 && have > 0) return@use true // the kept part is already the whole file
            if (!resp.isSuccessful || body == null) {
                lastError = "HTTP ${resp.code}"
                return@use false
            }
            val resumed = have > 0 && resp.code == 206
            if (have > 0 && !resumed) out.delete() // the server sent the whole file again
            val start = if (resumed) have else 0L
            val total = (body.contentLength().takeIf { it > 0 }?.let { it + start }) ?: sizeEst
            if (resumed) Log.i(TAG, "resuming at $start of $total bytes")
            body.byteStream().use { input ->
                java.io.FileOutputStream(out, resumed).use { o ->
                    val buf = ByteArray(1 shl 16)
                    var read = start
                    var n: Int
                    while (input.read(buf).also { n = it } >= 0) {
                        if (!active()) return false // the bytes so far stay for a resume
                        o.write(buf, 0, n)
                        read += n
                        onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            // A body that ended early (a dropped connection) is not a whole file: keep it for a resume.
            val got = out.length()
            if (body.contentLength() > 0 && got < start + body.contentLength()) {
                lastError = "download ended early"
                return false
            }
            true
        }
    }

    /** Unpack [src] into [destDir]. Returns false on a cancel; throws on a broken archive or a
     *  stall (no archive bytes read for [STALL_MS]). Progress is archive bytes read / its size. */
    private fun extractTar(src: File, destDir: File, active: () -> Boolean, onProgress: (Float) -> Unit): Boolean {
        // Pick the decompressor by magic bytes: Vela's own archives are gzip (bzip2 unpacked at
        // ~15 MB/s on a phone core, a visible half-minute hang for a model; gzip is ~10x that for a
        // slightly larger file), while the upstream Piper voice tarballs are still bzip2.
        val magic = ByteArray(2).also { m -> src.inputStream().use { it.read(m) } }
        val gzip = magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()
        val size = src.length().coerceAtLeast(1L)
        val fileIn = java.io.FileInputStream(src)
        val counted = CountingInputStream(fileIn)
        // The watchdog closes the archive when nothing moves for STALL_MS, which makes the blocked
        // read throw, so a stuck install ends in an error the user can retry.
        val stalled = java.util.concurrent.atomic.AtomicBoolean(false)
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        val watchdog = Thread({
            var lastBytes = -1L
            var lastMove = android.os.SystemClock.elapsedRealtime()
            while (!finished.get()) {
                try { Thread.sleep(2_000) } catch (_: InterruptedException) { break }
                val b = counted.count
                val now = android.os.SystemClock.elapsedRealtime()
                if (b != lastBytes) { lastBytes = b; lastMove = now }
                else if (now - lastMove > STALL_MS) {
                    stalled.set(true)
                    Log.w(TAG, "install stalled at $b of $size bytes; giving up")
                    runCatching { fileIn.close() }
                    break
                }
            }
        }, "VelaVoiceInstallWatchdog").apply { isDaemon = true; start() }
        try {
            java.io.BufferedInputStream(counted, 1 shl 16).use { fin ->
                (if (gzip) GzipCompressorInputStream(fin) else BZip2CompressorInputStream(fin)).use { bz ->
                    TarArchiveInputStream(bz).use { tar ->
                        val buf = ByteArray(1 shl 16)
                        var lastPct = -1
                        val expected = HashMap<String, Long>()
                        var entry = tar.nextEntry
                        while (entry != null) {
                            val out = File(destDir, entry.name)
                            if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw java.io.IOException("bad entry ${entry.name}")
                            if (entry.isDirectory) {
                                out.mkdirs()
                            } else {
                                out.parentFile?.mkdirs()
                                expected[entry.name] = entry.size
                                out.outputStream().use { o ->
                                    var n: Int
                                    while (tar.read(buf).also { n = it } > 0) {
                                        if (!active()) return false
                                        o.write(buf, 0, n)
                                        val pct = (counted.count * 100 / size).toInt()
                                        if (pct != lastPct) { lastPct = pct; onProgress(pct / 100f) }
                                    }
                                }
                            }
                            entry = tar.nextEntry
                        }
                        // Every file at its full size, or this is not an install.
                        for ((name, size) in expected) {
                            if (File(destDir, name).length() != size) throw java.io.IOException("unpacked $name is short")
                        }
                    }
                }
            }
            return true
        } catch (t: Throwable) {
            if (stalled.get()) throw java.io.IOException("install stalled", t)
            throw t
        } finally {
            finished.set(true)
            watchdog.interrupt()
        }
    }

    private class CountingInputStream(private val inner: java.io.InputStream) : java.io.FilterInputStream(inner) {
        @Volatile var count = 0L
            private set
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
        override fun skip(n: Long): Long = super.skip(n).also { count += it }
    }

    private companion object {
        /** An install is running in this process (cleanupStale must not touch its staging). */
        @Volatile var busy = false
        const val TAG = "VelaVoiceInstall"
        /** No archive bytes read for this long = stuck. bzip2 reads its input in ~900 KB blocks,
         *  and even a slow phone gets through one in seconds. */
        const val STALL_MS = 90_000L
    }
}
