package com.clipvault.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipboardItem): Long

    @Update
    suspend fun update(item: ClipboardItem)

    // Pinned items first, then newest first
    @Query("SELECT * FROM clipboard_items ORDER BY pinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<ClipboardItem>>

    @Query("SELECT * FROM clipboard_items ORDER BY pinned DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ClipboardItem>>

    @Query("SELECT * FROM clipboard_items WHERE content LIKE '%' || :query || '%' ORDER BY createdAt DESC")
    fun search(query: String): Flow<List<ClipboardItem>>

    @Query("""
        SELECT * FROM clipboard_items 
        WHERE (content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%')
          AND (:typeFilter IS NULL OR type = :typeFilter)
          AND (:pinnedFilter IS NULL OR pinned = :pinnedFilter)
          AND (:tagFilter IS NULL OR tags LIKE '%' || :tagFilter || '%')
        ORDER BY 
          pinned DESC,
          CASE WHEN :sortBy = 'NEWEST' THEN createdAt END DESC,
          CASE WHEN :sortBy = 'OLDEST' THEN createdAt END ASC,
          CASE WHEN :sortBy = 'ALPHA' THEN content END ASC
    """)
    fun queryItems(
        query: String,
        typeFilter: ClipType?,
        pinnedFilter: Boolean?,
        tagFilter: String?,
        sortBy: String
    ): Flow<List<ClipboardItem>>

    @Query("UPDATE clipboard_items SET tags = :tags WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String)

    @Query("SELECT * FROM clipboard_items WHERE content = :content LIMIT 1")
    suspend fun findByContent(content: String): ClipboardItem?

    @Query("DELETE FROM clipboard_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clipboard_items WHERE pinned = 0 AND expiresAt IS NOT NULL AND expiresAt < :now")
    suspend fun purgeExpired(now: Long = System.currentTimeMillis())

    // Enforce a max history cap (e.g. keep last N unpinned items)
    @Query("""
        DELETE FROM clipboard_items WHERE id IN (
            SELECT id FROM clipboard_items WHERE pinned = 0
            ORDER BY createdAt DESC LIMIT -1 OFFSET :keepCount
        )
    """)
    suspend fun trimToMax(keepCount: Int)

    @Query("UPDATE clipboard_items SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("SELECT tags FROM clipboard_items WHERE tags != ''")
    fun getAllTags(): Flow<List<String>>

    @Query("DELETE FROM clipboard_items WHERE pinned = 0")
    suspend fun clearAllUnpinned()
}
