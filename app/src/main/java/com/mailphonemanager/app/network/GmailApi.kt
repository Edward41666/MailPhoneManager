package com.mailphonemanager.app.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** API REST oficial do Gmail (gmail.googleapis.com). Autenticação: Bearer token OAuth 2.0. */
interface GmailApi {
    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") auth: String,
        @Query("q") q: String? = null,
        @Query("labelIds") labelIds: String? = null,
        @Query("maxResults") maxResults: Int = 50,
        @Query("pageToken") pageToken: String? = null,
        @Query("includeSpamTrash") includeSpamTrash: Boolean = false
    ): GmailListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Query("format") format: String = "metadata",
        @Query("metadataHeaders") metadataHeaders: List<String>? = null
    ): GmailMessage

    @POST("gmail/v1/users/me/messages/send")
    suspend fun sendMessage(
        @Header("Authorization") auth: String,
        @Body body: GmailSendRequest
    ): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/modify")
    suspend fun modifyMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: GmailModifyRequest
    ): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/trash")
    suspend fun trashMessage(@Header("Authorization") auth: String, @Path("id") id: String): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/untrash")
    suspend fun untrashMessage(@Header("Authorization") auth: String, @Path("id") id: String): GmailMessage

    @DELETE("gmail/v1/users/me/messages/{id}")
    suspend fun deleteMessage(@Header("Authorization") auth: String, @Path("id") id: String): Response<Unit>

    @GET("gmail/v1/users/me/drafts")
    suspend fun listDrafts(
        @Header("Authorization") auth: String,
        @Query("maxResults") maxResults: Int = 50
    ): GmailDraftListResponse

    @GET("gmail/v1/users/me/drafts/{id}")
    suspend fun getDraft(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Query("format") format: String = "full"
    ): GmailDraft

    @POST("gmail/v1/users/me/drafts")
    suspend fun createDraft(@Header("Authorization") auth: String, @Body body: GmailDraft): GmailDraft

    @PUT("gmail/v1/users/me/drafts/{id}")
    suspend fun updateDraft(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: GmailDraft
    ): GmailDraft

    @POST("gmail/v1/users/me/drafts/send")
    suspend fun sendDraft(@Header("Authorization") auth: String, @Body body: GmailDraftSendRequest): GmailMessage

    @DELETE("gmail/v1/users/me/drafts/{id}")
    suspend fun deleteDraft(@Header("Authorization") auth: String, @Path("id") id: String): Response<Unit>
}
