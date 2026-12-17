package com.ziquetic.labsai.data

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class ModelSpec(
    val id: String,
    val title: String,
    val fileName: String,
    val url: String,
    val approxBytes: Long
)

sealed interface DlState {
    data object NotDownloaded : DlState
    data class Downloading(val downloaded: Long, val total: Long, val bytesPerSec: Long) : DlState
    data class Paused(val downloaded: Long, val total: Long) : DlState
    data class Ready(val size: Long) : DlState
    data class Failed(val message: String, val downloaded: Long, val total: Long) : DlState
}

object ModelStore {
    val GEMMA = ModelSpec(
        id = "gemma4-e2b",
        title = "Gemma 4 E2B",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        approxBytes = 2_590_000_000L
    )
    val all = listOf(GEMMA)

    private lateinit var dir: File
    private val _states = MutableStateFlow<Map<String, DlState>>(emptyMap())
    val states: StateFlow<Map<String, DlState>> = _states

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun init(context: Context) {
        // Android/media/<package>/models survives uninstall/reinstall, so a 2.6 GB model isn't lost on app updates.
        @Suppress("DEPRECATION")
        val media = context.applicationContext.externalMediaDirs.firstOrNull { it != null && (it.exists() || it.mkdirs()) }
        dir = File(media ?: context.applicationContext.filesDir, "models").also { it.mkdirs() }
        all.forEach { refresh(it) }
    }

    fun byId(id: String?): ModelSpec? = all.firstOrNull { it.id == id }

    fun file(spec: ModelSpec): File = File(dir, spec.fileName)
    private fun partFile(spec: ModelSpec): File = File(dir, spec.fileName + ".part")

    fun isReady(spec: ModelSpec): Boolean = file(spec).let { it.exists() && it.length() > 0 }

    fun stateOf(spec: ModelSpec): DlState = _states.value[spec.id] ?: DlState.NotDownloaded

    private fun set(spec: ModelSpec, state: DlState) {
        _states.value = _states.value + (spec.id to state)
    }

    /** Re-reads the disk to work out the state (used at start-up and after pause/delete). */
    fun refresh(spec: ModelSpec) {
        val f = file(spec)
        val p = partFile(spec)
        when {
            f.exists() && f.length() > 0 -> set(spec, DlState.Ready(f.length()))
            p.exists() && p.length() > 0 -> set(spec, DlState.Paused(p.length(), spec.approxBytes))
            else -> set(spec, DlState.NotDownloaded)
        }
    }

    fun markPaused(spec: ModelSpec) {
        val have = partFile(spec).takeIf { it.exists() }?.length() ?: 0L
        val total = (stateOf(spec) as? DlState.Downloading)?.total?.takeIf { it > 0 } ?: spec.approxBytes
        set(spec, if (have > 0) DlState.Paused(have, total) else DlState.NotDownloaded)
    }

    fun cancelAndDelete(spec: ModelSpec) {
        partFile(spec).delete()
        set(spec, DlState.NotDownloaded)
    }

    fun delete(spec: ModelSpec) {
        file(spec).delete()
        partFile(spec).delete()
        set(spec, DlState.NotDownloaded)
    }

    /** Resumable download. Suspends until finished; cancelling the coroutine pauses it (the .part file is kept). */
    suspend fun download(spec: ModelSpec) = withContext(Dispatchers.IO) {
        val part = partFile(spec)
        val have0 = if (part.exists()) part.length() else 0L

        val free = StatFs(dir.path).availableBytes
        val needed = spec.approxBytes - have0 + 300_000_000L
        if (free < needed) {
            set(
                spec,
                DlState.Failed(
                    "Phone me jagah kam hai. Kam se kam ${fmtBytes(needed)} free chahiye.",
                    have0, spec.approxBytes
                )
            )
            return@withContext
        }

        var attempt = 0
        while (true) {
            try {
                runDownload(spec)
                return@withContext
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                attempt++
                val have = if (part.exists()) part.length() else 0L
                val total = (stateOf(spec) as? DlState.Downloading)?.total ?: spec.approxBytes
                if (attempt > 8) {
                    set(spec, DlState.Failed(e.message ?: "Download fail ho gaya", have, total))
                    return@withContext
                }
                set(spec, DlState.Failed("Network issue, dobara try ho raha hai… (${e.message ?: "error"})", have, total))
                delay(minOf(3_000L * attempt, 15_000L))
            }
        }
    }

    private suspend fun runDownload(spec: ModelSpec) {
        val part = partFile(spec)
        val target = file(spec)
        var have = if (part.exists()) part.length() else 0L

        val builder = Request.Builder().url(spec.url).header("User-Agent", "LabsAI/1.1 (Android)")
        if (have > 0) builder.header("Range", "bytes=$have-")

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 416) {
                // Our partial file doesn't match the server; start again from zero.
                part.delete()
                throw IOException("Resume nahi ho paya, dobara shuru kar raha hu")
            }
            if (!resp.isSuccessful) throw IOException("Server error ${resp.code}")
            val body = resp.body ?: throw IOException("Khaali response")

            val append = resp.code == 206 && have > 0
            if (!append) {
                have = 0L
                if (part.exists()) part.delete()
            }
            val total: Long = if (resp.code == 206) {
                resp.header("Content-Range")?.substringAfter('/')?.trim()?.toLongOrNull() ?: (have + body.contentLength())
            } else {
                body.contentLength().takeIf { it > 0 } ?: spec.approxBytes
            }

            var downloaded = have
            var lastEmit = 0L
            var windowStart = System.currentTimeMillis()
            var windowBytes = 0L
            var speed = 0L
            set(spec, DlState.Downloading(downloaded, total, 0))

            FileOutputStream(part, append).use { out ->
                val buf = ByteArray(256 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        windowBytes += n
                        val now = System.currentTimeMillis()
                        if (now - windowStart >= 1000) {
                            speed = windowBytes * 1000 / (now - windowStart)
                            windowStart = now
                            windowBytes = 0
                        }
                        if (now - lastEmit >= 400) {
                            lastEmit = now
                            set(spec, DlState.Downloading(downloaded, total, speed))
                        }
                    }
                }
                out.flush()
                runCatching { out.fd.sync() }
            }

            if (total > 0 && part.length() != total) {
                throw IOException("File adhoori aayi (${part.length()} / $total bytes)")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw IOException("File save nahi ho payi")
            set(spec, DlState.Ready(target.length()))
        }
    }

    fun fmtBytes(b: Long): String = when {
        b >= 1_000_000_000L -> String.format("%.2f GB", b / 1_000_000_000.0)
        b >= 1_000_000L -> String.format("%.0f MB", b / 1_000_000.0)
        b >= 1_000L -> String.format("%.0f KB", b / 1_000.0)
        else -> "$b B"
    }
}
