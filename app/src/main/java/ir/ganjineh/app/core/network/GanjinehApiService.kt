package ir.ganjineh.app.core.network

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface GanjinehApiService {

    @GET("api/v1/health")
    suspend fun getHealth(): ApiResponse<HealthDto>

    @GET("api/v1/properties")
    suspend fun getProperties(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("transactionType") transactionType: String? = null,
        @Query("minPrice") minPrice: Long? = null,
        @Query("maxPrice") maxPrice: Long? = null,
        @Query("minArea") minArea: Int? = null,
        @Query("maxArea") maxArea: Int? = null,
        @Query("bedrooms") bedrooms: Int? = null,
        @Query("neighborhood") neighborhood: String? = null,
        @Query("sort") sort: String = "NEWEST",
    ): ApiResponse<PaginatedPropertiesDto>

    @GET("api/v1/properties/featured")
    suspend fun getFeaturedProperties(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 10,
    ): ApiResponse<PaginatedPropertiesDto>

    @GET("api/v1/properties/latest")
    suspend fun getLatestProperties(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 10,
    ): ApiResponse<PaginatedPropertiesDto>

    @GET("api/v1/properties/{id}")
    suspend fun getPropertyById(
        @Path("id") id: String,
    ): ApiResponse<PropertyRemoteDto>

    @GET("api/v1/neighborhoods")
    suspend fun getNeighborhoods(): ApiResponse<List<NeighborhoodRemoteDto>>

    @GET("api/v1/search")
    suspend fun searchProperties(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("transactionType") transactionType: String? = null,
        @Query("minPrice") minPrice: Long? = null,
        @Query("maxPrice") maxPrice: Long? = null,
        @Query("minArea") minArea: Int? = null,
        @Query("maxArea") maxArea: Int? = null,
        @Query("bedrooms") bedrooms: Int? = null,
        @Query("neighborhood") neighborhood: String? = null,
        @Query("sort") sort: String = "NEWEST",
    ): ApiResponse<PaginatedPropertiesDto>

    @POST("api/v1/ai/interpret")
    suspend fun interpretQuery(
        @Body request: AiInterpretRequestDto,
    ): ApiResponse<AiInterpretationDto>

    @POST("api/v1/ai/refine")
    suspend fun refineQuery(
        @Body request: AiInterpretRequestDto,
    ): ApiResponse<AiInterpretationDto>

    @POST("api/v1/ai/explain")
    suspend fun explainProperties(
        @Body request: AiExplainRequestDto,
    ): ApiResponse<AiExplainResponseDto>

    // --- Auth & User ---

    @POST("api/v1/auth/register")
    suspend fun register(@Body request: RegisterRequestDto): ApiResponse<AuthSessionDto>

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequestDto): ApiResponse<AuthSessionDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Header("Authorization") bearer: String): ApiResponse<Map<String, Boolean>>

    @POST("api/v1/auth/refresh")
    suspend fun refreshSession(@Body request: RefreshRequestDto): ApiResponse<AuthSessionDto>

    @POST("api/v1/auth/refresh")
    fun refreshSessionCall(@Body request: RefreshRequestDto): Call<ApiResponse<AuthSessionDto>>

    @GET("api/v1/profile")
    suspend fun getProfile(@Header("Authorization") bearer: String): ApiResponse<AuthUserDto>

    @PATCH("api/v1/profile")
    suspend fun updateProfile(
        @Header("Authorization") bearer: String,
        @Body request: UpdateProfileRequestDto,
    ): ApiResponse<AuthUserDto>

    @DELETE("api/v1/profile")
    suspend fun deleteProfile(@Header("Authorization") bearer: String): ApiResponse<Map<String, Boolean>>

    @POST("api/v1/guest/migrate")
    suspend fun migrateGuestData(
        @Header("Authorization") bearer: String,
        @Body request: GuestMigrateRequestDto,
    ): ApiResponse<GuestMigrateResponseDto>

    @GET("api/v1/favorites")
    suspend fun getRemoteFavorites(@Header("Authorization") bearer: String): ApiResponse<RemoteFavoritesDto>

    @POST("api/v1/favorites")
    suspend fun addRemoteFavorite(
        @Header("Authorization") bearer: String,
        @Body request: AddFavoriteRequestDto,
    ): ApiResponse<Map<String, Boolean>>

    @DELETE("api/v1/favorites/{propertyId}")
    suspend fun removeRemoteFavorite(
        @Header("Authorization") bearer: String,
        @Path("propertyId") propertyId: String,
    ): ApiResponse<Map<String, Boolean>>

    @GET("api/v1/saved-searches")
    suspend fun getRemoteSavedSearches(
        @Header("Authorization") bearer: String,
    ): ApiResponse<List<RemoteSavedSearchDto>>

    @POST("api/v1/saved-searches")
    suspend fun createRemoteSavedSearch(
        @Header("Authorization") bearer: String,
        @Body request: CreateSavedSearchRequestDto,
    ): ApiResponse<Map<String, RemoteSavedSearchDto>>

    @PATCH("api/v1/saved-searches/{id}")
    suspend fun updateRemoteSavedSearch(
        @Header("Authorization") bearer: String,
        @Path("id") id: String,
        @Body request: UpdateSavedSearchRequestDto,
    ): ApiResponse<RemoteSavedSearchDto>

    @DELETE("api/v1/saved-searches/{id}")
    suspend fun deleteRemoteSavedSearch(
        @Header("Authorization") bearer: String,
        @Path("id") id: String,
    ): ApiResponse<Map<String, Boolean>>

    @POST("api/v1/devices/register")
    suspend fun registerDevice(
        @Header("Authorization") bearer: String,
        @Body request: RegisterDeviceRequestDto,
    ): ApiResponse<RegisterDeviceResponseDto>

    @GET("api/v1/notification-preferences")
    suspend fun getNotificationPreferences(
        @Header("Authorization") bearer: String,
    ): ApiResponse<NotificationPreferencesDto>

    @PUT("api/v1/notification-preferences")
    suspend fun updateNotificationPreferences(
        @Header("Authorization") bearer: String,
        @Body request: NotificationPreferencesDto,
    ): ApiResponse<NotificationPreferencesDto>

    @GET("api/v1/notifications")
    suspend fun getNotifications(
        @Header("Authorization") bearer: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
    ): ApiResponse<NotificationsListDto>

    @PATCH("api/v1/notifications/{id}/read")
    suspend fun markNotificationRead(
        @Header("Authorization") bearer: String,
        @Path("id") id: String,
    ): ApiResponse<Map<String, Boolean>>

    @POST("api/v1/notifications/read-all")
    suspend fun markAllNotificationsRead(
        @Header("Authorization") bearer: String,
    ): ApiResponse<Map<String, Boolean>>

    @DELETE("api/v1/notifications/{id}")
    suspend fun deleteNotification(
        @Header("Authorization") bearer: String,
        @Path("id") id: String,
    ): ApiResponse<Map<String, Boolean>>
}
