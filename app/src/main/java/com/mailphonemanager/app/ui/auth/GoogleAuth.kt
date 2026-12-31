package com.mailphonemanager.app.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.mailphonemanager.app.MpmApplication
import com.mailphonemanager.app.R
import kotlinx.coroutines.launch

fun Context.findActivity(): Activity {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    throw IllegalStateException("Activity não encontrada no contexto.")
}

/**
 * Fluxo OAuth 2.0 oficial do Google (Authorization API). Devolve um callback que recebe
 * um loginHint opcional (e-mail) e entrega o access token ou uma mensagem de erro.
 */
@Composable
fun rememberGoogleAuthLauncher(onToken: (String) -> Unit, onError: (String) -> Unit): (String?) -> Unit {
    val context = LocalContext.current
    val activity = context.findActivity()
    val container = (context.applicationContext as MpmApplication).container
    val scope = rememberCoroutineScope()
    var pendingHint by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val hint = pendingHint
        pendingHint = null
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                try {
                    val renewed = container.authManager.authorize(activity, hint)
                    val token = renewed.accessToken
                    if (!token.isNullOrBlank()) onToken(token) else onError(context.getString(R.string.auth_no_token))
                } catch (t: Throwable) {
                    onError(t.message ?: context.getString(R.string.auth_failed))
                }
            }
        } else {
            onError(context.getString(R.string.auth_cancelled))
        }
    }

    return remember(activity) {
        { hint: String? ->
            scope.launch {
                try {
                    val result = container.authManager.authorize(activity, hint)
                    if (result.hasResolution()) {
                        val pending = result.pendingIntent
                        if (pending == null) {
                            onError(context.getString(R.string.auth_failed))
                        } else {
                            pendingHint = hint
                            launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                        }
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) onToken(token) else onError(context.getString(R.string.auth_no_token))
                    }
                } catch (t: Throwable) {
                    onError(t.message ?: context.getString(R.string.auth_failed))
                }
            }
            Unit
        }
    }
}
