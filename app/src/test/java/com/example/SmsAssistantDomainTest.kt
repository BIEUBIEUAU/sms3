package com.example

import com.example.domain.ConversationMemory
import com.example.domain.PhoneNumberUtils
import com.example.domain.ReplyLoopGuard
import com.example.domain.SmsLengthGuard
import com.example.domain.VietnameseDiacriticStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsAssistantDomainTest {

    @Test
    fun normalizeAndMatchVietnamPhoneNumbers() {
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("+84 912 345 678"))
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("84-912-345-678"))
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("0912.345.678"))
        assertTrue(PhoneNumberUtils.matches("+84912345678", "0912 345 678"))
        assertFalse(PhoneNumberUtils.matches("0912345678", "0987654321"))
        assertNull(PhoneNumberUtils.normalizeVietnamPhone("123"))
    }

    @Test
    fun enforceMaxLengthNeverExceedsConfiguredLimitAndCleansMarkdown() {
        val longText = "Trả lời: **Hôm nay trời đẹp** " + "rất thuận tiện cho việc di chuyển và làm việc ngoài trời. ".repeat(6)
        listOf(70, 134, 160, 170).forEach { limit ->
            val result = SmsLengthGuard.enforceMaxLength(longText, limit)
            assertTrue("Expected <= $limit chars, got ${result.length}", result.length <= limit)
            assertFalse(result.contains("**"))
            assertFalse(result.startsWith("Trả lời:"))
        }
    }

    @Test
    fun stripVietnameseAccentsProducesGsmAscii() {
        val input = "Đường phố Hà Nội hôm nay rất đẹp, thời tiết 28 độ C!"
        val stripped = VietnameseDiacriticStripper.strip(input)
        assertEquals("Duong pho Ha Noi hom nay rat dep, thoi tiet 28 do C!", stripped)
        val seg = SmsLengthGuard.estimateSegments(stripped)
        assertFalse(seg.isUnicode)
        assertEquals(160, seg.singlePartLimit)
        assertEquals(1, seg.estimatedParts)
    }

    @Test
    fun conversationMemoryRetainsUpToThreeRecentTurnsAndExpires() {
        val memory = ConversationMemory()
        val now = 1_000_000L
        memory.recordTurn("0912345678", "Q1", "A1", now)
        memory.recordTurn("0912345678", "Q2", "A2", now + 1000)
        memory.recordTurn("0912345678", "Q3", "A3", now + 2000)
        memory.recordTurn("0912345678", "Q4", "A4", now + 3000)

        val recent = memory.getRecentTurns("0912345678", now + 5000)
        assertEquals(3, recent.size)
        assertEquals("Q2", recent.first().question)
        assertEquals("Q4", recent.last().question)

        val expired = memory.getRecentTurns("0912345678", now + 20 * 60 * 1000L)
        assertTrue(expired.isEmpty())
    }

    @Test
    fun loopGuardPreventsDuplicateAndEchoReplies() {
        val guard = ReplyLoopGuard()
        val now = 1_000_000L
        assertNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now))
        guard.recordProcessed("0912345678", "Thời tiết hôm nay?", "Hôm nay nắng nhẹ 28 độ.", now)

        assertNotNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now + 10_000L))
        assertNotNull(guard.shouldSkip("0912345678", "Hôm nay nắng nhẹ 28 độ.", 30, now + 60_000L))
        assertNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now + 35_000L))
    }
}
