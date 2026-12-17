package com.ziquetic.labsai.ai

import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** An HTTP/network failure from an image server. [rateLimited] = the free-tier limit was hit. */
class ImageHttpException(val code: Int, message: String, val rateLimited: Boolean = false) : IOException(message)

/**
 * Free online image generation + photo editing (Pollinations). No download needed; needs internet.
 *
 * Editing works in two steps: the photo is uploaded to a temporary public URL, then an image-to-image
 * model is asked to change it according to the instruction.
 */
object ImageGen {
    private const val UA = "LabsAI/1.2 (Android)"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    val models = listOf("flux" to "FLUX (best quality)", "turbo" to "Turbo (fast)")

    /** Image-to-image models, in the order we try them. */
    private val editModels = listOf("klein", "gptimage", "kontext")

    // ---------------------------------------------------------------------------------------------
    // Text -> image
    // ---------------------------------------------------------------------------------------------
    suspend fun generate(
        prompt: String,
        model: String,
        token: String,
        onStatus: (String) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val clean = prompt.trim().take(900)
        val url = "https://image.pollinations.ai/prompt/" + Uri.encode(clean) +
            "?width=1024&height=1024&nologo=true&model=" + Uri.encode(model) +
            "&seed=" + Random.nextInt(1_000_000)
        fetchImage(legacyRequest(url, token), onStatus, maxTries = 4)
    }

    // ---------------------------------------------------------------------------------------------
    // Photo edit (image -> image)
    // ---------------------------------------------------------------------------------------------
    suspend fun edit(
        photo: File,
        instruction: String,
        token: String,
        onStatus: (String) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val (w, h) = targetSize(photo)
        onStatus("Photo upload ho rahi hai…")
        val imageUrl = upload(photo)

        val clean = instruction.trim().take(700)
        val errors = mutableListOf<String>()
        val routes = mutableListOf<Pair<String, () -> Request>>()
        if (token.isNotBlank()) {
            for (m in editModels) routes += "$m (account)" to { gatewayEditRequest(clean, m, imageUrl, token) }
        }
        for (m in editModels) routes += m to { legacyEditRequest(clean, m, imageUrl, w, h, token) }

        for ((name, build) in routes) {
            onStatus("Photo edit ho rahi hai… ($name)")
            try {
                return@withContext fetchImage(build(), onStatus, maxTries = 3)
            } catch (e: ImageHttpException) {
                errors += "$name: ${e.message}"
                // Free-tier limit is shared by every model, so trying another one won't help.
                if (e.rateLimited) break
            } catch (e: IOException) {
                errors += "$name: ${e.message}"
            }
        }
        throw IOException("Photo edit nahi ho payi.\n" + errors.joinToString("\n"))
    }

    private fun legacyRequest(url: String, token: String): Request {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        if (token.isNotBlank()) b.header("Authorization", "Bearer ${token.trim()}")
        return b.build()
    }

    private fun legacyEditRequest(prompt: String, model: String, imageUrl: String, w: Int, h: Int, token: String): Request {
        val url = "https://image.pollinations.ai/prompt/" + Uri.encode(prompt) +
            "?model=" + Uri.encode(model) +
            "&image=" + Uri.encode(imageUrl) +
            "&width=$w&height=$h&nologo=true&seed=" + Random.nextInt(1_000_000)
        return legacyRequest(url, token)
    }

    /** OpenAI-style edit endpoint of the newer Pollinations gateway (needs the user's token). */
    private fun gatewayEditRequest(prompt: String, model: String, imageUrl: String, token: String): Request {
        val json = JSONObject()
            .put("model", model)
            .put("prompt", prompt)
            .put("image", imageUrl)
            .toString()
        return Request.Builder()
            .url("https://gen.pollinations.ai/v1/images/edits")
            .header("User-Agent", UA)
            .header("Authorization", "Bearer ${token.trim()}")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /** Keeps the photo's aspect ratio (longest side 1024, multiples of 16). */
    private fun targetSize(photo: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return 1024 to 1024
        val scale = 1024f / maxOf(o.outWidth, o.outHeight)
        fun snap(v: Int) = (((v * scale).toInt() / 16) * 16).coerceIn(256, 1024)
        return snap(o.outWidth) to snap(o.outHeight)
    }

    // ---------------------------------------------------------------------------------------------
    // Upload the photo somewhere public (the image models need a URL)
    // ---------------------------------------------------------------------------------------------
    private fun upload(photo: File): String {
        val body = photo.asRequestBody("image/jpeg".toMediaType())
        val errors = mutableListOf<String>()

        val attempts: List<Pair<String, () -> String>> = listOf(
            "pollinations" to {
                val req = Request.Builder().url("https://image.pollinations.ai/upload").header("User-Agent", UA)
                    .post(
                        MultipartBody.Builder().setType(MultipartBody.FORM)
                            .addFormDataPart("file", "photo.jpg", body).build()
                    ).build()
                val text = execText(req)
                val json = JSONObject(text)
                listOf("url", "ipfs").map { json.optString(it) }.firstOrNull { it.startsWith("http") }
                    ?: throw IOException("URL nahi mila")
            },
            "litterbox" to {
                val req = Request.Builder().url("https://litterbox.catbox.moe/resources/internals/api.php")
                    .header("User-Agent", UA)
                    .post(
                        MultipartBody.Builder().setType(MultipartBody.FORM)
                            .addFormDataPart("reqtype", "fileupload")
                            .addFormDataPart("time", "1h")
                            .addFormDataPart("fileToUpload", "photo.jpg", body).build()
                    ).build()
                execText(req).trim().also { if (!it.startsWith("http")) throw IOException(it.take(80)) }
            },
            "catbox" to {
                val req = Request.Builder().url("https://catbox.moe/user/api.php").header("User-Agent", UA)
                    .post(
                        MultipartBody.Builder().setType(MultipartBody.FORM)
                            .addFormDataPart("reqtype", "fileupload")
                            .addFormDataPart("fileToUpload", "photo.jpg", body).build()
                    ).build()
                execText(req).trim().also { if (!it.startsWith("http")) throw IOException(it.take(80)) }
            }
        )
        for ((name, run) in attempts) {
            try {
                return run()
            } catch (e: Exception) {
                errors += "$name: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        throw IOException("Photo upload nahi ho payi (internet check karo).\n" + errors.joinToString("\n"))
    }

    private fun execText(req: Request): String =
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }

    // ---------------------------------------------------------------------------------------------
    // Shared request runner: waits out the free-tier limit, retries hiccups, checks for a real image.
    // ---------------------------------------------------------------------------------------------
    private suspend fun fetchImage(req: Request, onStatus: (String) -> Unit, maxTries: Int): ByteArray {
        var attempt = 0
        while (true) {
            attempt++
            var failure: ImageHttpException? = null
            var waitSec = 5L
            try {
                client.newCall(req).execute().use { resp ->
                    val code = resp.code
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes() ?: ByteArray(0)
                        val type = resp.header("Content-Type").orEmpty()
                        if (bytes.size > 1000 && (type.startsWith("image/") || looksLikeImage(bytes))) return bytes
                        // OpenAI-style JSON reply ({"data":[{"b64_json"|"url": ...}]}) from the gateway.
                        val fromJson = if (type.contains("json")) imageFromJson(bytes) else null
                        if (fromJson != null) return fromJson
                        failure = ImageHttpException(code, "Server ne image nahi bheji.")
                    } else {
                        val retryAfter = resp.header("Retry-After")?.trim()?.toLongOrNull()
                        val limited = code == 429 || (code == 402 && retryAfter != null)
                        if (limited) waitSec = (retryAfter ?: 20L).coerceIn(5L, 60L)
                        failure = ImageHttpException(
                            code,
                            when {
                                limited -> "Free limit lag gayi (thodi der me ek hi image)."
                                code == 401 || code == 403 -> "Is model ke liye Pollinations token chahiye (Settings me daalo)."
                                code == 402 -> "Ye model free nahi hai."
                                else -> "Server error $code"
                            },
                            rateLimited = limited
                        )
                    }
                }
            } catch (e: IOException) {
                failure = ImageHttpException(-1, "Internet/server issue: ${e.message ?: "unknown"}")
            }

            val f = failure ?: throw IOException("Image nahi ban payi")
            val retryable = f.rateLimited || f.code == -1 || f.code in 500..599
            if (!retryable || attempt >= maxTries) throw f
            onStatus("Server busy hai, $waitSec sec me dobara try hoga ($attempt/${maxTries - 1})…")
            delay(waitSec * 1000)
            onStatus("Image ban rahi hai…")
        }
    }

    private fun imageFromJson(body: ByteArray): ByteArray? = runCatching {
        val item = JSONObject(String(body, Charsets.UTF_8)).getJSONArray("data").getJSONObject(0)
        val b64 = item.optString("b64_json")
        val url = item.optString("url")
        val bytes = when {
            b64.isNotEmpty() -> android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            url.startsWith("http") -> client.newCall(Request.Builder().url(url).header("User-Agent", UA).build())
                .execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
            else -> null
        }
        bytes?.takeIf { it.size > 1000 && looksLikeImage(it) }
    }.getOrNull()

    private fun looksLikeImage(b: ByteArray): Boolean {
        if (b.size < 12) return false
        val jpeg = b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()
        val png = b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte()
        val webp = b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[8] == 'W'.code.toByte()
        return jpeg || png || webp
    }
}
