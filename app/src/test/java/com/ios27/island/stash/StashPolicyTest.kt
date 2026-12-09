package com.ios27.island.stash

import org.junit.Assert.assertEquals
import org.junit.Test

class StashPolicyTest {
    @Test fun capacityKeepsNewestSixInOriginalOrder() {
        assertEquals(listOf(2, 3, 4, 5, 6, 7), StashCapacityPolicy.keepNewestSix((1..7).toList()))
        assertEquals(listOf(1, 2), StashCapacityPolicy.keepNewestSix(listOf(1, 2)))
    }

    @Test fun cleanerRemovesOnlyRecognizedTrackingParameters() {
        assertEquals("https://example.test/watch?v=42&ref=friend", StashLinkCleaner.clean("https://example.test/watch?si=secret&utm_source=share&v=42&ref=friend"))
        assertEquals("https://example.test/post?id=9#top", StashLinkCleaner.clean("https://example.test/post?igsh=abc&id=9#top"))
    }

    @Test fun cleanerIsSafeForPlainTextAndUrlsWithoutQuery() {
        assertEquals("ordinary text", StashLinkCleaner.clean("ordinary text"))
        assertEquals("https://example.test/page", StashLinkCleaner.clean("https://example.test/page"))
    }
}
