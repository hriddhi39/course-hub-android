package com.coursehub.hriddhi.lms

import com.coursehub.hriddhi.lms.core.database.CachedMessageEntity
import com.coursehub.hriddhi.lms.data.repository.ChatDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatDeduplicatorTest {
    @Test
    fun deduplicatesOptimisticMessageWhenServerConfirms() {
        val local = CachedMessageEntity(
            id = "local_1",
            conversationId = "c1",
            senderId = "u1",
            senderRole = "student",
            body = "Hello Admin",
            attachmentPath = null,
            signedAttachmentUrl = null,
            deliveryState = "SENDING",
            createdAt = "2026-12-01T00:00:00Z"
        )
        val confirmed = local.copy(id = "server_uuid_99", deliveryState = "SENT")
        val merged = ChatDeduplicator.mergeWithoutDuplicates(listOf(local), confirmed)
        assertEquals(1, merged.size)
        assertEquals("server_uuid_99", merged.first().id)
        assertEquals("SENT", merged.first().deliveryState)
    }
}
