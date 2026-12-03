package com.lcdcode.moodcairns.ui.abc

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lcdcode.moodcairns.data.abc.AbcEntry
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class AbcJournalViewModel @Inject constructor(holder: MoodDatabaseHolder) : ViewModel() {
    val failed = MutableStateFlow(false)
    val entries = holder.database().abcEntryDao().observeAll()
        .catch { failed.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@HiltViewModel
class AbcEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    holder: MoodDatabaseHolder,
    clock: Clock,
) : ViewModel() {
    private val dao = holder.database().abcEntryDao()
    private val id = savedState.get<String>("abcId").orEmpty()
    val isNew = id.isEmpty()
    val draft = MutableStateFlow<AbcEntry?>(null)
    val failed = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    private var original: AbcEntry? = null

    init {
        viewModelScope.launch {
            try {
                original = if (isNew) AbcEntry(UUID.randomUUID().toString(), clock.millis()) else dao.find(id)
                draft.value = original
                failed.value = original == null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            }
        }
    }

    val hasChanges get() = draft.value != original

    fun edit(transform: (AbcEntry) -> AbcEntry) {
        if (!busy.value) draft.value = draft.value?.let(transform)
    }

    fun save(onFinished: () -> Unit) {
        val entry = draft.value ?: return
        if (!entry.hasContent()) return
        write(onFinished) {
            entry.validate()
            if (isNew) dao.insert(entry) else check(dao.update(entry) == 1)
            original = entry
        }
    }

    fun delete(onFinished: () -> Unit) = write(onFinished) { dao.delete(id) }

    private fun write(onFinished: () -> Unit, operation: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        failed.value = false
        viewModelScope.launch {
            try {
                operation()
                onFinished()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            } finally {
                busy.value = false
            }
        }
    }
}
