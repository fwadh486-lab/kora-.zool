package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeFollowedTeamsTest {
    private fun game(home:String,away:String,crest:String="")=
        Match("1","League","eng.1",home,away,crest,"","2026-12-19","","","upcoming")

    @Test fun savedArabicNameUsesCorrectClubAndAvailableCrest() {
        val saved=arTeam("Tottenham Hotspur")
        val refs=listOf(game("Tottenham Hotspur","Arsenal"),game("Tottenham Hotspur","Arsenal","real-crest"))
        assertEquals("real-crest",favoriteTeamRef(saved,refs)?.crest)
        assertEquals("Tottenham Hotspur",favoriteTeamRef(saved,refs)?.name)
    }
    @Test fun unknownFavoriteDoesNotBorrowAnotherClubsCrest() {
        assertNull(favoriteTeamRef("Missing club",listOf(game("Tottenham Hotspur","Arsenal","real-crest"))))
    }
    @Test fun exactAwayClubIsNotMixedUpWithTheHomeCrest() {
        val ref=favoriteTeamRef("ARSENAL",listOf(game("Tottenham Hotspur","Arsenal","only-home-crest")))
        assertEquals("Arsenal",ref?.name)
        assertEquals("",ref?.crest)
    }
}
