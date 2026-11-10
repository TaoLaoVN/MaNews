package com.manews.app.data.api

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface MaNewsApiService {

    @GET("feed")
    suspend fun getFeed(
        @Query("category") category: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("lang") lang: String? = null
    ): FeedResponse

    @GET("articles/{id}")
    suspend fun getArticleDetail(
        @Path("id") id: String
    ): ArticleDto

    companion object {
        private const val BASE_URL = "https://manews-api.mahung09-12.workers.dev/"

        fun create(): MaNewsApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(logging)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MaNewsApiService::class.java)
        }
    }
}
