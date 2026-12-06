package com.example.swipeclean

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val loading: Boolean = true,
    val queue: List<MediaFile> = emptyList(),
    val index: Int = 0,
    val trash: List<MediaFile> = emptyList(),   // marked for deletion, not yet deleted
) {
    val current: MediaFile? get() = queue.getOrNull(index)
    val next: MediaFile? get() = queue.getOrNull(index + 1)
    val trashBytes: Long get() = trash.sumOf { it.sizeBytes }
}

class SwipeViewModel(app: Application) : AndroidViewModel(app) {

    private data class Decision(val file: MediaFile, val delete: Boolean)

    private val repo = MediaRepository(app)
    private val prefs = app.getSharedPreferences("swipeclean", Context.MODE_PRIVATE)
    private val history = ArrayDeque<Decision>()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val kept = keptIds()
            // Items you already swiped right on never come back.
            val items = repo.load().filter { it.id.toString() !in kept }
            history.clear()
            _state.value = UiState(loading = false, queue = items)
        }
    }

    fun keep() {
        val file = _state.value.current ?: return
        addKept(file)
        history.addLast(Decision(file, delete = false))
        _state.update { it.copy(index = it.index + 1) }
    }

    fun markDelete() {
        val file = _state.value.current ?: return
        history.addLast(Decision(file, delete = true))
        _state.update { it.copy(trash = it.trash + file, index = it.index + 1) }
    }

    fun undo() {
        val d = history.removeLastOrNull() ?: return
        if (d.delete) {
            _state.update { s -> s.copy(trash = s.trash.filterNot { it.id == d.file.id }, index = s.index - 1) }
        } else {
            removeKept(d.file)
            _state.update { it.copy(index = it.index - 1) }
        }
    }

    /** From the review screen: change your mind about an item. */
    fun restoreFromTrash(file: MediaFile) {
        addKept(file)
        _state.update { s -> s.copy(trash = s.trash.filterNot { it.id == file.id }) }
    }

    /** Called once the system confirmed the trash request. */
    fun onTrashed() {
        history.clear()
        _state.update { it.copy(trash = emptyList()) }
    }

    private fun keptIds(): Set<String> = prefs.getStringSet(KEPT, emptySet()) ?: emptySet()

    private fun addKept(f: MediaFile) {
        prefs.edit().putStringSet(KEPT, keptIds().toMutableSet().apply { add(f.id.toString()) }).apply()
    }

    private fun removeKept(f: MediaFile) {
        prefs.edit().putStringSet(KEPT, keptIds().toMutableSet().apply { remove(f.id.toString()) }).apply()
    }

    private companion object {
        const val KEPT = "kept_ids"
    }
}
