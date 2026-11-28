package com.mori.memorymap.feature.search

import com.mori.memorymap.feature.memory.awake
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import java.io.File
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Recent searches (UI17 E1, owner decision): the last [limit] queries the user submitted or found something with, on
 * this device only (a file in Mori's storage), newest first, removable at once. A read failure is an empty list.
 */
class SearchHistory(private val file: File?, private val limit: Int = 8) {
    companion object {
        /** The history's file name in the app's files directory. */
        const val FILE_NAME = "search-history"
    }

    private val mutable = MutableStateFlow(read())
    val entries: StateFlow<List<String>> = mutable.asStateFlow()

    private fun read(): List<String> = try {
        file?.takeIf { it.isFile }?.readLines()?.map(String::trim)?.filter(String::isNotEmpty)?.take(limit).orEmpty()
    } catch (_: IOException) {
        emptyList()
    }

    @Synchronized
    fun add(query: String) {
        val entry = query.trim().take(MAX_QUERY_LENGTH).replace('\n', ' ')
        if (foldForSearch(entry).isEmpty()) return
        val next = (listOf(entry) + mutable.value.filterNot { foldForSearch(it) == foldForSearch(entry) }).take(limit)
        mutable.value = next
        write(next)
    }

    @Synchronized
    fun clear() {
        mutable.value = emptyList()
        write(emptyList())
    }

    private fun write(list: List<String>) {
        val target = file ?: return
        try {
            target.parentFile?.mkdirs()
            if (list.isEmpty()) target.delete() else target.writeText(list.joinToString("\n"))
        } catch (_: IOException) {
        }
    }
}

/** The search screen's state: what is typed, the ranked results and what to suggest. */
data class SearchUiState(
    val query: String = "",
    val outcome: SearchOutcome = SearchOutcome.Idle,
    val suggestions: List<String> = emptyList(),
)

/**
 * Support 29 Search 42:1694 over the memories saved on this device (UI17 E1: ranked, typo-tolerant, recent searches).
 * Results follow every keystroke and are computed off the main thread ([compute]); nothing leaves the device.
 */
class SearchViewModel(
    private val repository: MemoryRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    val history: SearchHistory = SearchHistory(null),
    compute: CoroutineDispatcher = Dispatchers.Default,
    /** UI17 E2: Search looks only through what the applied filter keeps (and says so). */
    private val shared: com.mori.memorymap.feature.map.SharedMemoryFilter = com.mori.memorymap.feature.map.SharedMemoryFilter(),
) : ViewModel(scope) {
    val filter: StateFlow<com.mori.memorymap.feature.map.MemoryFilter> = shared.applied

    fun clearFilter() = shared.clear()

    val query = TextFieldState()
    private val text = MutableStateFlow("")

    val ui: StateFlow<SearchUiState> = combine(repository.memories, text, shared.applied) { everything, q, applied ->
        val all = everything?.awake()
        val memories = all?.let { if (applied.isDefault) it else com.mori.memorymap.feature.map.applyFilter(it, applied) }
        val outcome = searchMemories(memories, q, zone)
        val empty = outcome is SearchOutcome.Idle || (outcome as? SearchOutcome.Results)?.memories?.isEmpty() == true
        SearchUiState(q, outcome, if (empty) searchSuggestions(memories, zone) else emptyList())
    }.flowOn(compute).stateIn(viewModelScope, SharingStarted.Eagerly, SearchUiState())

    /** The ranked outcome only (screens and tests that predate UI17 E1). */
    val state: StateFlow<SearchOutcome> = ui.map { it.outcome }.stateIn(viewModelScope, SharingStarted.Eagerly,
        SearchOutcome.Idle)

    init {
        viewModelScope.launch { snapshotFlow { query.text.toString() }.collect { text.value = it } }
    }

    /** IME "Tìm" or a result opened: the query joins the recent searches. */
    fun remember() {
        history.add(query.text.toString())
    }

    /** A recent search or a suggestion tapped: it becomes the query. */
    fun use(entry: String) {
        query.setTextAndPlaceCursorAtEnd(entry)
        text.value = entry
    }

    fun photo(memory: Memory): File? = repository.photo(memory)
}
