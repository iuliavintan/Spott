package com.example.spott.car

import androidx.lifecycle.SavedStateHandle
import com.example.spott.map.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SavedCarViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun teardown() { Dispatchers.resetMain() }

    @Test fun cancellingSelectionNeverChangesStoredMarker() = runTest(dispatcher) {
        val repository = MemoryCarRepository()
        val original = SavedCarLocation(GeoPoint(45.0, 21.0), 1000, 1000)
        repository.row.value = original
        val model = SavedCarViewModel(repository, SavedStateHandle())
        runCurrent()
        model.begin(true)
        model.cancel()
        model.confirm(GeoPoint(46.0, 22.0))
        runCurrent()
        assertEquals(original, model.state.value.location)
        assertFalse(model.state.value.choosing)
    }

    @Test fun confirmationAndRepositoryChangesSynchronizeTheCarMarker() = runTest(dispatcher) {
        val repository = MemoryCarRepository()
        val model = SavedCarViewModel(repository, SavedStateHandle())
        runCurrent()
        model.begin()
        assertNull(model.state.value.location)
        model.confirm(GeoPoint(45.0, 21.0))
        runCurrent()
        assertEquals(GeoPoint(45.0, 21.0), model.state.value.location!!.point)
        assertFalse(model.state.value.choosing)
        model.begin(true)
        model.confirm(GeoPoint(46.0, 22.0))
        runCurrent()
        assertEquals(SavedCarLocation(GeoPoint(46.0, 22.0), 1000, 2000), model.state.value.location)
        repository.clear()
        runCurrent()
        assertNull(model.state.value.location)
    }

    @Test fun failedWriteKeepsSelectionAndRetryCanSucceed() = runTest(dispatcher) {
        val repository = MemoryCarRepository()
        val model = SavedCarViewModel(repository, SavedStateHandle())
        runCurrent()
        model.begin()
        repository.failWrite = true
        model.confirm(GeoPoint(45.0, 21.0))
        runCurrent()
        assertTrue(model.state.value.choosing)
        assertNotNull(model.state.value.error)
        assertNull(model.state.value.location)
        repository.failWrite = false
        model.confirm(GeoPoint(45.0, 21.0))
        runCurrent()
        assertNull(model.state.value.error)
        assertNotNull(model.state.value.location)
    }

    @Test fun beginningAdjustmentWithoutASavedCarIsIgnored() = runTest(dispatcher) {
        val model = SavedCarViewModel(MemoryCarRepository(), SavedStateHandle())
        runCurrent()
        model.begin(true)
        assertFalse(model.state.value.choosing)
    }

    @Test fun completedWriteCanBeRecognizedAfterCompositionRecreation() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val repository = MemoryCarRepository()
        val model = SavedCarViewModel(repository, handle)
        runCurrent()
        model.begin()
        model.confirm(GeoPoint(45.0, 21.0))
        runCurrent()
        val restored = SavedCarViewModel(repository, SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        assertEquals(1, restored.state.value.writeRevision)
    }
}

private class MemoryCarRepository : SavedCarRepository {
    var failWrite = false
    val row = MutableStateFlow<SavedCarLocation?>(null)
    override fun observe() = row
    override suspend fun save(point: GeoPoint) {
        check(!failWrite)
        row.value = SavedCarLocation(point, 1000, 1000)
    }
    override suspend fun update(point: GeoPoint): Boolean {
        val current = row.value ?: return false
        row.value = current.copy(point = point, updatedAt = 2000)
        return true
    }
    override suspend fun clear() { row.value = null }
}
