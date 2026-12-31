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
package com.savvasdalkitsis.uhuruphotos.app.share

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ShareUploadManifestTest {

    private val context = RuntimeEnvironment.getApplication()
    private val packageManager = context.packageManager

    private fun resolvesToShareUpload(action: String, mimeType: String) {
        val intent = Intent(action).apply {
            type = mimeType
            setPackage(context.packageName)
        }
        val matches = packageManager.queryIntentActivities(intent, 0)
        val match = matches.firstOrNull { it.activityInfo.name == ShareUploadActivity::class.java.name }

        assertTrue("Expected ShareUploadActivity for $action ($mimeType)", match != null)
        assertEquals("Upload to UhuruPhotos", match!!.loadLabel(packageManager).toString())
        assertEquals(ActivityInfo.LAUNCH_MULTIPLE, match.activityInfo.launchMode)
    }

    @Test
    fun `registers ShareUploadActivity for single and multiple media and file shares`() {
        resolvesToShareUpload(Intent.ACTION_SEND, "image/jpeg")
        resolvesToShareUpload(Intent.ACTION_SEND, "video/mp4")
        resolvesToShareUpload(Intent.ACTION_SEND, "application/pdf")
        resolvesToShareUpload(Intent.ACTION_SEND, "*/*")
        resolvesToShareUpload(Intent.ACTION_SEND_MULTIPLE, "image/*")
        resolvesToShareUpload(Intent.ACTION_SEND_MULTIPLE, "video/*")
        resolvesToShareUpload(Intent.ACTION_SEND_MULTIPLE, "*/*")
    }
}
