package com.mailphonemanager.app.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceSms(
    val id: Long,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Boolean
) {
    val isIncoming: Boolean get() = type == Telephony.Sms.MESSAGE_TYPE_INBOX
}

/**
 * Leitura autorizada da caixa de SMS do próprio aparelho via Telephony provider (READ_SMS).
 * Não há interceptação nem recebimento em segundo plano: apenas leitura sob permissão do usuário.
 */
class DeviceSmsReader(private val context: Context) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    suspend fun read(limit: Int = 300): List<DeviceSms> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val out = ArrayList<DeviceSms>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ
        )
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addressCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val readCol = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
                while (cursor.moveToNext() && out.size < limit) {
                    out.add(
                        DeviceSms(
                            id = cursor.getLong(idCol),
                            address = cursor.getString(addressCol).orEmpty(),
                            body = cursor.getString(bodyCol).orEmpty(),
                            date = cursor.getLong(dateCol),
                            type = cursor.getInt(typeCol),
                            read = cursor.getInt(readCol) == 1
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            return@withContext emptyList()
        } catch (e: Exception) {
            return@withContext out
        }
        out
    }
}
