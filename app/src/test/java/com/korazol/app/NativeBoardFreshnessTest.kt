package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeBoardFreshnessTest {
    @Test fun primaryFailureDoesNotLookFreshWhenOtherDataMayRemain() {
        assertEquals(BoardFeedQuality.STALE,classifyBoardFeed(false,false,false))
        assertEquals(BoardFeedQuality.PARTIAL,classifyBoardFeed(true,true,false))
        assertEquals(BoardFeedQuality.PARTIAL,classifyBoardFeed(true,false,true))
        assertEquals(BoardFeedQuality.FRESH,classifyBoardFeed(true,false,false))
    }
    @Test fun freshnessExpiresWithoutAFurtherSuccessfulPoll() {
        val stamp=100_000L
        assertEquals(BoardFeedQuality.FRESH,boardFeedAt(BoardFeedQuality.FRESH,stamp,stamp+299_999L))
        assertEquals(BoardFeedQuality.STALE,boardFeedAt(BoardFeedQuality.FRESH,stamp,stamp+300_001L))
        assertEquals(BoardFeedQuality.STALE,boardFeedAt(BoardFeedQuality.FRESH,null,stamp))
        assertNotEquals(boardEmptyLabel(BoardFeedQuality.STALE,false,true),boardEmptyLabel(BoardFeedQuality.FRESH,false,true))
    }
}
