package com.limelight.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.PanZoomHandler;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class StreamViewLayoutTest {
    private final Context context = ApplicationProvider.getApplicationContext();
    private final FrameLayout parent = new FrameLayout(context);
    private final StreamView stream = new StreamView(context);

    private void attach(boolean top) {
        parent.addView(stream, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER));
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.alignDisplayTopCenter = top;
        new PanZoomHandler(context, null, stream, config);
    }

    private void layout(int width, int height) {
        parent.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        parent.layout(0, 0, width, height);
    }

    private void assertFrame(int left, int top, int right, int bottom) {
        assertEquals(left, stream.getX(), 0f);
        assertEquals(top, stream.getY(), 0f);
        assertEquals(right, stream.getX() + stream.getWidth(), 0f);
        assertEquals(bottom, stream.getY() + stream.getHeight(), 0f);
    }

    @Test
    public void returningFromWindowedModeClearsTopAndRightInsets() {
        attach(false);
        stream.setDesiredAspectRatio(16.0 / 9);
        WindowInsetsCompat bars = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 48, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 80, 0))
                .build();
        stream.applyStreamInsets(bars, false, true);
        layout(2000, 1128);
        assertFrame(0, 48, 1920, 1128);
        // The same visible bars, now transient, should leave no gap.
        stream.applyStreamInsets(bars, false, false);
        layout(1920, 1080);
        assertFrame(0, 0, 1920, 1080);
    }

    @Test
    public void fitKeepsBothDesktopEdgesVisibleOnEitherCutoutSide() {
        attach(false);
        stream.setDesiredAspectRatio(16.0 / 9);
        stream.applyStreamInsets(cutout(0, 80), false, false);
        layout(2000, 1080);
        assertFrame(0, 0, 1920, 1080);
        stream.applyStreamInsets(cutout(80, 0), false, false);
        layout(2000, 1080);
        assertFrame(80, 0, 2000, 1080);
        stream.applyStreamInsets(cutout(80, 0), true, false);
        layout(2000, 1080);
        assertFrame(40, 0, 1960, 1080);
    }

    private WindowInsetsCompat cutout(int left, int right) {
        return new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(left, 0, right, 0))
                .build();
    }

    @Test
    public void preservesTopAlignmentAndUpdatesFillWithoutChangingWindow() {
        attach(true);
        stream.setDesiredAspectRatio(16.0 / 9);
        layout(1280, 800);
        assertFrame(0, 0, 1280, 720);
        stream.setFillDisplay(true);
        layout(1280, 800);
        assertFrame(-71, 0, 1351, 800);
        stream.setDesiredAspectRatio(0);
        layout(1280, 800);
        assertFrame(0, 0, 1280, 800);
    }

    @Test
    public void roundsFractionalPixelsAndRepositionsWhenOnlyParentChanges() {
        attach(false);
        stream.setDesiredAspectRatio(16.0 / 9);
        layout(1365, 768);
        assertFrame(0, 0, 1365, 768);
        layout(1365, 868);
        assertFrame(0, 50, 1365, 818);
    }
}
