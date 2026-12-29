package com.example.ridealert.data

import android.content.Context
import com.example.ridealert.BuildConfig
import com.example.ridealert.data.local.SessionManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

// --- Auth DTOs (matching Spring Boot /api/v1) ---
data class DriverLoginRequest(
    val companyId: String? = null,
    val employeeCode: String,
    val pin: String,
    val deviceIdentifier: String,
    val appVersion: String = BuildConfig.VERSION_NAME
)

data class DriverSummaryDto(
    val id: String,
    val companyId: String,
    val employeeCode: String,
    val name: String
)

data class DriverLoginResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val driver: DriverSummaryDto
)

data class RefreshRequest(val refreshToken: String)

data class TokenRefreshResponse(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long
)

data class DriverProfile(
    val id: String,
    val employeeCode: String,
    val name: String,
    val address: String?,
    val personalContact: String?,
    val emergencyContact: String?,
    val hasLicence: Boolean,
    val defaultVehicleType: String,
    val assignedVehicleId: String? = null,
    val assignedVehicleRegistrationNumber: String? = null,
    val assignedVehicleType: String? = null
)

// --- Trip & Event DTOs ---
data class TripCreateRequest(
    val clientTripId: String,
    val vehicleId: String? = null,
    val deviceIdentifier: String,
    val startTimestamp: String
)

data class TripCreateResponse(
    val id: String,
    val clientTripId: String,
    val status: String,
    val startTimestamp: String
)

data class EndTripRequest(val endTimestamp: String)

data class FatigueEventRequest(
    val clientEventId: String,
    val eventTimestamp: String,
    val fatigueLevel: String,
    val primarySignal: String,
    val lightCondition: String,
    val eyeClosureScore: Double? = null,
    val driftScore: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class FatigueEventResponse(
    val id: String,
    val clientEventId: String,
    val tripId: String,
    val fatigueLevel: String,
    val alertId: String?
)

data class BatchFatigueEventRequest(
    val deviceIdentifier: String,
    val events: List<FatigueEventRequest>
)

data class BatchSyncResponse(
    val syncLogId: String,
    val received: Int,
    val inserted: Int,
    val duplicatesSkipped: Int,
    val status: String
)

interface RideAlertApi {
    @POST("/api/v1/auth/driver/login")
    suspend fun loginDriver(@Body request: DriverLoginRequest): DriverLoginResponse

    @POST("/api/v1/auth/refresh")
    fun refreshSync(@Body request: RefreshRequest): retrofit2.Call<TokenRefreshResponse>

    @POST("/api/v1/auth/logout")
    suspend fun logout(@Body request: RefreshRequest)

    @GET("/api/v1/drivers/me")
    suspend fun getDriverProfile(@Header("Authorization") bearer: String? = null): DriverProfile

    @POST("/api/v1/trips")
    suspend fun startTrip(
        @Header("Authorization") bearer: String? = null,
        @Body request: TripCreateRequest
    ): TripCreateResponse

    @PATCH("/api/v1/trips/{tripId}/end")
    suspend fun endTrip(
        @Path("tripId") tripId: String,
        @Header("Authorization") bearer: String? = null,
        @Body request: EndTripRequest
    ): TripCreateResponse

    @POST("/api/v1/trips/{tripId}/fatigue-events")
    suspend fun reportFatigueEvent(
        @Path("tripId") tripId: String,
        @Header("Authorization") bearer: String? = null,
        @Body request: FatigueEventRequest
    ): FatigueEventResponse

    @POST("/api/v1/trips/{tripId}/fatigue-events/batch")
    suspend fun reportFatigueEventsBatch(
        @Path("tripId") tripId: String,
        @Header("Authorization") bearer: String? = null,
        @Body request: BatchFatigueEventRequest
    ): BatchSyncResponse
}

object ApiClient {

    private val clientLock = Any()
    private val refreshLock = Any()

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    @Volatile
    private var apiInstance: RideAlertApi? = null

    private val unauthApi: RideAlertApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RideAlertApi::class.java)
    }

    fun get(context: Context): RideAlertApi {
        return apiInstance ?: synchronized(clientLock) {
            apiInstance ?: buildClient(context.applicationContext).also { apiInstance = it }
        }
    }

    private fun buildClient(appContext: Context): RideAlertApi {
        val sessionManager = SessionManager(appContext)
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }

        // Always attach the latest access token dynamically when the request omits an explicit header.
        val authInterceptor = Interceptor { chain ->
            val req = chain.request()
            if (req.url.encodedPath.contains("/auth/") || req.header("Authorization") != null) {
                chain.proceed(req)
            } else {
                val token = sessionManager.getAuthToken()
                if (!token.isNullOrBlank()) {
                    chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
                } else {
                    chain.proceed(req)
                }
            }
        }

        val tokenAuthenticator = Authenticator { _: Route?, response: Response ->
            if (responseCount(response) >= 2 || response.request.url.encodedPath.contains("/auth/")) {
                return@Authenticator null
            }
            synchronized(refreshLock) {
                val currentToken = sessionManager.getAuthToken()
                val requestHeader = response.request.header("Authorization")
                // If another thread already refreshed the token, retry immediately with the new one.
                if (!currentToken.isNullOrBlank() && requestHeader != "Bearer $currentToken") {
                    return@Authenticator response.request.newBuilder()
                        .header("Authorization", "Bearer $currentToken")
                        .build()
                }

                val refreshToken = sessionManager.getRefreshToken() ?: return@Authenticator null
                val refreshed = try {
                    unauthApi.refreshSync(RefreshRequest(refreshToken)).execute()
                } catch (_: Exception) {
                    return@Authenticator null
                }

                if (!refreshed.isSuccessful) {
                    // Only clear local session on definitive auth rejection, never on transient 5xx/429.
                    if (refreshed.code() == 401 || refreshed.code() == 403) {
                        sessionManager.clearSession()
                        _sessionExpired.tryEmit(Unit)
                    }
                    return@Authenticator null
                }

                val body = refreshed.body() ?: return@Authenticator null
                sessionManager.saveAuthToken(body.accessToken)
                body.refreshToken?.let { sessionManager.saveRefreshToken(it) }
                response.request.newBuilder()
                    .header("Authorization", "Bearer ${body.accessToken}")
                    .build()
            }
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RideAlertApi::class.java)
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
