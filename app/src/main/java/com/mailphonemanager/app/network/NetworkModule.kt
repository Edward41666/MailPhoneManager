package com.mailphonemanager.app.network

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class NetworkModule(debug: Boolean) {
    val gson: Gson = GsonBuilder().create()

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .apply {
            if (debug) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("Authorization")
                })
            }
        }
        .build()

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttp)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    val gmailApi: GmailApi = retrofit("https://gmail.googleapis.com/").create(GmailApi::class.java)
    val userInfoApi: UserInfoApi = retrofit("https://www.googleapis.com/").create(UserInfoApi::class.java)
    val driveApi: DriveApi = retrofit("https://www.googleapis.com/").create(DriveApi::class.java)
    val twilioApi: TwilioApi = retrofit("https://api.twilio.com/").create(TwilioApi::class.java)
    val tempMailApi: TempMailApi = retrofit("https://api.internal.temp-mail.io/").create(TempMailApi::class.java)
    val tempPhoneApi: TempPhoneApi = retrofit("https://getvirtualphonenumber.com/").create(TempPhoneApi::class.java)
}
