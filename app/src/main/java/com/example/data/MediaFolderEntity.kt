package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_folders")
data class MediaFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val audioCount: Int = 0,
    val videoCount: Int = 0,
    val lastScannedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
) {
    val totalCount: Int
        get() = audioCount + videoCount
}
