/*
Copyright 2026 Savvas Dalkitsis

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
 */
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

class AvatarImageCompressor @Inject constructor(
    @ApplicationContext
    private val context: Context,
) {
    suspend fun compress(uriString: String): Result<ByteArray, Throwable> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val decoded = decodeSampled(uri) ?: throw IllegalStateException("Could not read selected image")
            val upright = applyExifRotation(uri, decoded)
            val square = centerCropSquare(upright)
            if (square !== upright) upright.recycle()
            try {
                encodeUnderLimit(square)
            } finally {
                square.recycle()
            }
        }.fold(onSuccess = { Ok(it) }, onFailure = { Err(it) })
    }

    private fun decodeSampled(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION)
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    internal fun centerCropSquare(bitmap: Bitmap): Bitmap {
        val side = minOf(bitmap.width, bitmap.height)
        val x = (bitmap.width - side) / 2
        val y = (bitmap.height - side) / 2
        return Bitmap.createBitmap(bitmap, x, y, side, side)
    }

    internal fun encodeUnderLimit(square: Bitmap): ByteArray {
        val dimensions = listOf(MAX_DIMENSION, 384, 256, 160)
        val qualities = listOf(90, 80, 70, 60, 50, 40)
        var lastBytes = ByteArray(0)
        for (dim in dimensions) {
            val scaled = if (square.width > dim) {
                Bitmap.createScaledBitmap(square, dim, dim, true)
            } else {
                square
            }
            try {
                for (quality in qualities) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    lastBytes = out.toByteArray()
                    if (lastBytes.size <= TARGET_AVATAR_BYTES) return lastBytes
                }
            } finally {
                if (scaled !== square) scaled.recycle()
            }
        }
        return lastBytes
    }

    internal fun calculateSampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target && height / (sample * 2) >= target) {
            sample *= 2
        }
        return sample
    }

    private companion object {
        const val MAX_DIMENSION = 512
        const val TARGET_AVATAR_BYTES = 190 * 1024
    }
}
