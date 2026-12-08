package com.toyrobotworkshop.auspex.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/** Temporary capture paths and publication into the shared Android media library. */
object FileSaver {
    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun generateFilename(extension: String): String {
        val timestamp = timestampFormat.format(System.currentTimeMillis())
        return "OTG_$timestamp.$extension"
    }

    fun getPhotoPath(directory: File): String = File(directory, generateFilename("jpg")).absolutePath
    fun getVideoPath(directory: File): String = File(directory, generateFilename("mp4")).absolutePath

    fun publishPhoto(context: Context, sourcePath: String): Uri = publish(context, sourcePath, false)
    fun publishVideo(context: Context, sourcePath: String): Uri = publish(context, sourcePath, true)

    private fun publish(context: Context, sourcePath: String, isVideo: Boolean): Uri {
        val source = File(sourcePath)
        check(source.isFile && source.length() > 0L) { "Captured media file is missing or empty" }
        val filename = generateFilename(if (isVideo) "mp4" else "jpg")
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val relativePath = if (isVideo) "Movies/OTGCamera" else "Pictures/OTGCamera"
        val mimeType = if (isVideo) "video/mp4" else "image/jpeg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                val base = Environment.getExternalStoragePublicDirectory(if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES)
                val directory = File(base, "OTGCamera")
                check(directory.exists() || directory.mkdirs()) { "Unable to create media output directory" }
                put(MediaStore.MediaColumns.DATA, File(directory, filename).absolutePath)
            }
        }
        val resolver = context.contentResolver
        val uri = requireNotNull(resolver.insert(collection, values)) { "Unable to create media library entry" }
        try {
            resolver.openOutputStream(uri, "w").use { output ->
                requireNotNull(output) { "Unable to open media library output stream" }
                source.inputStream().use { input -> input.copyTo(output) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val completed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, completed, null, null)
            }
            source.delete()
            return uri
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}