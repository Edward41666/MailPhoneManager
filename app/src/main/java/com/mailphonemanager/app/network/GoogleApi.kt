package com.mailphonemanager.app.network

import com.google.gson.annotations.SerializedName
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

data class GoogleUserInfo(
    val sub: String? = null,
    val email: String? = null,
    val name: String? = null,
    val picture: String? = null,
    @SerializedName("email_verified") val emailVerified: Boolean? = null
)

interface UserInfoApi {
    @GET("oauth2/v3/userinfo")
    suspend fun userInfo(@Header("Authorization") auth: String): GoogleUserInfo
}

data class DriveFile(
    val id: String,
    val name: String? = null,
    @SerializedName("createdTime") val createdTime: String? = null,
    val size: String? = null
)

data class DriveFileList(
    val files: List<DriveFile>? = null
)

interface DriveApi {
    @GET("drive/v3/files")
    suspend fun listFiles(
        @Header("Authorization") auth: String,
        @Query("q") q: String,
        @Query("orderBy") orderBy: String = "createdTime desc",
        @Query("pageSize") pageSize: Int = 20,
        @Query("fields") fields: String = "files(id,name,createdTime,size)"
    ): DriveFileList

    @GET("drive/v3/files/{id}")
    suspend fun downloadFile(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Query("alt") alt: String = "media"
    ): ResponseBody

    @DELETE("drive/v3/files/{id}")
    suspend fun deleteFile(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<Unit>
}
