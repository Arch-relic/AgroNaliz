package ru.fo6osik.workjournal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object FieldImageCodec {
    const val MAX_SIDE = 1024
    const val MAX_BYTES = 512 * 1024
    val BACKGROUND: Int = Color.rgb(35, 35, 35)
    private const val MAX_INPUT_BYTES = 32L * 1024 * 1024
    private const val PREVIEW_SIDE = 2048

    /** Copy only during selection, bound the read, and honor gallery EXIF orientation. */
    fun decodeSelection(context: Context, uri: Uri): Bitmap {
        val file = File.createTempFile("field-image-", ".tmp", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Не удалось открыть изображение" }
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_INPUT_BYTES) { "Изображение превышает 32 МБ" }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    require(w > 0 && h > 0) { "Не удалось прочитать изображение" }
                    val scale = min(1.0, PREVIEW_SIDE.toDouble() / max(w, h))
                    decoder.setTargetSize(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Не удалось прочитать изображение" }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_SIDE) sample *= 2
            val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = sample
            })) { "Не удалось прочитать изображение" }
            val orientation = try {
                ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
            val matrix = Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
                }
            }
            if (matrix.isIdentity) return bitmap
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        } finally { file.delete() }
    }

    /** Fit preserves the whole field; crop uses the center of the selected image. */
    fun encodeSquare(source: Bitmap, crop: Boolean): ByteArray {
        var side = min(MAX_SIDE, if (crop) min(source.width, source.height) else max(source.width, source.height))
        require(side > 0)
        while (side > 0) {
            val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(square)
                canvas.drawColor(BACKGROUND)
                val sx = side.toFloat() / source.width
                val sy = side.toFloat() / source.height
                val scale = if (crop) max(sx, sy) else min(sx, sy)
                val w = source.width * scale
                val h = source.height * scale
                val x = (side - w) / 2f
                val y = (side - h) / 2f
                canvas.drawBitmap(source, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                for (quality in listOf(90, 75, 60, 45)) {
                    val bytes = ByteArrayOutputStream().use { out ->
                        check(square.compress(Bitmap.CompressFormat.JPEG, quality, out)) { "Не удалось сохранить изображение" }
                        out.toByteArray()
                    }
                    if (bytes.size <= MAX_BYTES) return bytes
                }
            } finally { square.recycle() }
            side /= 2
        }
        error("Не удалось уменьшить изображение")
    }

    fun requireValid(bytes: ByteArray) {
        require(bytes.size in 4..MAX_BYTES) { "Некорректный размер изображения поля" }
        require(bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[bytes.lastIndex - 1] == 0xFF.toByte() && bytes.last() == 0xD9.toByte()) { "Изображение поля не JPEG" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outMimeType == "image/jpeg" && bounds.outWidth in 1..MAX_SIDE &&
            bounds.outHeight == bounds.outWidth) { "Некорректные пропорции изображения поля" }
        requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = 4 })) { "Повреждено изображение поля" }.recycle()
    }

    fun decodeStored(bytes: ByteArray, thumbnail: Boolean): Bitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = if (thumbnail) 2 else 1
        })
}
