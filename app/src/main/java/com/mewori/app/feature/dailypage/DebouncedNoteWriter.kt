package com.mewori.app.feature.dailypage

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class DebouncedNoteWriter(
    private val scope: CoroutineScope,
    private val debounceMillis: Long,
    private val persist: suspend (epochDay: Long, pageIndex: Int, text: String) -> Unit,
) {
    private val lock = Any()
    private val pending = LinkedHashMap<Pair<Long, Int>, String>()
    private val jobs = HashMap<Pair<Long, Int>, Job>()

    fun schedule(epochDay: Long, pageIndex: Int, text: String) {
        val key = epochDay to pageIndex
        synchronized(lock) {
            pending[key] = text
            jobs.remove(key)?.cancel()
            jobs[key] = scope.launch {
                delay(debounceMillis)
                val toPersist = synchronized(lock) {
                    jobs.remove(key)
                    pending.remove(key)
                }
                if (toPersist != null) {
                    persist(epochDay, pageIndex, toPersist)
                }
            }
        }
    }

    fun cancel(epochDay: Long, pageIndex: Int) {
        val key = epochDay to pageIndex
        synchronized(lock) {
            jobs.remove(key)?.cancel()
            pending.remove(key)
        }
    }

    fun flushAll(): Job? {
        val snapshot: List<Pair<Pair<Long, Int>, String>> = synchronized(lock) {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
            val items = pending.entries.map { it.key to it.value }
            pending.clear()
            items
        }
        if (snapshot.isEmpty()) return null
        return scope.launch {
            snapshot.forEach { (key, text) ->
                persist(key.first, key.second, text)
            }
        }
    }
}
