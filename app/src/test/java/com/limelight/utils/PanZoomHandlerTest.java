package com.limelight.utils;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.Game;
import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PanZoomHandlerTest {
    @Test
    public void staleOffsetsCannotMoveDesktopOutsideFittedArea() {
        Context context = ApplicationProvider.getApplicationContext();
        FrameLayout parent = new FrameLayout(context);
        View stream = new View(context);
        parent.addView(stream);
        parent.layout(0, 0, 2400, 1080);
        stream.layout(0, 0, 1920, 1080);
        PanZoomHandler handler = new PanZoomHandler(context, null, stream, new PreferenceConfiguration());

        handler.setInitialZoomAndPan(1f, 680f, 100f);

        assertEquals(240f, stream.getX(), 0f);
        assertEquals(0f, stream.getY(), 0f);
        assertEquals(2160f, stream.getX() + stream.getWidth(), 0f);
    }

    @Test
    public void layoutCorrectsRestoredZoomBeforeAndAfterResize() {
        Context context = ApplicationProvider.getApplicationContext();
        FrameLayout parent = new FrameLayout(context);
        View stream = new View(context);
        parent.addView(stream);
        PanZoomHandler handler = new PanZoomHandler(context, null, stream, new PreferenceConfiguration());
        handler.setInitialZoomAndPan(2f, -2200, 160);
        parent.layout(0, 0, 1000, 600);
        stream.layout(0, 0, 1000, 600);
        assertEquals(-1000f, stream.getX(), 0f);
        assertEquals(0f, stream.getY(), 0f);

        parent.layout(0, 0, 500, 300);
        stream.layout(0, 0, 500, 300);
        assertEquals(-500f, stream.getX(), 0f);
        assertEquals(0f, stream.getY(), 0f);
    }

    @Test
    public void resetRecentersCroppedFillAfterPanning() {
        Context context = ApplicationProvider.getApplicationContext();
        FrameLayout parent = new FrameLayout(context);
        View stream = new View(context);
        parent.addView(stream);
        parent.layout(0, 0, 1000, 600);
        stream.layout(0, 0, 1200, 600);
        PanZoomHandler handler = new PanZoomHandler(context, mock(Game.class), stream, new PreferenceConfiguration());
        handler.setInitialZoomAndPan(2f, -900, -100);
        handler.resetZoomAndPan();
        assertEquals(-100f, stream.getX(), 0f);
        assertEquals(0f, stream.getY(), 0f);
    }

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

    @Test
    public void resetRestoresFittedStreamAndUpdatesPictureInPicture() {
        Context context = ApplicationProvider.getApplicationContext();
        FrameLayout parent = new FrameLayout(context);
        View stream = new View(context);
        parent.addView(stream);
        parent.layout(0, 0, 1000, 700);
        stream.layout(0, 0, 800, 400);
        Game game = mock(Game.class);
        PanZoomHandler handler = new PanZoomHandler(context, game, stream, new PreferenceConfiguration());
        handler.setInitialZoomAndPan(2f, -300f, -50f);

        handler.resetZoomAndPan();

        assertFalse(handler.isZoomed());
        assertEquals(1f, stream.getScaleX(), 0.001f);
        assertEquals(1f, stream.getScaleY(), 0.001f);
        assertEquals(100f, stream.getX(), 0.001f);
        assertEquals(150f, stream.getY(), 0.001f);
        verify(game).updatePipAutoEnter();
    }
}
