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

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AvatarImageCompressorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val compressor = AvatarImageCompressor(ApplicationProvider.getApplicationContext())

    @Test
    fun `calculateSampleSize picks power of two for large dimensions`() {
        assertEquals(1, compressor.calculateSampleSize(400, 400, 512))
        assertEquals(2, compressor.calculateSampleSize(1200, 1200, 512))
        assertEquals(4, compressor.calculateSampleSize(2400, 2400, 512))
    }

    @Test
    fun `centerCropSquare crops rectangular bitmap to square and compresses under 200 kB`() = runTest {
        val source = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val file = tempFolder.newFile("sample.jpg")
        FileOutputStream(file).use { out ->
            source.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        val square = compressor.centerCropSquare(source)
        assertEquals(600, square.width)
        assertEquals(600, square.height)

        val result = compressor.compress(Uri.fromFile(file).toString())

        assertTrue(result.isOk)
        assertTrue(result.value.isNotEmpty())
        assertTrue(result.value.size <= ProfileValidator.MAX_AVATAR_BYTES)
    }
}
