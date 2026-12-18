package com.example

import android.app.Application
import com.example.data.local.AppPreferences
import com.example.data.local.FluxDatabase
import com.example.download.DownloadRepository
import com.example.storage.StorageManagerHelper
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FluxPlayApp : Application() {

    override fun onCreate() {
        super.onCreate()
        com.example.download.YtDlpBridge.updateInBackground(this)
    }

    val okHttpClient: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(okhttp3.ConnectionPool(20, 5, TimeUnit.MINUTES))
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val database: FluxDatabase by lazy { FluxDatabase.getInstance(this) }
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val storageHelper: StorageManagerHelper by lazy { StorageManagerHelper(this) }
    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            context = this,
            dao = database.downloadDao(),
            storageHelper = storageHelper,
            okHttpClient = okHttpClient,
            preferences = preferences
        )
    }
}
