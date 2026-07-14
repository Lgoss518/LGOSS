package com.lgoss.streamapp.data

import android.content.Context
import com.lgoss.streamapp.*
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException
import java.io.IOException

class LGOSSRepository(private val context: Context, private val api: XtreamApiService) {
    private val db = LGOSSDatabase.get(context)
    private val dao = db.dao()

    fun getAllProfiles(): Flow<List<Profile>> = dao.getAllProfiles()
    suspend fun addProfile(profile: Profile) = dao.insertProfile(profile)
    suspend fun updateProfile(profile: Profile) = dao.updateProfile(profile)
    suspend fun removeProfile(profile: Profile) = dao.deleteProfile(profile)

    suspend fun getSeries(u: String, p: String): List<SeriesItem> {
        return try {
            api.getSeries(u, p).filter { !it.cover.isNullOrEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getSeriesCategories(u: String, p: String): List<CategoryItem> {
        return try {
            api.getSeriesCategories(u, p)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // Continue Watching logic
    fun getContinueWatching(profileId: Int): Flow<List<ContinueWatching>> = dao.getContinueWatching(profileId)
    suspend fun saveProgress(item: ContinueWatching) = dao.insertContinueWatching(item)

    // Favorites
    fun getFavorites(profileId: Int): Flow<List<Favorite>> = dao.getFavorites(profileId)
    suspend fun toggleFavorite(profileId: Int, mediaId: String, type: String) {
        // Logic to toggle
    }
}
