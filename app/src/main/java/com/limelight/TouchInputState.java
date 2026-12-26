package com.limelight;

import android.util.SparseArray;
import android.view.MotionEvent;

import com.limelight.preferences.PreferenceConfiguration;

/** Reused on the UI thread. Only the scalar results are sent to the host. */
final class TouchInputState {
    private static final class Pointer {
        float rawX, rawY, adjustedX, adjustedY;
    }

    private final SparseArray<Pointer> moves = new SparseArray<>();
    float x, y, major, minor;

    void reset() {
        moves.clear();
    }

    void position(int action, int id, float rawX, float rawY, int width, int height,
                  PreferenceConfiguration config) {
        x = rawX;
        y = rawY;
        if (action != MotionEvent.ACTION_MOVE || !config.enableTouchSensitivity ||
                (config.touchSensitivityX == 100 && config.touchSensitivityY == 100) ||
                (!config.touchSensitivityGlobal && rawX < width / 2f)) {
            // Re-entering the sensitive region or reusing a pointer ID needs a fresh baseline.
            if (moves.size() != 0) moves.remove(id);
            return;
        }

        Pointer last = moves.get(id);
        if (last == null) {
            last = new Pointer();
            moves.put(id, last);
        } else {
            x = last.adjustedX + (rawX - last.rawX) * (0.01f * config.touchSensitivityX);
            y = last.adjustedY + (rawY - last.rawY) * (0.01f * config.touchSensitivityY);
        }
        if (config.touchSensitivityRotationAuto) {
            if (x >= width) x = width / 2f;
            if (y >= height) y = height / 2f;
        }
        last.rawX = rawX;
        last.rawY = rawY;
        last.adjustedX = x;
        last.adjustedY = y;
    }

    void contact(float length, float breadth, float orientation, float scaledWidth, float scaledHeight) {
        if (scaledWidth <= 0 || scaledHeight <= 0 || (length == 0 && breadth == 0)) {
            major = minor = 0;
            return;
        }
        float cos = (float) Math.cos(orientation);
        float sin = (float) Math.sin(orientation);
        // Perpendicular axes share the same sine and cosine, rotated by 90 degrees.
        major = radius(length * cos / scaledWidth, length * sin / scaledHeight);
        minor = radius(-breadth * sin / scaledWidth, breadth * cos / scaledHeight);
    }

    private static float radius(float dx, float dy) {
        return (float) Math.sqrt(Math.min(1f, dx * dx) + Math.min(1f, dy * dy));
    }
}
