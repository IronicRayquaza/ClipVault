package com.clipvault.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ClipType { TEXT, IMAGE, LINK }

@Entity(tableName = "clipboard_items")
data class ClipboardItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val type: ClipType,

    // For TEXT/LINK this holds the content directly.
    // For IMAGE this holds a file path under internal storage.
    val content: String,

    val createdAt: Long = System.currentTimeMillis(),

    val pinned: Boolean = false,

    // Null = retained forever; otherwise epoch millis when this entry should be purged.
    val expiresAt: Long? = null,

    // Comma-separated tags (e.g. "Work,Personal,Notes")
    val tags: String = ""
)
