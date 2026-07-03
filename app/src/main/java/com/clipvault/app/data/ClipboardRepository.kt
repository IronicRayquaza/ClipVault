package com.clipvault.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Single entry point the IME and the main app both use to read/write clipboard history.
 * Retention policy lives here so it's enforced consistently regardless of caller.
 */
class ClipboardRepository(context: Context) {

    private val dao = AppDatabase.get(context).clipboardDao()

    // Defaults — wire these up to user-configurable settings (DataStore/SharedPreferences) later.
    var maxUnpinnedItems: Int = 200
    var defaultRetentionMillis: Long? = null // null = keep forever by default

    fun observeAll(): Flow<List<ClipboardItem>> = dao.observeAll()

    fun observeRecent(limit: Int = 50): Flow<List<ClipboardItem>> = dao.observeRecent(limit)

    fun search(query: String): Flow<List<ClipboardItem>> = dao.search(query)

    fun queryItems(
        query: String = "",
        typeFilter: ClipType? = null,
        pinnedFilter: Boolean? = null,
        tagFilter: String? = null,
        sortBy: String = "NEWEST"
    ): Flow<List<ClipboardItem>> = dao.queryItems(query, typeFilter, pinnedFilter, tagFilter, sortBy)

    fun observeAllTags(): Flow<List<String>> = dao.getAllTags().map { list ->
        list.flatMap { it.split(",") }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    suspend fun updateTags(id: Long, tags: String) = dao.updateTags(id, tags)

    suspend fun capture(type: ClipType, content: String) {
        if (content.isBlank()) return

        // Avoid duplicate back-to-back entries
        val existing = dao.findByContent(content)
        if (existing != null) return

        val expiresAt = defaultRetentionMillis?.let { System.currentTimeMillis() + it }

        dao.insert(
            ClipboardItem(
                type = type,
                content = content,
                expiresAt = expiresAt
            )
        )
        dao.purgeExpired()
        dao.trimToMax(maxUnpinnedItems)
    }

    suspend fun pin(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun clearUnpinned() = dao.clearAllUnpinned()
}
