package com.ziquetic.labsai.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.ziquetic.labsai.data.Attachment
import com.ziquetic.labsai.data.ChatStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object Media {
    private const val MAX_SIDE = 1024
    const val MAX_FILE_CHARS = 20_000

    /** Copies a picked picture into app storage, fixing rotation and shrinking it for the model. */
    fun importImage(context: Context, uri: Uri): Attachment? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > MAX_SIDE * 2 || bounds.outHeight / sample > MAX_SIDE * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val rotation = resolver.openInputStream(uri)?.use { s ->
            when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val scale = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
        if (rotation != 0f || scale < 1f) {
            val m = Matrix()
            if (scale < 1f) m.postScale(scale, scale)
            if (rotation != 0f) m.postRotate(rotation)
            val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (out !== bmp) bmp.recycle()
            bmp = out
        }
        val file = ChatStore.newMediaFile("att")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        Attachment(kind = "image", name = displayName(context, uri) ?: "photo.jpg", path = file.name)
    }.getOrNull()

    /** Reads a text-like file. Returns null if it looks binary or can't be read. */
    fun importTextFile(context: Context, uri: Uri): Attachment? = runCatching {
        val name = displayName(context, uri) ?: "file.txt"
        val bytes = context.contentResolver.openInputStream(uri)?.use { s ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (total < 400_000) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.toByteArray()
        } ?: return null
        if (bytes.take(2000).any { it.toInt() == 0 }) return null
        var text = String(bytes, Charsets.UTF_8)
        if (text.length > MAX_FILE_CHARS) text = text.take(MAX_FILE_CHARS) + "\n…(file kaat di gayi)"
        Attachment(kind = "file", name = name, text = text)
    }.getOrNull()

    private fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()

    fun saveToGallery(context: Context, file: File): Boolean = runCatching {
        val name = "Labs_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Labs")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Labs")
            dir.mkdirs()
            File(dir, name).outputStream().use { out -> file.inputStream().use { it.copyTo(out) } }
        }
        true
    }.getOrDefault(false)

    fun shareImage(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Image share karo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
