package com.mailphonemanager.app.storage

import com.google.gson.Gson
import com.mailphonemanager.app.core.NeedsAuthException
import com.mailphonemanager.app.core.safeIo
import com.mailphonemanager.app.network.DriveApi
import com.mailphonemanager.app.network.DriveFile
import com.mailphonemanager.app.security.TokenVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSink
import retrofit2.HttpException
import retrofit2.Response
import java.util.UUID

/**
 * Backup opcional no Google Drive usando o escopo drive.file (o app só enxerga arquivos
 * que ele mesmo criou). Requer token OAuth com o escopo concedido.
 */
class DriveBackupClient(
    private val okHttp: OkHttpClient,
    private val gson: Gson,
    private val tokenVault: TokenVault,
    private val driveApi: DriveApi
) {
    private fun bearer(email: String): String {
        val info = tokenVault.get(email)
        if (info == null || info.isExpired()) throw NeedsAuthException("Token expirado. Abra o app novamente ou reconecte a conta para renovar o acesso ao Drive.")
        return "Bearer ${info.accessToken}"
    }

    suspend fun upload(email: String, fileName: String, bytes: ByteArray): Result<DriveFile> = safeIo {
        val metadata = gson.toJson(mapOf("name" to fileName))
        val boundary = "mpm" + UUID.randomUUID().toString().replace("-", "")
        val body = object : RequestBody() {
            override fun contentType() = "multipart/related; boundary=$boundary".toMediaType()
            override fun writeTo(sink: BufferedSink) {
                sink.writeUtf8("--$boundary\r\n")
                sink.writeUtf8("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                sink.writeUtf8(metadata)
                sink.writeUtf8("\r\n--$boundary\r\n")
                sink.writeUtf8("Content-Type: application/octet-stream\r\n\r\n")
                sink.write(bytes)
                sink.writeUtf8("\r\n--$boundary--\r\n")
            }
        }
        val request = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,createdTime,size".toHttpUrl())
            .header("Authorization", bearer(email))
            .post(body)
            .build()
        withContext(Dispatchers.IO) { okHttp.newCall(request).execute() }.use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpException(Response.error<Any>(response.code, text.toResponseBody("application/json".toMediaType())))
            }
            gson.fromJson(text, DriveFile::class.java) ?: throw IllegalStateException("Resposta inválida do Drive.")
        }
    }

    suspend fun list(email: String): Result<List<DriveFile>> = safeIo {
        driveApi.listFiles(bearer(email), "name contains 'mpm-backup-' and trashed = false").files.orEmpty()
    }

    suspend fun download(email: String, fileId: String): Result<ByteArray> = safeIo {
        withContext(Dispatchers.IO) { driveApi.downloadFile(bearer(email), fileId).use { it.bytes() } }
    }

    suspend fun delete(email: String, fileId: String): Result<Unit> = safeIo {
        driveApi.deleteFile(bearer(email), fileId)
        Unit
    }
}
