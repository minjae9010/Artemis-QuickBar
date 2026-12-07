package com.limelight.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class QuickBarMathTest {
    @Test
    public void monitorCountIsLimitedToAvailableFunctionKeys() {
        assertEquals(1, QuickBarMath.clampMonitorCount(0));
        assertEquals(8, QuickBarMath.clampMonitorCount(8));
        assertEquals(12, QuickBarMath.clampMonitorCount(13));
    }

    @Test
    public void cyclesAfterTheInitiallyAssumedFirstMonitor() {
        assertEquals(1, QuickBarMath.nextMonitor(-1, 3));
        assertEquals(2, QuickBarMath.nextMonitor(1, 3));
        assertEquals(0, QuickBarMath.nextMonitor(2, 3));
        assertEquals(0, QuickBarMath.nextMonitor(-1, 1));
        assertEquals(1, QuickBarMath.nextMonitor(11, 2));
    }

    @Test
    public void undoesZoomAndPanIndependentlyOnEachAxis() {
        assertEquals(145f, QuickBarMath.toUnscaledCoordinate(180f, -110f, 2f), 0.001f);
        assertEquals(40f, QuickBarMath.toUnscaledCoordinate(160f, 40f, 3f), 0.001f);
        assertEquals(91f, QuickBarMath.toUnscaledCoordinate(91f, 0f, 1f), 0.001f);
    }

    @Test
    public void keepsTheBarAtTheSameRelativePositionAfterResize() {
        float fraction = QuickBarMath.toPositionFraction(300f, 1200f);
        assertEquals(0.25f, fraction, 0.0001f);
        assertEquals(150f, QuickBarMath.fromPositionFraction(fraction, 600f), 0.001f);
    }

    @Test
    public void clampsPositionFractionsIntoTheVisibleArea() {
        assertEquals(1f, QuickBarMath.toPositionFraction(900f, 600f), 0.0001f);
        assertEquals(0f, QuickBarMath.toPositionFraction(-20f, 600f), 0.0001f);
        assertEquals(0f, QuickBarMath.toPositionFraction(50f, 0f), 0.0001f);
        assertEquals(600f, QuickBarMath.fromPositionFraction(4f, 600f), 0.001f);
        assertEquals(0f, QuickBarMath.fromPositionFraction(Float.NaN, 600f), 0.001f);
        assertEquals(0f, QuickBarMath.fromPositionFraction(0.5f, -10f), 0.001f);
    }
}
