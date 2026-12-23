package com.example.polish

import com.example.data.model.CallStatus
import com.example.ui.components.CallQualityLevel
import com.example.ui.components.applyFormatMarker
import com.example.ui.components.extractInlineFormatSpans
import com.example.ui.components.resolveCallQualityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagingPolishTest {

    @Test
    fun applyFormatMarker_wrapsAndTogglesTrailingWord() {
        assertEquals("**", applyFormatMarker("", "*"))
        assertEquals("*hello*", applyFormatMarker("hello", "*"))
        assertEquals("hello", applyFormatMarker("*hello*", "*"))
        assertEquals("say _hi_", applyFormatMarker("say hi", "_"))
        assertEquals("say hi ", applyFormatMarker("say hi ", "~").removeSuffix("~~"))
    }

    @Test
    fun extractInlineFormatSpans_detectsBoldItalicStrikeAndCode() {
        val sample = "Check *bold*, _italic_, ~strike~, and `code`"
        val spans = extractInlineFormatSpans(sample)
        assertEquals(4, spans.size)
        assertTrue(spans.any { sample.substring(it.start, it.end) == "*bold*" })
        assertTrue(spans.any { sample.substring(it.start, it.end) == "_italic_" })
        assertTrue(spans.any { sample.substring(it.start, it.end) == "~strike~" })
        assertTrue(spans.any { sample.substring(it.start, it.end) == "`code`" })
    }

    @Test
    fun resolveCallQualityLevel_mapsStatusesAccurately() {
        assertEquals(CallQualityLevel.GOOD, resolveCallQualityLevel(CallStatus.CONNECTED, hasMedia = true))
        assertEquals(CallQualityLevel.CONNECTING, resolveCallQualityLevel(CallStatus.CONNECTED, hasMedia = false))
        assertEquals(CallQualityLevel.RECONNECTING, resolveCallQualityLevel(CallStatus.RECONNECTING, hasMedia = true))
        assertEquals(CallQualityLevel.CONNECTING, resolveCallQualityLevel(CallStatus.RINGING, hasMedia = false))
    }
}
