package com.novaminds.resqnova.data.remote

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Dynamic Retrofit client supporting Emulator (10.0.2.2), physical device LAN IP, and HTTPS deploy.
 */
object ApiClient {
    @Volatile
    private var cachedUrl: String? = null

    @Volatile
    private var cachedApi: ResQNovaApi? = null

    fun create(rawBaseUrl: String): ResQNovaApi {
        val normalized = rawBaseUrl.trim().trimEnd('/') + "/"
        val current = cachedApi
        if (current != null && cachedUrl == normalized) return current

        synchronized(this) {
            val recheck = cachedApi
            if (recheck != null && cachedUrl == normalized) return recheck

            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            val okHttp = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .addInterceptor(logger)
                .build()

            val api = Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttp)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ResQNovaApi::class.java)

            cachedUrl = normalized
            cachedApi = api
            return api
        }
    }
}
