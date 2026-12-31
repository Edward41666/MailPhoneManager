package com.mailphonemanager.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailFolderTest {
    @Test
    fun inboxExcludesSpamAndTrash() {
        assertTrue(MailFolder.INBOX.matches(listOf("INBOX", "UNREAD")))
        assertFalse(MailFolder.INBOX.matches(listOf("INBOX", "SPAM")))
        assertFalse(MailFolder.INBOX.matches(listOf("INBOX", "TRASH")))
        assertFalse(MailFolder.INBOX.matches(listOf("DRAFT")))
    }

    @Test
    fun archivedMatchesOnlyWithoutPrimaryLabels() {
        assertTrue(MailFolder.ARCHIVED.matches(listOf("IMPORTANT")))
        assertTrue(MailFolder.ARCHIVED.matches(emptyList()))
        assertFalse(MailFolder.ARCHIVED.matches(listOf("INBOX")))
        assertFalse(MailFolder.ARCHIVED.matches(listOf("SENT")))
    }

    @Test
    fun primaryFoldersMatchLabels() {
        assertTrue(MailFolder.SENT.matches(listOf("SENT")))
        assertTrue(MailFolder.DRAFTS.matches(listOf("DRAFT")))
        assertTrue(MailFolder.SPAM.matches(listOf("SPAM")))
        assertTrue(MailFolder.TRASH.matches(listOf("TRASH")))
    }
}
