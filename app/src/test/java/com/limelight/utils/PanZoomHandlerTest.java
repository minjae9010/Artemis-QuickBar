package com.limelight.utils;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PanZoomHandlerTest {
    @Test
    public void pinchRetainsContentUnderMovingFocus() {
        Context context = ApplicationProvider.getApplicationContext();
        FrameLayout parent = new FrameLayout(context);
        View stream = new View(context);
        parent.addView(stream);
        parent.layout(0, 0, 1000, 700);
        stream.layout(0, 0, 1000, 700);
        PanZoomHandler handler = new PanZoomHandler(context, null, stream, new PreferenceConfiguration());

        handler.beginPinch(400, 300, 100);
        handler.updatePinch(500, 350, 200);

        assertEquals(2f, handler.getScaleFactor(), 0.001f);
        assertEquals(-300f, stream.getX(), 0.001f);
        assertEquals(-250f, stream.getY(), 0.001f);
        assertEquals(400f, QuickBarMath.toUnscaledCoordinate(500f, stream.getX(), stream.getScaleX()), 0.001f);
        assertEquals(300f, QuickBarMath.toUnscaledCoordinate(350f, stream.getY(), stream.getScaleY()), 0.001f);

        handler.updatePinch(500, 350, 30);
        assertEquals(1f, handler.getScaleFactor(), 0.001f);
        assertEquals(0f, stream.getX(), 0.001f);
        assertEquals(0f, stream.getY(), 0.001f);
    }
}
