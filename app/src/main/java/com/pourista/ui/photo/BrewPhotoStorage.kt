package com.pourista.ui.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.core.content.FileProvider
import com.pourista.data.model.isBrewPhotoRef
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt

internal enum class BrewPhotoShape { SQUARE, ORIGINAL }

/** Фото чашки хранится в приложении. Камера пишет во временный файл через FileProvider. */
internal object BrewPhotoStorage {
    private const val PHOTO_DIRECTORY = "brew_photos"
    private const val CAMERA_DIRECTORY = "brew_camera"
    private const val MAX_IMAGE_SIDE = 2048
    private const val CLEANUP_DELAY_MS = 24 * 60 * 60 * 1000L
    fun createCapture(context: Context): String = "${UUID.randomUUID()}.jpg".also { name ->
        checkNotNull(cameraFile(context, name)).apply {
            parentFile?.mkdirs()
            if (!createNewFile()) throw IOException("Could not create brew photo")
        }
    }

    fun captureUri(context: Context, name: String): Uri = FileProvider.getUriForFile(
        context, "${context.packageName}.files", checkNotNull(cameraFile(context, name)),
    )

    // Activity recreation may restart the save while its previous encoder is still writing.
    @Synchronized
    fun saveCapture(context: Context, name: String, shape: BrewPhotoShape): String? {
        val source = cameraFile(context, name) ?: return null
        val destination = photoFile(context, name) ?: return null
        val bitmap = decode(source, MAX_IMAGE_SIDE, shape) ?: return null
        return try {
            destination.parentFile?.mkdirs()
            destination.outputStream().use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)) {
                    throw IOException("Could not encode brew photo")
                }
            }
            name
        } catch (_: IOException) {
            destination.delete()
            null
        } finally {
            bitmap.recycle()
        }
    }

    fun load(context: Context, photoRef: String, maxSide: Int = MAX_IMAGE_SIDE): Bitmap? =
        photoFile(context, photoRef)?.let { decode(it, maxSide) }

    fun delete(context: Context, photoRef: String) {
        photoFile(context, photoRef)?.delete()
    }

    fun discardCapture(context: Context, name: String) {
        cameraFile(context, name)?.delete()
    }

    /** Удаляет файлы прерванной съёмки после перезапуска, когда отмена удаления уже недоступна. */
    fun prune(context: Context, referenced: Set<String>) {
        val cutoff = System.currentTimeMillis() - CLEANUP_DELAY_MS
        fun pruneDirectory(directory: File, keep: Set<String>) {
            directory.listFiles()?.forEach { file ->
                if (isBrewPhotoRef(file.name) && file.name !in keep && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
        pruneDirectory(File(context.noBackupFilesDir, PHOTO_DIRECTORY), referenced)
        pruneDirectory(File(context.cacheDir, CAMERA_DIRECTORY), emptySet())
    }

    private fun photoFile(context: Context, name: String): File? =
        if (isBrewPhotoRef(name)) File(context.noBackupFilesDir, "$PHOTO_DIRECTORY/$name") else null

    private fun cameraFile(context: Context, name: String): File? =
        if (isBrewPhotoRef(name)) File(context.cacheDir, "$CAMERA_DIRECTORY/$name") else null

    private fun decode(file: File, maxSide: Int, shape: BrewPhotoShape = BrewPhotoShape.ORIGINAL): Bitmap? {
        if (!file.isFile || file.length() == 0L) return null
        return try {
            // ImageDecoder учитывает EXIF-ориентацию. Перекодирование сохраняет только пиксели.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val size = info.size
                // Limit the side that will remain in the file after the center crop.
                val sideToLimit = when (shape) {
                    BrewPhotoShape.SQUARE -> minOf(size.width, size.height)
                    BrewPhotoShape.ORIGINAL -> maxOf(size.width, size.height)
                }
                val ratio = (maxSide.toFloat() / sideToLimit).coerceAtMost(1f)
                val width = (size.width * ratio).roundToInt().coerceAtLeast(1)
                val height = (size.height * ratio).roundToInt().coerceAtLeast(1)
                if (width != size.width || height != size.height) decoder.setTargetSize(width, height)
                if (shape == BrewPhotoShape.SQUARE && width != height) {
                    // ImageDecoder crops its oriented, scaled output and returns a single bitmap.
                    val side = minOf(width, height)
                    val left = (width - side) / 2
                    val top = (height - side) / 2
                    decoder.crop = Rect(left, top, left + side, top + side)
                }
            }
        } catch (_: IOException) {
            null
        }
    }
}
