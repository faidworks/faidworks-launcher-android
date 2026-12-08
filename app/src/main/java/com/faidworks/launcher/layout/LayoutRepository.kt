package com.faidworks.launcher.layout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Stores the home screen layout. Lives as long as the process, so saves outlive the activity. */
class LayoutRepository(private val dao: HomeItemDao) {
    private val pending = Channel<List<HomeItem>>(Channel.CONFLATED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (items in pending) dao.replaceAll(items)
        }
    }

    suspend fun load(): List<HomeItem> = dao.all()

    /** Saves in the background, in order. Only the newest of several waiting layouts is written. */
    fun save(items: List<HomeItem>) {
        pending.trySend(items)
    }
}
