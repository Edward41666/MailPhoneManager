package com.mailphonemanager.app.network

import com.google.gson.annotations.SerializedName

data class GmailListResponse(
    val messages: List<GmailMessageRef>? = null,
    val nextPageToken: String? = null,
    val resultSizeEstimate: Int? = null
)

data class GmailMessageRef(
    val id: String,
    val threadId: String? = null
)

data class GmailHeader(
    val name: String? = null,
    val value: String? = null
)

data class GmailBody(
    val attachmentId: String? = null,
    val size: Int? = null,
    val data: String? = null
)

data class GmailPayload(
    val partId: String? = null,
    val mimeType: String? = null,
    val filename: String? = null,
    val headers: List<GmailHeader>? = null,
    val body: GmailBody? = null,
    val parts: List<GmailPayload>? = null
)

data class GmailMessage(
    val id: String = "",
    val threadId: String? = null,
    val labelIds: List<String>? = null,
    val snippet: String? = null,
    val internalDate: String? = null,
    val sizeEstimate: Long? = null,
    val payload: GmailPayload? = null,
    val raw: String? = null
)

data class GmailDraft(
    val id: String? = null,
    val message: GmailMessage? = null
)

data class GmailDraftListResponse(
    val drafts: List<GmailDraft>? = null,
    val nextPageToken: String? = null
)

data class GmailSendRequest(
    val raw: String,
    val threadId: String? = null
)

data class GmailDraftSendRequest(
    val id: String
)

data class GmailModifyRequest(
    val addLabelIds: List<String>? = null,
    val removeLabelIds: List<String>? = null
)
