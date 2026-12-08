package com.example.spott.car

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.spott.map.GeoPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SavedCarState(
    val location: SavedCarLocation? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val choosing: Boolean = false,
    val adjusting: Boolean = false,
    val showingDetails: Boolean = false,
    val writeRevision: Int = 0
)

class SavedCarViewModel(private val repository: SavedCarRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val mutable = MutableStateFlow(SavedCarState(choosing = handle["choosingCar"] ?: false,
        adjusting = handle["adjustingCar"] ?: false, writeRevision = handle["carWriteRevision"] ?: 0))
    val state = mutable.asStateFlow()
    private var observation: Job? = null
    init { retry() }
    fun retry() {
        observation?.cancel()
        mutable.update { it.copy(loading = true, error = null) }
        observation = viewModelScope.launch {
            repository.observe().catch { e ->
                if (e is CancellationException) throw e
                mutable.update { it.copy(loading = false, error = "Could not read your parked car. Try again.") }
            }.collect { car -> mutable.update { it.copy(location = car, loading = false) } }
        }
    }
    fun begin(adjust: Boolean = false) {
        if (state.value.busy || state.value.loading || (adjust && state.value.location == null)) return
        handle["choosingCar"] = true
        handle["adjustingCar"] = adjust
        mutable.update { it.copy(choosing = true, adjusting = adjust, showingDetails = false, error = null) }
    }
    fun cancel() {
        if (state.value.busy) return
        handle["choosingCar"] = false
        handle["adjustingCar"] = false
        mutable.update { it.copy(choosing = false, adjusting = false, showingDetails = false, error = null) }
    }
    fun showDetails() { if (!state.value.busy) mutable.update { it.copy(showingDetails = true) } }
    fun confirm(point: GeoPoint) {
        if (!state.value.choosing || state.value.busy) return
        val adjusting = state.value.adjusting
        write {
            if (adjusting) check(repository.update(point)) { "Saved position no longer exists" }
            else repository.save(point)
        }
    }
    fun clear() { if (!state.value.busy) write { repository.clear() } }
    private fun write(action: suspend () -> Unit) {
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
                val revision = state.value.writeRevision + 1
                handle["carWriteRevision"] = revision
                mutable.update { it.copy(busy = false, writeRevision = revision) }
                cancel()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mutable.update { it.copy(busy = false, error = "Could not save this change. Your previous position is kept. Try again.") }
            }
        }
    }
}
