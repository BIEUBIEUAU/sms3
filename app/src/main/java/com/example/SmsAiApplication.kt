package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.SecureSettingsStore
import com.example.data.local.SmsHistoryRepository
import com.example.data.remote.GroqApiService
import com.example.data.remote.GroqRepository
import com.example.domain.AutoSmsSender
import com.example.domain.ConversationMemory
import com.example.domain.ReplyLoopGuard
import com.example.domain.SimSlotManager
import com.example.domain.SmsAssistantEngine
import com.example.domain.StatusNotificationHelper
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    // HTTPS-only client with no logging interceptor and no redirects so API keys never leak.
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(GroqApiService.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val groqApiService: GroqApiService = retrofit.create(GroqApiService::class.java)
    val groqRepository: GroqRepository = GroqRepository(groqApiService)

    val database: AppDatabase = AppDatabase.getInstance(application)
    val historyRepository: SmsHistoryRepository = SmsHistoryRepository(database.smsHistoryDao())
    val settingsStore: SecureSettingsStore = SecureSettingsStore(application, moshi)
    val loopGuard: ReplyLoopGuard = ReplyLoopGuard()
    val conversationMemory: ConversationMemory = ConversationMemory()
    val simSlotManager: SimSlotManager = SimSlotManager(application)
    val autoSmsSender: AutoSmsSender = AutoSmsSender(application, simSlotManager)
    val notificationHelper: StatusNotificationHelper = StatusNotificationHelper(application)

    val smsAssistantEngine: SmsAssistantEngine = SmsAssistantEngine(
        context = application,
        settingsStore = settingsStore,
        historyRepository = historyRepository,
        groqRepository = groqRepository,
        loopGuard = loopGuard,
        conversationMemory = conversationMemory,
        simSlotManager = simSlotManager,
        autoSmsSender = autoSmsSender,
        notificationHelper = notificationHelper
    )
}

class SmsAiApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.createChannel()
    }
}
