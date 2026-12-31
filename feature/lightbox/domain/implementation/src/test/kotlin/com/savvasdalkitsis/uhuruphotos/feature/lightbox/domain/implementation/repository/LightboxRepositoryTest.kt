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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.implementation.repository

import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.people.domain.api.usecase.PeopleUseCase
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.date.api.DateDisplayer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import javax.inject.Singleton

class LightboxRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val queries = LightboxDetailsQueries(
        driver,
        LightboxDetails.Adapter(IntColumnAdapter, IntColumnAdapter),
    )

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `caption save waits for an in-flight details refresh`() = runTest {
        val hash = MediaItemHashModel(Md5Hash("hash1"), 1)
        val id = RemoteIdModel("remote-1", false, hash)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowRefreshToFinish = CompletableDeferred<Unit>()
        val remoteDetails = mockk<com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.entities.media.DbRemoteMediaItemDetails>(relaxed = true) {
            coEvery { userCaption } returns "stale caption"
        }
        val remoteMediaUseCase: RemoteMediaUseCase = mockk {
            coEvery { refreshDetailsNow("remote-1") } coAnswers {
                refreshStarted.complete(Unit)
                allowRefreshToFinish.await()
                Ok(Unit)
            }
            coEvery { observeRemoteMediaItemDetails("remote-1") } returns flowOf(remoteDetails)
            coEvery { saveCaption("remote-1", "new caption") } returns Ok(Unit)
        }
        val repository = LightboxRepository(
            remoteMediaUseCase = remoteMediaUseCase,
            localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true),
            userUseCase = mockk<UserUseCase>(relaxed = true),
            peopleUseCase = mockk<PeopleUseCase>(relaxed = true),
            lightboxDetailsQueries = queries,
            dateDisplayer = mockk<DateDisplayer>(relaxed = true),
        )

        val refresh = async { repository.refreshDetails(id, hash) }
        refreshStarted.await()
        val save = async { repository.saveCaption(id, hash, "new caption") }
        runCurrent()

        coVerify(exactly = 0) { remoteMediaUseCase.saveCaption("remote-1", "new caption") }

        allowRefreshToFinish.complete(Unit)
        refresh.await()
        save.await()

        assertEquals("new caption", queries.get("hash1").executeAsOne().userCaption)
    }

    @Test
    fun `is singleton scoped so per-photo locks are shared across callers`() {
        assertNotNull(LightboxRepository::class.java.getAnnotation(Singleton::class.java))
    }
}
