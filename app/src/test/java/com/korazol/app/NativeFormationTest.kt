package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeFormationTest {
    private val xi=listOf("G","LB","CD-L","CD-R","RB","DM-L","DM-R","AM-L","AM-C","AM-R","CF")
        .mapIndexed { index, pos -> Player("Test ${index+1}","${index+1}","",pos,index+1) }

    @Test fun sourceSlotsAndFormationDetermineRows() {
        val rows=formationRows(xi.reversed(),"4-2-3-1")
        assertEquals(listOf(1,4,2,3,1),rows.map{it.size})
        assertEquals("G",rows.first().single().pos)
        assertEquals("CF",rows.last().single().pos)
        assertEquals("LB",rows[1].first().pos)
        assertEquals("RB",rows[1].last().pos)
    }

    @Test fun knownRolesCanGiveALabeledApproximation() {
        val numberedAsShirtPositions=listOf(1,3,6,5,2,4,8,11,10,7,9)
        val source=xi.mapIndexed { i,p -> p.copy(slot=numberedAsShirtPositions[i]) }
        assertTrue(formationRows(source,"4-2-3-1").isEmpty())
        assertEquals(listOf(1,4,2,3,1),approximateFormationRows(source,"4-2-3-1").map{it.size})
        assertTrue(approximateFormationRows(source.map{it.copy(pos="?")},"4-2-3-1").isEmpty())
    }

    @Test fun contradictoryPositionsNeverGetAGuessedPitch() {
        val ambiguous=xi.toMutableList().also { it[1]=it[1].copy(pos="CF") }
        val duplicate=xi.toMutableList().also { it[2]=it[2].copy(slot=2) }
        assertTrue(formationRows(ambiguous,"4-2-3-1").isEmpty())
        assertTrue(formationRows(duplicate,"4-2-3-1").isEmpty())
        assertTrue(formationRows(xi,"4-4-4").isEmpty())
        assertTrue(formationRows(xi.dropLast(1),"4-2-3-1").isEmpty())
    }
}
