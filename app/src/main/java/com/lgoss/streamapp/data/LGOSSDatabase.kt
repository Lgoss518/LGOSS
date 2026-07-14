package com.lgoss.streamapp.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LGOSSDao {
    @Query("SELECT * FROM profiles")
    fun getAllProfiles(): Flow<List<Profile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: Profile)

    @Update
    suspend fun updateProfile(profile: Profile)

    @Delete
    suspend fun deleteProfile(profile: Profile)

    @Query("SELECT * FROM continue_watching WHERE profileId = :profileId ORDER BY lastUpdated DESC")
    fun getContinueWatching(profileId: Int): Flow<List<ContinueWatching>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContinueWatching(item: ContinueWatching)

    @Query("SELECT * FROM favorites WHERE profileId = :profileId")
    fun getFavorites(profileId: Int): Flow<List<Favorite>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: Favorite)

    @Delete
    suspend fun deleteFavorite(favorite: Favorite)

    // Download methods
    @Query("SELECT * FROM downloads ORDER BY downloadDate DESC")
    fun getAllDownloads(): Flow<List<DownloadItem>>

    @Query("SELECT * FROM downloads WHERE id = :streamId")
    suspend fun getDownloadById(streamId: String): DownloadItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(item: DownloadItem)

    @Update
    suspend fun updateDownload(item: DownloadItem)

    @Delete
    suspend fun deleteDownload(item: DownloadItem)

    @Query("UPDATE downloads SET status = :status, progress = :progress, downloadedSize = :downloaded, totalSize = :total, speed = :speed WHERE id = :id")
    suspend fun updateDownloadProgress(id: String, status: String, progress: Int, downloaded: Long, total: Long, speed: Long)

    @Query("UPDATE downloads SET status = :status WHERE id = :id")
    suspend fun updateDownloadStatus(id: String, status: String)
}

@Database(entities = [Profile::class, ContinueWatching::class, Favorite::class, DownloadItem::class], version = 3)
abstract class LGOSSDatabase : RoomDatabase() {
    abstract fun dao(): LGOSSDao

    companion object {
        @Volatile private var instance: LGOSSDatabase? = null
        fun get(context: Context): LGOSSDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, LGOSSDatabase::class.java, "lgoss_db")
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}
