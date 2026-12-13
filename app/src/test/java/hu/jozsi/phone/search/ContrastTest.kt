package hu.jozsi.phone.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun blackOnWhiteIs21() {
        assertEquals(21.0, Contrast.ratio(0.0, 255.0), 0.01)
    }

    @Test fun glassTextReadableInWorstCase() {
        // white text on the scrim alone and on a frosted card, over a pure white photo
        val onScrim = Contrast.worstCaseWhiteText(GlassSpec.SCRIM_ALPHA, 0.0)
        val onCard = Contrast.worstCaseWhiteText(GlassSpec.SCRIM_ALPHA, GlassSpec.CARD_ALPHA)
        assertTrue("scrim contrast $onScrim", onScrim >= 4.5)
        assertTrue("card contrast $onCard", onCard >= 4.5)
    }
}
