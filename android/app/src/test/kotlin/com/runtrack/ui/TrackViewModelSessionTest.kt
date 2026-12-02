package com.runtrack.ui

import com.runtrack.data.local.ActiveRunSession
import com.runtrack.data.local.RunDraft
import com.runtrack.data.local.ShoeDraft
import com.runtrack.data.local.TrackSnapshot
import com.runtrack.data.repository.TrackRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackViewModelSessionTest {
    @Test fun reloadAndOtherChangesPreserveActiveSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repository = object : TrackRepository {
                override suspend fun load() = TrackSnapshot()
                override suspend fun startSession(shoeId: String?) = ActiveRunSession("run-1", "2026-01-01T10:00")
                override suspend fun finishSession(session: ActiveRunSession, distanceKm: Double, durationSeconds: Int, notes: String?) = Unit
                override suspend fun saveShoe(draft: ShoeDraft, id: String?) = Unit
                override suspend fun deleteShoe(id: String) = Unit
                override suspend fun saveRun(draft: RunDraft, id: String?) = Unit
                override suspend fun deleteRun(id: String) = Unit
            }
            val model = TrackViewModel(repository)
            advanceUntilIdle()
            model.startSession(null)
            advanceUntilIdle()
            model.reload()
            advanceUntilIdle()
            assertEquals("run-1", model.state.value.activeSession?.sessionId)
            model.saveShoe(ShoeDraft(), null) {}
            advanceUntilIdle()
            assertEquals("run-1", model.state.value.activeSession?.sessionId)
            model.finishSession(1.0, 10, null) {}
            advanceUntilIdle()
            assertNull(model.state.value.activeSession)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
