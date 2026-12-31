package com.mailphonemanager.app.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

data class TempPhoneCountry(
    val country: String = "",
    @SerializedName("country_slug") val countrySlug: String = "",
    @SerializedName("country_code") val countryCode: String = "",
    @SerializedName("dial_code") val dialCode: String = "",
    @SerializedName("numbers_online") val numbersOnline: Int = 0,
    @SerializedName("numbers_used") val numbersUsed: Int = 0,
    @SerializedName("sms_total") val smsTotal: Int = 0
)

data class TempPhoneCountriesResponse(
    val updated: String = "",
    val countries: List<TempPhoneCountry> = emptyList()
)

data class TempPhoneNumber(
    val number: String = "",
    val country: String = "",
    @SerializedName("country_slug") val countrySlug: String = "",
    @SerializedName("country_code") val countryCode: String = "",
    @SerializedName("dial_code") val dialCode: String = "",
    val added: String = "",
    val online: Boolean = true,
    @SerializedName("sms_total") val smsTotal: Int = 0,
    @SerializedName("last_sms") val lastSms: String? = null,
    @SerializedName("last_sms_ago") val lastSmsAgo: String? = null
)

data class TempPhoneNumbersResponse(
    val updated: String = "",
    val total: Int = 0,
    val numbers: List<TempPhoneNumber> = emptyList()
)

data class TempPhoneSms(
    val service: String? = null,
    val from: String? = null,
    val text: String = "",
    val code: String? = null,
    val received: String = "",
    val ago: String? = null
)

data class TempPhoneSmsResponse(
    val number: String = "",
    val country: String = "",
    @SerializedName("dial_code") val dialCode: String = "",
    val online: Boolean = true,
    @SerializedName("sms_total") val smsTotal: Int = 0,
    val messages: List<TempPhoneSms> = emptyList()
)

interface TempPhoneApi {
    @GET("api/v1/countries")
    suspend fun countries(): TempPhoneCountriesResponse

    @GET("api/v1/numbers")
    suspend fun numbers(
        @Query("country") country: String?,
        @Query("limit") limit: Int
    ): TempPhoneNumbersResponse

    @GET("api/v1/sms")
    suspend fun sms(
        @Query("number") number: String,
        @Query("limit") limit: Int
    ): TempPhoneSmsResponse
}
