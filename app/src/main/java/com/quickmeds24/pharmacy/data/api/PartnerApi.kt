package com.quickmeds24.pharmacy.data.api

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.quickmeds24.pharmacy.BuildConfig
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class PartnerEmailSendOtpRequest(
    @SerializedName("email") val email: String,
    @SerializedName("mode") val mode: String = "LOGIN",
    @SerializedName("pharmacyName") val pharmacyName: String? = null
)

data class PartnerEmailVerifyOtpRequest(
    @SerializedName("email") val email: String,
    @SerializedName("otp") val otp: String,
    @SerializedName("mode") val mode: String = "LOGIN"
)

data class PartnerEmailOtpOkResponse(
    @SerializedName("ok") val ok: Boolean,
    @SerializedName("email") val email: String? = null,
    @SerializedName("verified") val verified: Boolean = false,
    @SerializedName("message") val message: String? = null
)

data class PartnerLoginRequest(
    @SerializedName("phone") val phone: String,
    @SerializedName("password") val password: String
)

data class PartnerRegisterRequest(
    @SerializedName("pharmacyName") val pharmacyName: String,
    @SerializedName("branch") val branch: String,
    @SerializedName("ownerName") val ownerName: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("firebasePhoneIdToken") val firebasePhoneIdToken: String? = null,
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("drugLicenceNumber") val drugLicenceNumber: String,
    @SerializedName("address") val address: String,
    @SerializedName("city") val city: String = "Greater Noida",
    @SerializedName("state") val state: String = "Uttar Pradesh",
    @SerializedName("pincode") val pincode: String = "201310",
    @SerializedName("upiVpa") val upiVpa: String? = null,
    @SerializedName("latitude") val latitude: Double = 28.4731,
    @SerializedName("longitude") val longitude: Double = 77.5100
)

data class PartnerPharmacyDto(
    @SerializedName("id") val id: String,
    @SerializedName("partnerCode") val partnerCode: String,
    @SerializedName("name") val name: String,
    @SerializedName("branch") val branch: String,
    @SerializedName("address") val address: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("email") val email: String,
    @SerializedName("drugLicenceNumber") val drugLicenceNumber: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("isOnline") val isOnline: Boolean
)

data class PartnerAuthResponse(
    @SerializedName("accessToken") val accessToken: String,
    @SerializedName("refreshToken") val refreshToken: String,
    @SerializedName("pharmacy") val pharmacy: PartnerPharmacyDto
)

data class PartnerOrderItemDto(
    @SerializedName("name") val name: String,
    @SerializedName("quantity") val quantity: Int,
    @SerializedName("price") val price: Double
)

data class PartnerRiderDto(
    @SerializedName("statusName") val statusName: String,
    @SerializedName("stage") val stage: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("phone") val phone: String?,
    @SerializedName("vehicleNumber") val vehicleNumber: String?,
    @SerializedName("courierName") val courierName: String?,
    @SerializedName("pickupOtp") val pickupOtp: String?,
    @SerializedName("awbCode") val awbCode: String?,
    @SerializedName("lat") val lat: Double? = null,
    @SerializedName("lng") val lng: Double? = null
)

data class PartnerOrderDto(
    @SerializedName("requestId") val requestId: String,
    @SerializedName("requestStatus") val requestStatus: String,
    @SerializedName("waveNumber") val waveNumber: Int,
    @SerializedName("distanceKm") val distanceKm: Double,
    @SerializedName("remainingSeconds") val remainingSeconds: Int,
    @SerializedName("rejectionReason") val rejectionReason: String?,
    @SerializedName("orderId") val orderId: String,
    @SerializedName("orderCode") val orderCode: String,
    @SerializedName("orderStatus") val orderStatus: String,
    @SerializedName("paymentStatus") val paymentStatus: String,
    @SerializedName("totalAmount") val totalAmount: Double,
    @SerializedName("deliveryArea") val deliveryArea: String,
    @SerializedName("deliveryAddress") val deliveryAddress: String,
    @SerializedName("customerName") val customerName: String,
    @SerializedName("customerPhone") val customerPhone: String?,
    @SerializedName("items") val items: List<PartnerOrderItemDto>,
    @SerializedName("rider") val rider: PartnerRiderDto?
)

data class PartnerOrdersResponse(
    @SerializedName("pharmacy") val pharmacy: PartnerPharmacyDto,
    @SerializedName("orders") val orders: List<PartnerOrderDto>
)

data class PartnerToggleStatusRequest(
    @SerializedName("isOnline") val isOnline: Boolean
)

data class PartnerRejectRequest(
    @SerializedName("reason") val reason: String
)

data class PartnerRejectResponse(
    @SerializedName("ok") val ok: Boolean,
    @SerializedName("rejectedBy") val rejectedBy: String?,
    @SerializedName("forwardedTo") val forwardedTo: String?
)

data class RefreshRequest(
    @SerializedName("refreshToken") val refreshToken: String,
    @SerializedName("devicePlatform") val devicePlatform: String = "ANDROID_PHARMA"
)

data class RegisterDeviceTokenRequest(
    @SerializedName("fcmToken") val fcmToken: String,
    @SerializedName("deviceId") val deviceId: String? = null
)

data class LicenceUploadResponse(
    @SerializedName("ok") val ok: Boolean,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("url") val url: String
)

data class StockUploadResponse(
    @SerializedName("ok") val ok: Boolean,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("totalRows") val totalRows: Int,
    @SerializedName("importedCount") val importedCount: Int,
    @SerializedName("matchedWithPhotos") val matchedWithPhotos: Int,
    @SerializedName("skippedRows") val skippedRows: Int,
    @SerializedName("sampleItems") val sampleItems: List<String> = emptyList()
)

interface PartnerBackendApi {
    @POST("api/v1/partner/auth/login")
    suspend fun login(@Body request: PartnerLoginRequest): PartnerAuthResponse

    @POST("api/v1/partner/auth/email/send-otp")
    suspend fun sendEmailOtp(@Body request: PartnerEmailSendOtpRequest): PartnerEmailOtpOkResponse

    @POST("api/v1/partner/auth/email/verify-otp")
    suspend fun verifyEmailOtpLogin(@Body request: PartnerEmailVerifyOtpRequest): PartnerAuthResponse

    @POST("api/v1/partner/auth/email/verify-otp")
    suspend fun verifyEmailOtpRegister(@Body request: PartnerEmailVerifyOtpRequest): PartnerEmailOtpOkResponse

    @POST("api/v1/partner/auth/register")
    suspend fun register(@Body request: PartnerRegisterRequest): PartnerAuthResponse

    @GET("api/v1/partner/orders")
    suspend fun getOrders(): PartnerOrdersResponse

    @PATCH("api/v1/partner/status")
    suspend fun toggleOnline(@Body body: PartnerToggleStatusRequest): Map<String, Any>

    @POST("api/v1/partner/order-requests/{id}/accept")
    suspend fun acceptOrder(@Path("id") requestId: String): Map<String, Any>

    @POST("api/v1/partner/order-requests/{id}/reject")
    suspend fun rejectOrder(
        @Path("id") requestId: String,
        @Body body: PartnerRejectRequest
    ): PartnerRejectResponse

    @POST("api/v1/partner/device-token")
    suspend fun registerDeviceToken(@Body body: RegisterDeviceTokenRequest): Map<String, Any>

    @POST("api/v1/partner/test-push")
    suspend fun sendTestPush(): Map<String, Any>

    @Multipart
    @POST("api/v1/partner/licence-upload")
    suspend fun uploadLicence(@Part file: MultipartBody.Part): LicenceUploadResponse

    @Multipart
    @POST("api/v1/partner/inventory/upload")
    suspend fun uploadStockSheet(@Part file: MultipartBody.Part): StockUploadResponse
}

object PartnerApiClient {
    private val gson = Gson()
    private val lock = Any()

    private val bareClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request()
        val path = req.url.encodedPath
        val isPublic = path.endsWith("/partner/auth/login") ||
            path.endsWith("/partner/auth/register") ||
            path.endsWith("/partner/auth/email/send-otp") ||
            path.endsWith("/partner/auth/email/verify-otp") ||
            path.endsWith("/auth/refresh")
        val token = if (!isPublic) PartnerTokenManager.accessToken else null
        val updated = if (!token.isNullOrBlank()) {
            req.newBuilder().header("Authorization", "Bearer $token").build()
        } else req
        chain.proceed(updated)
    }

    private val authenticator = Authenticator { _: Route?, response: Response ->
        if (response.request.url.encodedPath.contains("/auth/")) return@Authenticator null
        synchronized(lock) {
            val refresh = PartnerTokenManager.refreshToken ?: return@Authenticator null
            return@Authenticator try {
                val payload = gson.toJson(RefreshRequest(refresh))
                val r = Request.Builder()
                    .url("${ApiConfig.apiBaseUrl}api/v1/auth/refresh")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                bareClient.newCall(r).execute().use { res ->
                    if (!res.isSuccessful) {
                        PartnerTokenManager.clear()
                        return@Authenticator null
                    }
                    val map = gson.fromJson(res.body?.string() ?: "{}", Map::class.java)
                    val newAccess = map["accessToken"] as? String ?: return@Authenticator null
                    val newRefresh = map["refreshToken"] as? String ?: refresh
                    PartnerTokenManager.saveSession(
                        accessToken = newAccess,
                        refreshToken = newRefresh,
                        pharmacyId = PartnerTokenManager.pharmacyId ?: "",
                        pharmacyName = PartnerTokenManager.pharmacyName ?: "",
                        pharmacyBranch = PartnerTokenManager.pharmacyBranch ?: "",
                        pharmacyPhone = PartnerTokenManager.pharmacyPhone ?: ""
                    )
                    response.request.newBuilder().header("Authorization", "Bearer $newAccess").build()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val api: PartnerBackendApi by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(authenticator)
            .addInterceptor(logging)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(ApiConfig.apiBaseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PartnerBackendApi::class.java)
    }
}

