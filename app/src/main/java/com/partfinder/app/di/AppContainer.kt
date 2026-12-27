package com.partfinder.app.di

import android.content.Context
import com.partfinder.app.BuildConfig
import com.partfinder.app.data.local.ApiCredentialsStore
import com.partfinder.app.data.local.PartFinderDatabase
import com.partfinder.app.data.mock.MockPartRepository
import com.partfinder.app.data.remote.DirectDigiKeyClient
import com.partfinder.app.data.remote.DirectMouserClient
import com.partfinder.app.data.remote.PartProxyApi
import com.partfinder.app.data.repository.DirectPartRepository
import com.partfinder.app.data.repository.LocalBomRepository
import com.partfinder.app.data.repository.ProxyPartRepository
import com.partfinder.app.data.repository.SwitchingPartRepository
import com.partfinder.app.domain.repository.BomRepository
import com.partfinder.app.domain.repository.PartRepository
import com.partfinder.app.ui.compare.CompareSelectionStore
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    val credentialsStore: ApiCredentialsStore by lazy {
        ApiCredentialsStore(context)
    }

    val database: PartFinderDatabase by lazy {
        PartFinderDatabase.build(context)
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        },
                    )
                }
            }
            .build()
    }

    private val proxyApi: PartProxyApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.PROXY_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PartProxyApi::class.java)
    }

    val directPartRepository: DirectPartRepository by lazy {
        DirectPartRepository(
            credentialsStore = credentialsStore,
            digiKeyClient = DirectDigiKeyClient(okHttpClient, json),
            mouserClient = DirectMouserClient(okHttpClient, json),
            cacheDao = database.componentCacheDao(),
        )
    }

    private val mockPartRepository: PartRepository by lazy {
        MockPartRepository()
    }

    private val proxyPartRepository: PartRepository by lazy {
        ProxyPartRepository(
            api = proxyApi,
            cacheDao = database.componentCacheDao(),
        )
    }

    val partRepository: PartRepository by lazy {
        SwitchingPartRepository(
            credentialsStore = credentialsStore,
            directRepository = directPartRepository,
            mockRepository = mockPartRepository,
            proxyRepository = proxyPartRepository,
        )
    }

    val bomRepository: BomRepository by lazy {
        LocalBomRepository(
            bomDao = database.bomDao(),
            componentCacheDao = database.componentCacheDao(),
        )
    }

    val compareSelectionStore: CompareSelectionStore by lazy {
        CompareSelectionStore(
            compareDao = database.compareDao(),
            componentCacheDao = database.componentCacheDao(),
        )
    }
}
