package com.tambal_ban.workshop.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FabLiftTest {
    // Button resting at 900..1000
    @Test fun noAdUnderTheButton_staysDown() =
        assertEquals(0, fabLift(900, 1000, listOf(600 to 700), gap = 10))

    @Test fun adUnderTheButton_risesAboveIt() =
        assertEquals(160, fabLift(900, 1000, listOf(850 to 950), gap = 10))

    @Test fun risingOntoASecondAd_risesAboveThatToo() =
        assertEquals(310, fabLift(900, 1000, listOf(700 to 800, 850 to 950), gap = 10))
}
