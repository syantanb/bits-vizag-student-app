package com.example.live

import org.junit.Assert.*
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun compactAndStandardWidthsRemainSingleColumn() {
        for (width in listOf(320f, 360f, 393f, 411f, 480f)) {
            for (scale in listOf(.85f, 1f, 1.15f, 1.3f, 1.5f, 2f)) {
                val layout = portalLayout(width, 720f, scale)
                assertFalse(layout.rail)
                assertFalse(layout.expanded)
                assertEquals(width<360 || scale>1.3f, layout.compactLabels)
            }
        }
    }

    @Test fun tabletsAndShortLandscapeUseRail() {
        assertTrue(portalLayout(600f, 850f, 1f).rail)
        assertFalse(portalLayout(600f, 850f, 1f).expanded)
        assertTrue(portalLayout(840f, 480f, 1.3f).expanded)
        assertFalse(portalLayout(840f, 480f, 2f).expanded)
        assertTrue(portalLayout(540f, 320f, 2f).rail)
        assertFalse(portalLayout(320f, 480f, 2f).rail)
    }
}
