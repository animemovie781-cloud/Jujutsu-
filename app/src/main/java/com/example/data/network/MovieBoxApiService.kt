package com.example.data.network

import com.example.data.model.CaptionsResponse
import com.example.data.model.CatalogPageResponse
import com.example.data.model.DetailResponse
import com.example.data.model.DiagnosticsResponse
import com.example.data.model.EpisodesResponse
import com.example.data.model.HealthResponse
import com.example.data.model.HomeResponse
import com.example.data.model.SearchResponse
import com.example.data.model.SearchSuggestResponse
import com.example.data.model.StreamResponse
import com.example.data.model.StreamSourcesResponse
import com.example.data.model.VlcSourcesResponse
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

interface MovieBoxApiService {

    @GET("home")
    suspend fun getHome(): HomeResponse

    @GET("movies")
    suspend fun getMovies(
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 24,
        @Query("sort") sort: String = "RECOMMEND"
    ): CatalogPageResponse

    @GET("tv-series")
    suspend fun getTvSeries(
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 24,
        @Query("sort") sort: String = "RECOMMEND"
    ): CatalogPageResponse

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 20
    ): SearchResponse

    @GET("search/suggest")
    suspend fun searchSuggest(
        @Query("q") query: String
    ): SearchSuggestResponse

    @GET("detail/{subject_id}")
    suspend fun getDetail(
        @Path("subject_id") subjectId: String
    ): DetailResponse

    @GET("episodes/{subject_id}")
    suspend fun getEpisodes(
        @Path("subject_id") subjectId: String
    ): EpisodesResponse

    @GET("api/stream/{subject_id}")
    suspend fun getStreams(
        @Path("subject_id") subjectId: String,
        @Query("se") season: Int = 0,
        @Query("ep") episode: Int = 0,
        @Query("detail_path") detailPath: String? = null
    ): StreamResponse

    @GET("api/stream/{subject_id}/captions")
    suspend fun getCaptions(
        @Path("subject_id") subjectId: String,
        @Query("se") season: Int = 0,
        @Query("ep") episode: Int = 0,
        @Query("stream_id") streamId: String? = null
    ): CaptionsResponse

    @GET("api/stream/{subject_id}/sources")
    suspend fun getStreamSources(
        @Path("subject_id") subjectId: String,
        @Query("se") season: Int = 0,
        @Query("ep") episode: Int = 0,
        @Query("format") format: String = "all",
        @Query("quality") quality: Int? = null
    ): StreamSourcesResponse

    @GET("api/stream/{subject_id}/vlc")
    suspend fun getVlcSources(
        @Path("subject_id") subjectId: String,
        @Query("se") season: Int = 0,
        @Query("ep") episode: Int = 0
    ): VlcSourcesResponse

    @GET("api/stream/{subject_id}/diagnostics")
    suspend fun getStreamDiagnostics(
        @Path("subject_id") subjectId: String,
        @Query("se") season: Int = 0,
        @Query("ep") episode: Int = 0
    ): DiagnosticsResponse

    @GET("health")
    suspend fun getHealth(): HealthResponse
}

object MovieBoxApiClient {

    private class SafeRetryInterceptor(private val maxRetries: Int) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            var attempt = 0
            var lastException: IOException? = null

            while (attempt <= maxRetries) {
                try {
                    val response = chain.proceed(request)
                    // Retry only on transient 502/503/504 gateway errors for idempotent GETs
                    if (request.method == "GET" &&
                        response.code in listOf(502, 503, 504) &&
                        attempt < maxRetries
                    ) {
                        response.close()
                        attempt++
                        Thread.sleep(600L * attempt)
                        continue
                    }
                    return response
                } catch (e: IOException) {
                    lastException = e
                    if (attempt >= maxRetries || request.method != "GET") {
                        throw e
                    }
                    attempt++
                    try {
                        Thread.sleep(600L * attempt)
                    } catch (_: InterruptedException) {
                        throw e
                    }
                }
            }
            throw lastException ?: IOException("Unknown network error")
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(MovieBoxApiConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(MovieBoxApiConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(MovieBoxApiConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(SafeRetryInterceptor(MovieBoxApiConfig.MAX_RETRY_ATTEMPTS))
            .addInterceptor(logging)
            .build()
    }

    /**
     * Dedicated OkHttpClient for ExoPlayer OkHttpDataSource & subtitle fetches:
     * uses HTTP/2 + HTTP/1.1, TLS 1.3, redirects, and avoids logging binary video chunks.
     */
    val streamingOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val service: MovieBoxApiService by lazy {
        val gson = GsonBuilder()
            .setLenient()
            .create()

        Retrofit.Builder()
            .baseUrl(MovieBoxApiConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(MovieBoxApiService::class.java)
    }
}
