package com.mailphonemanager.app.authentication

import android.accounts.Account
import android.app.Activity
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.mailphonemanager.app.core.awaitTask
import com.mailphonemanager.app.data.database.MailAccountDao
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.network.UserInfoApi
import com.mailphonemanager.app.security.TokenInfo
import com.mailphonemanager.app.security.TokenVault

/**
 * OAuth 2.0 via Google Identity Services (Authorization API / Play Services).
 * O consentimento e o token são emitidos pelo Google; o app nunca vê a senha do usuário.
 * O access token (validade ~1h) é guardado cifrado no Keystore. A renovação silenciosa
 * acontece sempre que o app está em primeiro plano; o WorkManager usa o último token válido.
 */
class GoogleAuthManager(
    private val tokenVault: TokenVault,
    private val accountDao: MailAccountDao,
    private val userInfoApi: UserInfoApi
) {
    suspend fun authorize(activity: Activity, loginHint: String?): AuthorizationResult {
        val builder = AuthorizationRequest.Builder().setRequestedScopes(SCOPES.map { Scope(it) })
        if (!loginHint.isNullOrBlank()) {
            runCatching { builder.setAccount(Account(loginHint, "com.google")) }
        }
        return Identity.getAuthorizationClient(activity).authorize(builder.build()).awaitTask()
    }

    suspend fun registerAccount(accessToken: String): Result<MailAccountEntity> = runCatching {
        val info = userInfoApi.userInfo("Bearer $accessToken")
        val email = info.email?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("A conta Google não retornou um endereço de e-mail.")
        val existing = accountDao.get(email)
        val account = if (existing != null) {
            existing.copy(displayName = info.name ?: existing.displayName, pictureUrl = info.picture ?: existing.pictureUrl)
        } else {
            MailAccountEntity(
                email = email,
                displayName = info.name?.takeIf { it.isNotBlank() } ?: email,
                pictureUrl = info.picture,
                scopes = SCOPES.joinToString(" ") { it.removePrefix("oauth2:") },
                addedAt = System.currentTimeMillis()
            )
        }
        accountDao.upsert(account)
        tokenVault.put(email, TokenInfo(accessToken, System.currentTimeMillis() + TOKEN_TTL_MS, account.scopes))
        account
    }

    /** Renova silenciosamente os tokens das contas já autorizadas. Não abre UI; ignora contas que exijam interação. */
    suspend fun refreshAll(activity: Activity): Int {
        var refreshed = 0
        for (account in accountDao.getAll()) {
            val result = runCatching { authorize(activity, account.email) }.getOrNull() ?: continue
            if (!result.hasResolution()) {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    tokenVault.put(account.email, TokenInfo(token, System.currentTimeMillis() + TOKEN_TTL_MS, account.scopes))
                    refreshed++
                }
            }
        }
        return refreshed
    }

    companion object {
        const val GMAIL_SCOPE = "https://www.googleapis.com/auth/gmail.modify"
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        val SCOPES = listOf(
            GMAIL_SCOPE,
            "https://www.googleapis.com/auth/userinfo.email",
            "https://www.googleapis.com/auth/userinfo.profile",
            DRIVE_SCOPE
        )
        const val TOKEN_TTL_MS = 55 * 60 * 1000L
    }
}
