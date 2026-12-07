package com.limelight.utils;

public final class QuickBarMath {
    private static final int MAX_MONITORS = 12;

    private QuickBarMath() {}

    public static int clampMonitorCount(int count) {
        return Math.max(1, Math.min(count, MAX_MONITORS));
    }

    // Until we have sent a switch, assume the host is on its first monitor.
    public static int nextMonitor(int current, int count) {
        int safeCount = clampMonitorCount(count);
        int safeCurrent = current >= 0 && current < safeCount ? current : 0;
        return (safeCurrent + 1) % safeCount;
    }

    public static float toUnscaledCoordinate(float position, float origin, float scale) {
        return (position - origin) / scale;
    }

    // Stores a bar position as a 0..1 fraction of the free space, so that it stays near the
    // same edge or corner after rotation, resizing or a different screen.
    public static float toPositionFraction(float position, float freeSpace) {
        if (freeSpace <= 0) {
            return 0f;
        }
        return clampFraction(position / freeSpace);
    }

    public static float fromPositionFraction(float fraction, float freeSpace) {
        if (freeSpace <= 0) {
            return 0f;
        }
        return clampFraction(fraction) * freeSpace;
    }

    private static float clampFraction(float fraction) {
        if (Float.isNaN(fraction)) {
            return 0f;
        }
        return Math.max(0f, Math.min(fraction, 1f));
    }
}
