package com.limelight;

import static org.junit.Assert.assertEquals;

import android.view.MotionEvent;

import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = com.limelight.shadows.ShadowMoonBridge.class)
public class TouchInputStateTest {
    private final TouchInputState state = new TouchInputState();

    @Test
    public void gesturesAndPointersHaveIndependentBaselines() {
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.enableTouchSensitivity = true;
        config.touchSensitivityX = 200;
        config.touchSensitivityY = 50;
        state.position(MotionEvent.ACTION_MOVE, 1, 60, 20, 100, 100, config);
        state.position(MotionEvent.ACTION_MOVE, 2, 80, 40, 100, 100, config);
        state.position(MotionEvent.ACTION_MOVE, 1, 70, 30, 100, 100, config);
        assertEquals(80, state.x, 0);
        assertEquals(25, state.y, 0);
        state.position(MotionEvent.ACTION_MOVE, 1, 40, 20, 100, 100, config);
        state.position(MotionEvent.ACTION_MOVE, 1, 55, 25, 100, 100, config);
        assertEquals(55, state.x, 0);
        state.position(MotionEvent.ACTION_MOVE, 2, 85, 40, 100, 100, config);
        assertEquals(90, state.x, 0);
        state.reset();
        state.position(MotionEvent.ACTION_MOVE, 2, 95, 20, 100, 100, config);
        assertEquals(95, state.x, 0);
    }

    @Test
    public void contactTracksScaleAndOrientationAndClearsWhenViewIsEmpty() {
        state.contact(20, 5, 0, 200, 50);
        assertEquals(0.1f, state.major, 0.00001f);
        assertEquals(0.1f, state.minor, 0.00001f);
        state.contact(20, 5, (float) Math.PI / 2, 200, 50);
        assertEquals(0.4f, state.major, 0.00001f);
        assertEquals(0.025f, state.minor, 0.00001f);
        state.contact(20, 5, 0, 0, 0);
        assertEquals(0, state.major, 0);
        assertEquals(0, state.minor, 0);
    }
}
