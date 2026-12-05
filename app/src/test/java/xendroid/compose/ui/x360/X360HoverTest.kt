package xendroid.compose.ui.x360

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class X360HoverTest {
    @Test
    fun aFigureOnTheFloorDoesNotHover() {
        assertEquals(0f, x360Hover(0f, 0f), 0f)
        assertEquals(0f, x360Hover(0f, 1f), 0f)
    }

    @Test
    fun aSelectedFigureHoversAndSwellsAboutThatHeight() {
        assertEquals(X360_FLOAT, x360Hover(1f, 0f), 1e-6f)
        assertEquals(X360_FLOAT + X360_BOB, x360Hover(1f, 1f), 1e-6f)
        assertTrue(x360Hover(1f, 0.5f) in X360_FLOAT..(X360_FLOAT + X360_BOB))
    }

    @Test
    fun theSpringsUndershootNeverSinksTheFigureBelowTheFloor() {
        assertEquals(0f, x360Hover(-0.08f, 0.7f), 0f)
    }

    @Test
    fun aPressSetsTheFigureBackTowardTheFloor() {
        assertTrue(x360Hover(0.35f, 0f) < x360Hover(1f, 0f))
        assertTrue(x360Hover(0.35f, 0f) > 0f)
    }

    @Test
    fun theShadowTightensAndFadesAsTheFigureRises() {
        val low = 0f
        val mid = X360_FLOAT / 2
        val high = X360_FLOAT
        assertEquals(1f, x360ShadowSpread(low), 1e-6f)
        assertEquals(1f, x360ShadowStrength(low), 1e-6f)
        assertTrue(x360ShadowSpread(mid) < x360ShadowSpread(low) && x360ShadowSpread(high) < x360ShadowSpread(mid))
        assertTrue(x360ShadowStrength(mid) < x360ShadowStrength(low) && x360ShadowStrength(high) < x360ShadowStrength(mid))
    }

    @Test
    fun theShadowStaysVisibleEvenAtTheTopOfAnOvershoot() {
        val top = x360Hover(1.4f, 1f)
        assertTrue(x360ShadowSpread(top) > 0.5f)
        assertTrue(x360ShadowStrength(top) > 0.2f)
    }
}
