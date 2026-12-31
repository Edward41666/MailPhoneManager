package com.mailphonemanager.app.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class NeedsAuthException(message: String = "Sessão expirada. Reconecte sua conta Google.") : Exception(message)

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isCanceled) {
            if (cont.isActive) cont.cancel()
        } else {
            val ex = task.exception
            if (ex != null) {
                if (cont.isActive) cont.resumeWithException(ex)
            } else {
                if (cont.isActive) cont.resume(task.result)
            }
        }
    }
}

fun Throwable.userMessage(): String = when (this) {
    is NeedsAuthException -> message ?: "Sessão expirada. Reconecte sua conta Google."
    is HttpException -> when (code()) {
        401 -> "Sessão expirada. Reconecte sua conta Google."
        403 -> "Acesso negado pela API. Verifique se a API está ativada no Google Cloud e se as permissões foram concedidas."
        404 -> "Recurso não encontrado."
        429 -> "Limite de uso da API atingido. Tente novamente em instantes."
        else -> "Erro da API (HTTP ${code()})."
    }
    is IOException -> "Sem conexão com a internet."
    else -> message ?: "Erro inesperado."
}

suspend fun <T> safeIo(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (t: Throwable) {
    Result.failure(IllegalStateException(t.userMessage(), t))
}

fun Long.formatDateTime(): String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(this))
fun Long.formatDate(): String = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(this))

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun String.ellipsize(max: Int): String = if (length <= max) this else take(max - 1).trimEnd() + "…"

fun openBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}

fun Long.formatShortDateTime(): String = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(this))
