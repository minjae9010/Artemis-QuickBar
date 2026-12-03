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
}
