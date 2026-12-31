package com.mailphonemanager.app.ui

import android.net.Uri

object Routes {
    const val HOME = "home"
    const val MAIL = "mail"
    const val PHONE = "phone"
    const val VAULT = "vault"
    const val SETTINGS = "settings"
    const val TEMP_MAIL = "temp-mail"
    const val TEMP_PHONE = "temp-phone"

    const val MESSAGE = "message/{messageId}"
    fun message(id: String) = "message/${Uri.encode(id)}"

    const val COMPOSE = "compose?account={account}&mode={mode}&draftId={draftId}&messageId={messageId}"
    fun compose(account: String, mode: String = "new", draftId: String? = null, messageId: String? = null): String {
        val base = "compose?account=${Uri.encode(account)}&mode=$mode"
        val draft = if (draftId != null) "&draftId=${Uri.encode(draftId)}" else ""
        val msg = if (messageId != null) "&messageId=${Uri.encode(messageId)}" else ""
        return base + draft + msg
    }

    const val NUMBER_EDIT = "number?id={id}"
    fun numberEdit(id: Long? = null) = "number?id=${id ?: -1L}"

    const val VAULT_EDIT = "vault-edit?id={id}&type={type}"
    fun vaultEdit(id: Long? = null, type: String = "NOTE") = "vault-edit?id=${id ?: -1L}&type=$type"

    const val ACCOUNTS = "settings/accounts"
    const val BACKUP = "settings/backup"
    const val INTEGRATIONS = "settings/integrations"
    const val STORAGE = "settings/storage"
    const val PRIVACY = "settings/privacy"
}
