package dev.nutting.snacktrack.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

object ImageCompressor {

    private const val TAG = "ImageCompressor"

    fun compressToBytes(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024,
        jpegQuality: Int = 85,
    ): ByteArray? {
        return try {
            val rotation = readExifRotation(context, uri)

            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val original = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            val rotated = applyRotation(original, rotation)
            if (rotated !== original) original.recycle()

            val scaled = scaleToFit(rotated, maxDimension)
            if (scaled !== rotated) rotated.recycle()

            val outputStream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)
            scaled.recycle()

            outputStream.toByteArray()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to compress image: $uri", e)
            null
        }
    }

    fun compressAndEncode(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024,
        jpegQuality: Int = 85,
    ): String? {
        return try {
            val rotation = readExifRotation(context, uri)

            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val original = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            val rotated = applyRotation(original, rotation)
            if (rotated !== original) original.recycle()

            val scaled = scaleToFit(rotated, maxDimension)
            if (scaled !== rotated) rotated.recycle()

            val outputStream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)
            scaled.recycle()

            val bytes = outputStream.toByteArray()
            "data:image/jpeg;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to compress image: $uri", e)
            null
        }
    }

    fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val rotation = readExifRotation(context, uri)
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val original = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (original == null) return null
            val rotated = applyRotation(original, rotation)
            if (rotated !== original) original.recycle()
            rotated
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap: $uri", e)
            null
        }
    }

    fun compressBitmap(
        bitmap: Bitmap,
        maxDimension: Int = 1024,
        jpegQuality: Int = 85,
    ): ByteArray {
        val scaled = scaleToFit(bitmap, maxDimension)
        val outputStream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)
        if (scaled !== bitmap) scaled.recycle()
        return outputStream.toByteArray()
    }

    fun downscaleBytes(
        imageBytes: ByteArray,
        maxDimension: Int,
        jpegQuality: Int = 85,
    ): ByteArray {
        val original = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            ?: return imageBytes
        val scaled = scaleToFit(original, maxDimension)
        if (scaled === original) return imageBytes
        original.recycle()
        val outputStream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)
        scaled.recycle()
        return outputStream.toByteArray()
    }

    private fun readExifRotation(context: Context, uri: Uri): Int {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return 0
            val exif = ExifInterface(inputStream)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            inputStream.close()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read EXIF orientation", e)
            0
        }
    }

    private fun applyRotation(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleToFit(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap

        val ratio = maxDimension.toFloat() / maxOf(width, height)
        val newWidth = (width * ratio).toInt()
        val newHeight = (height * ratio).toInt()
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
