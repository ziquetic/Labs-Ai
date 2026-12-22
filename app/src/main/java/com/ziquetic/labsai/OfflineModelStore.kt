package com.ziquetic.labsai

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stores a user-selected GGUF model in app-private storage.
 *
 * Importing a model does not load or execute it. A compatible native inference
 * runtime must be integrated before the model can be used for chat.
 */
class OfflineModelStore(context: android.content.Context) {
    private val modelDirectory = File(context.filesDir, "models")

    fun installedModel(): File? {
        val file = File(modelDirectory, MODEL_FILE_NAME)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    suspend fun importModel(uri: Uri, resolver: ContentResolver): File =
        withContext(Dispatchers.IO) {
            if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
                error("Unable to create private model storage.")
            }

            val temporary = File(modelDirectory, "$MODEL_FILE_NAME.partial")
            val destination = File(modelDirectory, MODEL_FILE_NAME)

            try {
                val input = resolver.openInputStream(uri)
                    ?: error("Android could not open the selected file.")

                input.use { source ->
                    temporary.outputStream().buffered().use { target ->
                        source.copyTo(target)
                    }
                }

                if (temporary.length() < MIN_GGUF_BYTES) {
                    error("The selected file is too small to be a Gemma 3 4B GGUF model.")
                }

                RandomAccessFile(temporary, "r").use { file ->
                    val magic = ByteArray(4)
                    file.readFully(magic)
                    if (!magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))) {
                        error("Invalid model file: GGUF header not found.")
                    }
                }

                if (destination.exists() && !destination.delete()) {
                    error("Unable to replace the previously imported model.")
                }
                if (!temporary.renameTo(destination)) {
                    error("Unable to finalize model import.")
                }
                destination
            } catch (error: Exception) {
                temporary.delete()
                throw error
            }
        }

    companion object {
        const val MODEL_FILE_NAME = "gemma-3-4b-it-Q4_K_M.gguf"
        private const val MIN_GGUF_BYTES = 100L * 1024L * 1024L
    }
}
