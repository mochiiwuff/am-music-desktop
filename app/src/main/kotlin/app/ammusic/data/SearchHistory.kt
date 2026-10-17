package app.ammusic.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MaxEntries = 12

class SearchHistory {
    private val prefs = Prefs("search")
    private val _entries = MutableStateFlow(prefs.string(Key)?.split('\n')?.filter { it.isNotBlank() }.orEmpty())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    fun add(query: String) {
        val clean = query.trim().replace('\n', ' ')
        if (clean.isEmpty()) return
        save((listOf(clean) + _entries.value.filterNot { it.equals(clean, ignoreCase = true) }).take(MaxEntries))
    }

    fun remove(query: String) = save(_entries.value - query)

    fun clear() = save(emptyList())

    private fun save(entries: List<String>) {
        _entries.value = entries
        prefs.put(Key, entries.joinToString("\n"))
    }

    private companion object {
        const val Key = "history"
    }
}
