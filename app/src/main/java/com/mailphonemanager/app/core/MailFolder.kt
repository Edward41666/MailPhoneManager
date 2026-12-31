package com.mailphonemanager.app.core

import androidx.annotation.StringRes
import com.mailphonemanager.app.R

enum class MailFolder(@StringRes val titleRes: Int) {
    INBOX(R.string.folder_inbox),
    SENT(R.string.folder_sent),
    DRAFTS(R.string.folder_drafts),
    ARCHIVED(R.string.folder_archived),
    SPAM(R.string.folder_spam),
    TRASH(R.string.folder_trash);

    fun matches(labels: List<String>): Boolean = when (this) {
        INBOX -> "INBOX" in labels && "SPAM" !in labels && "TRASH" !in labels
        SENT -> "SENT" in labels
        DRAFTS -> "DRAFT" in labels
        ARCHIVED -> labels.none { it in PRIMARY_LABELS }
        SPAM -> "SPAM" in labels
        TRASH -> "TRASH" in labels
    }

    companion object {
        val PRIMARY_LABELS = setOf("INBOX", "SENT", "DRAFT", "SPAM", "TRASH")
    }
}
