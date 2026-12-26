package com.limelight.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;

import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.StreamSettings;
import com.limelight.utils.Stereo3DRenderer;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/** Exercises the packaged model and GL shaders without a paired streaming host. */
@SdkSuppress(minSdkVersion = 26)
public class StreamRenderingTest {
    @Test public void direct() throws Exception { render(0); }
    @Test public void stereo() throws Exception { render(1); }
    @Test public void movie() throws Exception { render(2); }

    private void render(int mode) throws Exception {
        try (ActivityScenario<StreamSettings> activity = ActivityScenario.launch(StreamSettings.class)) {
            CountDownLatch ready = new CountDownLatch(1);
            PreferenceConfiguration prefs = new PreferenceConfiguration();
            prefs.renderMode = mode;
            prefs.width = 640;
            prefs.height = 360;
            prefs.parallaxDepth = 1;
            prefs.convergenceRatio = prefs.balanceShift = 0.5f;
            StreamContainer[] container = new StreamContainer[1];
            activity.onActivity(screen -> {
                StreamContainer view = new StreamContainer(screen, null);
                container[0] = view;
                view.attachSurface(new SurfaceHolder.Callback() {
                    @Override public void surfaceCreated(SurfaceHolder holder) {}
                    @Override public void surfaceDestroyed(SurfaceHolder holder) {}
                    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                        ready.countDown();
                    }
                }, prefs);
                screen.setContentView(view);
            });
            assertTrue("No decoder surface", ready.await(40, TimeUnit.SECONDS));
            assertEquals("Unexpected 2D fallback", mode, prefs.renderMode);
            Surface input = container[0].getSurface();
            Paint paint = new Paint();
            paint.setColor(Color.RED);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            do {
                Canvas frame = input.lockCanvas(null);
                frame.drawColor(Color.BLUE);
                frame.drawRect(0, 0, frame.getWidth() * 0.5f, frame.getHeight(), paint);
                input.unlockCanvasAndPost(frame);
                Thread.sleep(80);
            } while (mode != 0 && Stereo3DRenderer.threeDFps == 0 && System.nanoTime() < deadline);
            if (mode != 0) assertTrue("No depth map produced", Stereo3DRenderer.threeDFps > 0);
            CountDownLatch copied = new CountDownLatch(1);
            Bitmap result = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
            AtomicInteger status = new AtomicInteger();
            activity.onActivity(screen -> PixelCopy.request((SurfaceView) container[0].getChildAt(0), result,
                    code -> { status.set(code); copied.countDown(); }, new Handler(Looper.getMainLooper())));
            assertTrue(copied.await(5, TimeUnit.SECONDS));
            assertEquals(PixelCopy.SUCCESS, status.get());
            assertTrue("Left pixel " + Integer.toHexString(result.getPixel(40, 90)),
                    Color.red(result.getPixel(40, 90)) > 200);
            assertTrue(Color.blue(result.getPixel(280, 90)) > 200);
            if (mode != 0) {
                assertTrue(Color.blue(result.getPixel(120, 90)) > 200);
                assertTrue(Color.red(result.getPixel(200, 90)) > 200);
            }
        }
    }
}
