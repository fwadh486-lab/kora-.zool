package com.korazol.app

internal enum class BoardFeedQuality { CHECKING, FRESH, PARTIAL, STALE }

internal fun classifyBoardFeed(primaryIsFresh:Boolean, primaryPartial:Boolean, otherDayDegraded:Boolean):BoardFeedQuality =
    when {
        !primaryIsFresh -> BoardFeedQuality.STALE
        primaryPartial || otherDayDegraded -> BoardFeedQuality.PARTIAL
        else -> BoardFeedQuality.FRESH
    }

internal fun boardFeedAt(last:BoardFeedQuality, observedAt:Long?, now:Long):BoardFeedQuality =
    if(last in setOf(BoardFeedQuality.FRESH,BoardFeedQuality.PARTIAL) &&
        (observedAt==null || now-observedAt !in -60_000L..300_000L)) BoardFeedQuality.STALE else last

internal fun boardEmptyLabel(health:BoardFeedQuality,following:Boolean,liveOnly:Boolean):String =
    when(health) {
        BoardFeedQuality.CHECKING -> "جاري تحميل المباريات…"
        BoardFeedQuality.PARTIAL -> "بعض المصادر ما اتحدّثت؛ ممكن في مباريات ما ظهرت."
        BoardFeedQuality.STALE -> "ما قدرنا نحدّث البيانات. جرّب تحديث القائمة."
        BoardFeedQuality.FRESH -> when {
            liveOnly && following -> "ما في مباريات مباشرة لمتابعتك حالياً."
            liveOnly -> "ما في مباريات مباشرة من المصادر المتاحة"
            following -> "ما في مباريات مباشرة أو جاية لمتابعتك حالياً."
            else -> "ما في مباريات مباشرة أو جاية من المصادر المتاحة."
        }
    }
