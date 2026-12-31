package com.mailphonemanager.app.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * API REST oficial da Twilio (somente leitura). Autenticação Basic (Account SID + Auth Token)
 * informados pelo próprio usuário e guardados cifrados no Keystore.
 */
interface TwilioApi {
    @GET("2010-04-01/Accounts/{sid}/IncomingPhoneNumbers.json")
    suspend fun incomingNumbers(
        @Path("sid") sid: String,
        @Header("Authorization") auth: String,
        @Query("PageSize") pageSize: Int = 50
    ): TwilioNumberList

    @GET("2010-04-01/Accounts/{sid}/Messages.json")
    suspend fun messages(
        @Path("sid") sid: String,
        @Header("Authorization") auth: String,
        @Query("To") to: String? = null,
        @Query("From") from: String? = null,
        @Query("PageSize") pageSize: Int = 100
    ): TwilioMessageList
}

data class TwilioNumberList(
    val incoming_phone_numbers: List<TwilioPhoneNumber>? = null
)

data class TwilioPhoneNumber(
    val sid: String? = null,
    @SerializedName("phone_number") val phoneNumber: String? = null,
    @SerializedName("friendly_name") val friendlyName: String? = null,
    val status: String? = null,
    val capabilities: TwilioCapabilities? = null
)

data class TwilioCapabilities(
    val voice: Boolean? = null,
    val sms: Boolean? = null,
    val mms: Boolean? = null
)

data class TwilioMessageList(
    val messages: List<TwilioMessage>? = null
)

data class TwilioMessage(
    val sid: String? = null,
    @SerializedName("body") val body: String? = null,
    @SerializedName("from") val from: String? = null,
    @SerializedName("to") val to: String? = null,
    @SerializedName("date_sent") val dateSent: String? = null,
    val direction: String? = null,
    val status: String? = null
)
