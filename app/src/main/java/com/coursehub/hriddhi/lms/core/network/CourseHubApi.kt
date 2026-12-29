package com.coursehub.hriddhi.lms.core.network

import com.coursehub.hriddhi.lms.data.model.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

interface CourseHubApi {

    @GET("api/auth/session")
    suspend fun checkDeviceSession(): DeviceSessionCheckResponse

    @POST("api/auth/session")
    suspend fun claimDeviceSession(@Body body: DeviceSessionRequest): DeviceSessionClaimResponse

    @DELETE("api/auth/session")
    suspend fun clearDeviceSession(): OkResponse

    @POST("api/auth/login-event")
    suspend fun recordLoginEvent(@Body body: LoginEventRequest): OkResponse

    @POST("api/auth/telemetry-sync")
    suspend fun syncAuthTelemetry(@Body body: TelemetrySyncRequest): OkResponse

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): OkResponse

    @GET("api/enrollments/request")
    suspend fun getMyEnrollmentRequests(): MyEnrollmentRequestsResponse

    @POST("api/enrollments/request")
    suspend fun requestEnrollment(@Body body: EnrollmentRequestPayload): EnrollmentRequestResponse

    @GET("api/documents/{docId}/access")
    suspend fun getDocumentSignedAccess(@Path("docId") docId: String): DocumentAccessResponse

    @GET("api/chat/messages")
    suspend fun getChatMessages(
        @Query("conversationId") conversationId: String,
        @Query("before") before: String? = null,
        @Query("limit") limit: Int = 50
    ): ChatMessagesResponse

    @POST("api/chat/messages")
    suspend fun sendChatMessage(@Body body: SendMessageRequest): SendMessageResponse

    @Multipart
    @POST("api/chat/upload")
    suspend fun uploadChatAttachment(
        @Part file: MultipartBody.Part,
        @Part("conversationId") conversationId: RequestBody
    ): UploadPathResponse

    @GET("api/progress")
    suspend fun getStudentNotes(
        @Query("courseId") courseId: String,
        @Query("lessonId") lessonId: String? = null
    ): StudentNotesResponse

    @POST("api/progress")
    suspend fun syncLessonProgress(@Body body: ProgressRequest): ProgressResponse

    @PUT("api/progress")
    suspend fun saveStudentNote(@Body body: SaveNoteRequest): SaveNoteResponse

    @DELETE("api/progress")
    suspend fun deleteStudentNote(@Query("noteId") noteId: String): OkResponse

    @POST("api/security/event")
    suspend fun logSecurityEvent(@Body body: SecurityEventRequest): OkResponse

    @POST("api/notifications/device-token")
    suspend fun registerDeviceToken(@Body body: DeviceTokenRequest): OkResponse

    @HTTP(method = "DELETE", path = "api/notifications/device-token", hasBody = true)
    suspend fun removeDeviceToken(@Body body: DeviceTokenRequest): OkResponse

    @GET("api/admin/students")
    suspend fun getAdminStudents(): AdminStudentsResponse

    @GET("api/admin/students")
    suspend fun getAdminStudentDetail(@Query("detailUserId") detailUserId: String): AdminStudentDetailResponse

    @POST("api/admin/students")
    suspend fun performStudentAction(@Body body: AdminStudentActionRequest): OkResponse

    @GET("api/admin/courses")
    suspend fun getAdminCourses(): AdminCoursesResponse

    @POST("api/admin/courses")
    suspend fun performCourseAction(@Body body: AdminCourseActionRequest): OkResponse

    @GET("api/admin/enrollments")
    suspend fun getAdminEnrollments(): AdminEnrollmentsResponse

    @POST("api/admin/enrollments")
    suspend fun saveEnrollment(@Body body: AdminEnrollmentRequest): OkResponse

    @GET("api/admin/documents")
    suspend fun getAdminDocuments(): AdminDocumentsResponse

    @Multipart
    @POST("api/admin/documents")
    suspend fun uploadAdminDocument(
        @Part file: MultipartBody.Part,
        @Part("courseId") courseId: RequestBody,
        @Part("title") title: RequestBody,
        @Part("category") category: RequestBody,
        @Part("allowDownload") allowDownload: RequestBody,
        @Part("isHidden") isHidden: RequestBody? = null,
        @Part("accessMode") accessMode: RequestBody? = null,
        @Part("allowedStudentIds") allowedStudentIds: RequestBody? = null
    ): OkResponse

    @PATCH("api/admin/documents")
    suspend fun updateAdminDocument(@Body body: UpdateDocumentRequest): OkResponse

    @HTTP(method = "DELETE", path = "api/admin/documents", hasBody = true)
    suspend fun deleteAdminDocument(@Body body: DeleteDocumentRequest): OkResponse

    @POST("api/admin/announcements")
    suspend fun publishAnnouncement(@Body body: AdminAnnouncementRequest): AdminAnnouncementResponse

    @GET("api/admin/audit-logs")
    suspend fun getAuditLogs(
        @Query("q") q: String? = null,
        @Query("targetType") targetType: String? = null,
        @Query("result") result: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 100
    ): AdminAuditLogsResponse

    @GET("api/admin/announcements")
    suspend fun getAdminAnnouncements(): AdminAnnouncementsListResponse

    @GET("api/admin/updates")
    suspend fun getAdminUpdates(): AdminUpdatesResponse

    @POST("api/admin/updates")
    suspend fun performAdminUpdateAction(@Body body: AdminUpdateActionRequest): AdminUpdateActionResponse

    @GET("api/admin/rbac")
    suspend fun getAdminRbac(): AdminRbacResponse

    @POST("api/admin/rbac")
    suspend fun performAdminRbacAction(@Body body: AdminRbacActionRequest): OkResponse

    @GET("api/admin/staff-activity")
    suspend fun getAdminStaffActivity(): AdminStaffActivityResponse

    @POST("api/admin/staff-activity")
    suspend fun performStaffActivityAction(@Body body: StaffActivityActionRequest): OkResponse

    @GET("api/chat/receipts")
    suspend fun getChatReceipts(
        @Query("conversationId") conversationId: String,
        @Query("status") status: String = "all"
    ): ChatReceiptsResponse

    @POST("api/chat/receipts")
    suspend fun sendChatReceipts(@Body body: ChatReceiptsBatchRequest): OkResponse

    @POST("api/admin/chat")
    suspend fun performAdminChatModeration(@Body body: AdminChatModerationRequest): OkResponse

    @POST("api/admin/settings")
    suspend fun updatePlatformSettings(@Body body: PlatformSettingsDto): AdminSettingsResponse

    @POST("api/admin/roles")
    suspend fun updateUserRole(@Body body: AdminRoleRequest): OkResponse
}
