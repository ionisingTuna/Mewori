package com.mewori.app.feature.dailypage

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class DebouncedNoteWriter(
    private val scope: CoroutineScope,
    private val debounceMillis: Long,
    private val persist: suspend (epochDay: Long, pageIndex: Int, text: String) -> Unit,
) {
    private val lock = Any()
    private val persistMutex = Mutex()
    private val pending = LinkedHashMap<Pair<Long, Int>, Pair<Long, String>>()
    private val jobs = HashMap<Pair<Long, Int>, Job>()
    private val latestVersion = HashMap<Pair<Long, Int>, Long>()
    private var versionCounter = 0L

    fun schedule(epochDay: Long, pageIndex: Int, text: String) {
        val key = epochDay to pageIndex
        synchronized(lock) {
            val ver = ++versionCounter
            latestVersion[key] = ver
            pending[key] = ver to text
            jobs.remove(key)?.cancel()
            jobs[key] = scope.launch {
                delay(debounceMillis)
                val toPersist = synchronized(lock) {
                    jobs.remove(key)
                    pending.remove(key)
                }
                if (toPersist != null) {
                    persistIfLatest(epochDay, pageIndex, toPersist.first, toPersist.second)
                }
            }
        }
    }

    fun persistImmediately(epochDay: Long, pageIndex: Int, text: String): Job {
        val key = epochDay to pageIndex
        val ver = synchronized(lock) {
            val nextVer = ++versionCounter
            latestVersion[key] = nextVer
            jobs.remove(key)?.cancel()
            pending.remove(key)
            nextVer
        }
        return scope.launch {
            persistIfLatest(epochDay, pageIndex, ver, text)
        }
    }

    fun cancel(epochDay: Long, pageIndex: Int) {
        val key = epochDay to pageIndex
        synchronized(lock) {
            latestVersion[key] = ++versionCounter
            jobs.remove(key)?.cancel()
            pending.remove(key)
        }
    }

    fun flushAll(): Job? {
        val snapshot: List<Triple<Pair<Long, Int>, Long, String>> = synchronized(lock) {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
            val items = pending.entries.map { Triple(it.key, it.value.first, it.value.second) }
            pending.clear()
            items
        }
        if (snapshot.isEmpty()) return null
        return scope.launch {
            snapshot.forEach { (key, ver, text) ->
                persistIfLatest(key.first, key.second, ver, text)
            }
        }
    }

    private suspend fun persistIfLatest(
        epochDay: Long,
        pageIndex: Int,
        version: Long,
        text: String,
    ) {
        val key = epochDay to pageIndex
        persistMutex.withLock {
            val stillCurrent = synchronized(lock) { latestVersion[key] == version }
            if (!stillCurrent) return
            persist(epochDay, pageIndex, text)
        }
    }
}
