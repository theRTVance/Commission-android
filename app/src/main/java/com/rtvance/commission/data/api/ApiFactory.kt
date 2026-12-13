package com.rtvance.commission.data.api

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.rtvance.commission.data.model.ApiJson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit

/** The placeholder host is rewritten per request by HostInterceptor. */
fun buildApi(client: OkHttpClient): CommissionApi =
    Retrofit.Builder()
        .baseUrl("http://placeholder.invalid/api/")
        .client(client)
        .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(CommissionApi::class.java)
