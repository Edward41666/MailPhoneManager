package com.mailphonemanager.app.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

data class TempMailDomain(val name: String = "", val type: String = "public")

data class TempMailDomainsResponse(val domains: List<TempMailDomain> = emptyList())

data class TempMailNewRequest(
    @SerializedName("min_name_length") val minNameLength: Int = 10,
    @SerializedName("max_name_length") val maxNameLength: Int = 10
)

data class TempMailAccount(
    val email: String = "",
    val token: String = ""
)

data class TempMailAttachment(
    val id: String = "",
    val name: String = "",
    @SerializedName("mime_type") val mimeType: String? = null,
    val size: Int = 0
)

data class TempMailMessage(
    @SerializedName(value = "id", alternate = ["_id"]) val id: String = "",
    val from: String = "",
    val to: String = "",
    val subject: String = "",
    @SerializedName("body_text") val bodyText: String = "",
    @SerializedName("body_html") val bodyHtml: String = "",
    @SerializedName("created_at") val createdAt: String = "",
    val attachments: List<TempMailAttachment> = emptyList()
)

/**
 * Backend interno do temp-mail.io (api v3): sem chave, sem conta.
 * POST /email/new devolve { email, token }; GET /email/{email}/messages devolve a caixa inteira.
 */
interface TempMailApi {
    @GET("api/v3/domains")
    suspend fun domains(): TempMailDomainsResponse

    @POST("api/v3/email/new")
    suspend fun createEmail(@Body body: TempMailNewRequest): TempMailAccount

    @GET("api/v3/email/{email}/messages")
    suspend fun messages(@Path("email") email: String): List<TempMailMessage>
}
