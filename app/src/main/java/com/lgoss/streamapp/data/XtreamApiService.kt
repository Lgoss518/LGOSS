package com.lgoss.streamapp.data

import com.lgoss.streamapp.*
import retrofit2.http.GET
import retrofit2.http.Query

interface XtreamApiService {
    @GET("player_api.php") suspend fun getSeries(@Query("username") u: String, @Query("password") p: String, @Query("action") a: String = "get_series"): List<SeriesItem>
    @GET("player_api.php") suspend fun getSeriesInfo(@Query("username") u: String, @Query("password") p: String, @Query("series_id") id: Int, @Query("action") a: String = "get_series_info"): SeriesInfoResponse
    @GET("player_api.php") suspend fun getSeriesCategories(@Query("username") u: String, @Query("password") p: String, @Query("action") a: String = "get_series_categories"): List<CategoryItem>
    @GET("player_api.php") suspend fun getLiveCategories(@Query("username") u: String, @Query("password") p: String, @Query("action") a: String = "get_live_categories"): List<LiveCategory>
    @GET("player_api.php") suspend fun getLiveChannels(@Query("username") u: String, @Query("password") p: String, @Query("action") a: String = "get_live_streams"): List<LiveChannel>
}
