package com.lgoss.streamapp.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.room.*

@Entity(tableName = "profiles")
@Immutable
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val avatarUrl: String? = null,
    val isKid: Boolean = false
)

@Entity(tableName = "continue_watching", primaryKeys = ["profileId", "mediaId"])
@Stable
data class ContinueWatching(
    val profileId: Int,
    val mediaId: String,
    val title: String,
    val poster: String?,
    val position: Long,
    val duration: Long,
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorites", primaryKeys = ["profileId", "mediaId"])
@Immutable
data class Favorite(
    val profileId: Int,
    val mediaId: String,
    val type: String // "movie" or "series"
)

@Entity(tableName = "downloads")
@Stable
data class DownloadItem(
    @PrimaryKey val id: String, // streamId
    val title: String,
    val poster: String?,
    val extension: String,
    val type: String, // "movie" or "series"
    val filePath: String? = null,
    val progress: Int = 0,
    val status: String = "PENDING", // "PENDING", "DOWNLOADING", "PAUSED", "COMPLETED", "FAILED"
    val totalSize: Long = 0,
    val downloadedSize: Long = 0,
    val speed: Long = 0, // bytes/sec
    val downloadDate: Long = System.currentTimeMillis()
)
