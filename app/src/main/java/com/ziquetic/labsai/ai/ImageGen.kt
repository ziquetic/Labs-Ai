package com.ziquetic.labsai.ai

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Free online text-to-image (Pollinations). No download needed; needs internet. */
object ImageGen {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    val models = listOf("flux" to "FLUX (best quality)", "turbo" to "Turbo (fast)")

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

        var lastError = "Image nahi ban payi"
        for (attempt in 1..4) {
            val builder = Request.Builder().url(url).header("User-Agent", "LabsAI/1.1 (Android)")
            if (token.isNotBlank()) builder.header("Authorization", "Bearer ${token.trim()}")
            try {
                client.newCall(builder.build()).execute().use { resp ->
                    val type = resp.header("Content-Type").orEmpty()
                    when {
                        resp.code == 429 -> lastError = "Server busy hai (free limit)."
                        !resp.isSuccessful -> lastError = "Image server error ${resp.code}"
                        !type.startsWith("image/") -> lastError = "Server ne image nahi bheji."
                        else -> {
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.size > 1000) return@withContext bytes
                            lastError = "Khaali image mili."
                        }
                    }
                }
            } catch (e: IOException) {
                lastError = "Internet/server issue: ${e.message ?: "unknown"}"
            }
            if (attempt < 4) {
                onStatus("Queue me hai, dobara try ho raha hai ($attempt/3)…")
                delay(16_000)
                onStatus("Image ban rahi hai…")
            }
        }
        throw IOException(lastError)
    }
}
