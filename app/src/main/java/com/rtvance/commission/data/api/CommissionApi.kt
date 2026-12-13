package com.rtvance.commission.data.api

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.LoginRequest
import com.rtvance.commission.data.model.LoginResponse
import com.rtvance.commission.data.model.MeResponse
import com.rtvance.commission.data.model.PingResponse
import com.rtvance.commission.data.model.PublicUser
import com.rtvance.commission.data.model.AdjustBody
import com.rtvance.commission.data.model.BalanceResponse
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.model.LedgerResponse
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.PendingExpense
import com.rtvance.commission.data.model.Statement
import com.rtvance.commission.data.model.UserBankResponse
import kotlinx.serialization.json.JsonObject
import retrofit2.http.DELETE
import retrofit2.http.PATCH
import com.rtvance.commission.data.model.CommentBody
import com.rtvance.commission.data.model.PredefinedResponse
import com.rtvance.commission.data.model.RejectBody
import com.rtvance.commission.data.model.RepeatingChore
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Streaming
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/** Paths are relative to a base ending in /api/ ; HostInterceptor swaps in the real server. */
interface CommissionApi {
    @GET("ping") suspend fun ping(): PingResponse
    @GET("auth/users") suspend fun users(): List<PublicUser>
    @POST("auth/login") suspend fun login(@Body body: LoginRequest): LoginResponse
    @POST("auth/logout") suspend fun logout(): PingResponse
    @GET("auth/me") suspend fun me(): MeResponse
    @GET("chores") suspend fun chores(
        @Query("status") status: String? = null,
        @Query("assignedUserId") assignedUserId: Int? = null,
        @Query("since_days") sinceDays: Int? = null,
    ): List<Chore>
    @GET("chores/{id}") suspend fun chore(@Path("id") id: Int): Chore
    @GET("chores/repeating") suspend fun repeating(): List<RepeatingChore>
    @GET("predefined") suspend fun predefined(): PredefinedResponse
    @GET("predefined/all") suspend fun predefinedAll(): List<com.rtvance.commission.data.model.PredefinedChore>
    @POST("predefined") suspend fun predefinedCreate(@Body body: JsonObject): ResponseBody
    @PATCH("predefined/{id}") suspend fun predefinedUpdate(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @DELETE("predefined/{id}") suspend fun predefinedDelete(@Path("id") id: Int): ResponseBody

    @GET("banking/family") suspend fun family(): List<FamilyBalance>
    @GET("banking/balance/{id}") suspend fun balance(@Path("id") id: Int): BalanceResponse
    @GET("banking/ledger/{id}") suspend fun ledger(@Path("id") id: Int): LedgerResponse
    @GET("banking/transaction/{id}") suspend fun transaction(@Path("id") id: Int): BankTransaction
    @PATCH("banking/punishment/{id}/amount") suspend fun editPunishmentAmount(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @GET("banking/pending-expenses") suspend fun pendingExpenses(): List<PendingExpense>
    @GET("banking/statements/{id}") suspend fun statements(@Path("id") id: Int): List<Statement>
    @Streaming @GET("banking/statements/{id}/{year}/{month}") suspend fun statementPdf(@Path("id") id: Int, @Path("year") year: Int, @Path("month") month: Int): ResponseBody
    @GET("users/{id}/bank") suspend fun userBank(@Path("id") id: Int): UserBankResponse
    @PUT("banking/expense/{id}/approve") suspend fun approveExpense(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @PUT("banking/expense/{id}/reject") suspend fun rejectExpense(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @PUT("banking/expense/{id}/reverse") suspend fun reverseExpense(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @PUT("banking/punishment/{id}/approve") suspend fun approvePunishment(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @PUT("banking/punishment/{id}/cancel") suspend fun cancelPunishment(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @PUT("banking/punishment/{id}/dispute") suspend fun disputePunishment(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @POST("banking/note/{id}") suspend fun addNote(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @Multipart @POST("banking/expense") suspend fun childExpense(@Part parts: List<MultipartBody.Part>): ResponseBody
    @Multipart @POST("banking/expense/parent") suspend fun parentExpense(@Part parts: List<MultipartBody.Part>): ResponseBody
    @Multipart @POST("banking/punishment") suspend fun punishment(@Part parts: List<MultipartBody.Part>): ResponseBody
    @GET("users") suspend fun manageUsers(): List<ManagedUser>
    @POST("users") suspend fun createUser(@Body body: JsonObject): ManagedUser
    @PATCH("users/{id}") suspend fun updateUser(@Path("id") id: Int, @Body body: JsonObject): ResponseBody

    @Multipart @POST("chores") suspend fun createChore(@Part parts: List<MultipartBody.Part>): ResponseBody
    @Multipart @POST("chores/{id}/replace") suspend fun replaceChore(@Path("id") id: Int, @Part parts: List<MultipartBody.Part>): ResponseBody
    @HTTP(method = "DELETE", path = "chores/{id}", hasBody = true) suspend fun deleteChore(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @POST("chores/{id}/approve") suspend fun approve(@Path("id") id: Int): ResponseBody
    @DELETE("chores/{id}/images/{imageId}") suspend fun deleteImage(@Path("id") id: Int, @Path("imageId") imageId: Int): ResponseBody
    @GET("chores/{id}/examples") suspend fun examples(@Path("id") id: Int): com.rtvance.commission.data.model.ExamplesResponse
    @PUT("chores/{id}/examples") suspend fun setExamples(@Path("id") id: Int, @Body body: com.rtvance.commission.data.model.ExamplesBody): com.rtvance.commission.data.model.ExamplesResponse
    @POST("chores/{id}/reject") suspend fun reject(@Path("id") id: Int, @Body body: RejectBody): ResponseBody
    @POST("chores/{id}/adjust-payment") suspend fun adjust(@Path("id") id: Int, @Body body: AdjustBody): ResponseBody
    @POST("chores/{id}/accept-adjustment") suspend fun acceptAdjustment(@Path("id") id: Int): ResponseBody
    @POST("chores/{id}/comment") suspend fun comment(@Path("id") id: Int, @Body body: CommentBody): ResponseBody

    @Multipart
    @POST("chores/{id}/submit")
    suspend fun submit(@Path("id") id: Int, @Part parts: List<MultipartBody.Part>): ResponseBody

    /** Parent-only: attach more images to an existing chore (markup overlays, promoted proof photos). */
    @Multipart
    @POST("chores/{id}/images")
    suspend fun addImages(@Path("id") id: Int, @Part parts: List<MultipartBody.Part>): ResponseBody

    // AI "create multiple chores from photos": detect (costs API credits server-side), then confirm what to create.
    @GET("chores/bulk-detect/status") suspend fun bulkStatus(): com.rtvance.commission.data.model.BulkStatus
    @PUT("chores/bulk-detect/tier") suspend fun bulkTier(@Body body: JsonObject): ResponseBody
    @Multipart @POST("chores/bulk-detect") suspend fun bulkDetect(@Part parts: List<MultipartBody.Part>): com.rtvance.commission.data.model.BulkDetection
    @POST("chores/bulk-confirm") suspend fun bulkConfirm(@Body body: JsonObject): List<com.rtvance.commission.data.model.BulkConfirmResult>

    @Multipart
    @POST("chores/predefined")
    suspend fun submitPredefined(@Part parts: List<MultipartBody.Part>): ResponseBody

    // Settings / admin tools (loosely typed: the PWA treats these as plain JSON too)
    @GET("users/{id}") suspend fun userDetail(@Path("id") id: Int): JsonObject
    @GET("admin/default-payday") suspend fun defaultPayday(): JsonObject
    @PUT("admin/default-payday") suspend fun setDefaultPayday(@Body body: JsonObject): JsonObject
    @POST("admin/trigger-job") suspend fun triggerJob(@Body body: JsonObject): JsonObject
    @GET("admin/storage-stats") suspend fun storageStats(): JsonObject
    @HTTP(method = "DELETE", path = "admin/purge-old-data/{days}") suspend fun purgeOldData(@Path("days") days: Int): JsonObject
    @GET("admin/chatterbox-status") suspend fun chatterboxStatus(): JsonObject
    @POST("admin/chatterbox-toggle") suspend fun chatterboxToggle(@Body body: JsonObject): JsonObject
    @POST("notifications/fcm-token") suspend fun registerDeviceToken(@Body body: JsonObject): ResponseBody
    @HTTP(method = "DELETE", path = "notifications/fcm-token", hasBody = true) suspend fun unregisterDeviceToken(@Body body: JsonObject): ResponseBody
    @POST("notifications/test") suspend fun testPush(@Body body: JsonObject): JsonObject
    @GET("sync/stamps") suspend fun syncStamps(@Header("If-None-Match") etag: String?): retrofit2.Response<JsonObject>
    @GET("notifications/summary") suspend fun notificationSummary(): JsonObject
    @GET("admin/uptime") suspend fun uptime(): JsonObject
    @GET("devices") suspend fun devices(): kotlinx.serialization.json.JsonArray
    @GET("devices/mine") suspend fun myDevices(): kotlinx.serialization.json.JsonArray
    @PATCH("devices/{id}") suspend fun renameDevice(@Path("id") id: Int, @Body body: JsonObject): ResponseBody
    @POST("devices/{id}/revoke") suspend fun revokeDevice(@Path("id") id: Int): ResponseBody
    @GET("chores/bulk-detect/status") suspend fun detectStatus(): JsonObject
    @PUT("chores/bulk-detect/tier") suspend fun setDetectTier(@Body body: JsonObject): ResponseBody
    @POST("chores/bulk-detect/reset-usage") suspend fun resetDetectUsage(): ResponseBody

    // Admin tab (AdminTab.jsx and its admin/* components)
    @GET("admin/health") suspend fun health(): JsonObject
    @POST("admin/restart-service") suspend fun restartService(@Body body: JsonObject): ResponseBody
    @POST("admin/restart-backend") suspend fun restartBackend(@Body body: JsonObject): ResponseBody
    @GET("admin/tts-model") suspend fun ttsModel(): JsonObject
    @PUT("admin/tts-model") suspend fun setTtsModel(@Body body: JsonObject): ResponseBody
    @GET("admin/tts-audition") suspend fun ttsAudition(): JsonObject
    @POST("admin/tts-audition/generate-turbo") suspend fun generateTurbo(@Body body: JsonObject): ResponseBody
    @GET("admin/time") suspend fun adminTime(): JsonObject
    @POST("admin/set-time") suspend fun setTime(@Body body: JsonObject): JsonObject
    @POST("admin/simulate-payday") suspend fun simulatePayday(): JsonObject
    @HTTP(method = "DELETE", path = "admin/test-data") suspend fun deleteTestData(): JsonObject
    @POST("admin/run-archive") suspend fun runArchive(@Body body: JsonObject): JsonObject
    @POST("admin/generate-statement") suspend fun generateStatement(@Body body: JsonObject): ResponseBody
    @POST("admin/seed-test-data") suspend fun seedTestData(@Body body: JsonObject): JsonObject
    @Streaming @GET("admin/export") suspend fun export(@Query("format") format: String): ResponseBody
    @GET("devices/requests") suspend fun deviceRequests(): kotlinx.serialization.json.JsonArray
    @POST("devices/requests/{id}/dismiss") suspend fun dismissDeviceRequest(@Path("id") id: Int): ResponseBody
    @POST("devices/approve/{id}") suspend fun approveDevice(@Path("id") id: Int, @Body body: JsonObject): JsonObject
    @POST("tts") suspend fun tts(@Body body: JsonObject): JsonObject
    @POST("tts/wake") suspend fun ttsWake(): ResponseBody
    @GET("tts/status") suspend fun ttsStatus(): JsonObject
    @GET("tts/submit-phrase-status") suspend fun submitPhraseStatus(@Query("text") text: String): JsonObject
    @POST("devices/request") suspend fun requestDevice(@Body body: JsonObject): JsonObject
    @GET("devices/poll/{token}") suspend fun pollDevice(@Path("token") token: String): JsonObject
    @Streaming @GET suspend fun raw(@retrofit2.http.Url url: String): ResponseBody
}
