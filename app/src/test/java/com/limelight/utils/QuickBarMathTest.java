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
}
