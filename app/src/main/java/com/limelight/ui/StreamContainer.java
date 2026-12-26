package com.limelight.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.Stereo3DRenderer;

/** One input/zoom coordinate space for direct decoding and side-by-side rendering. */
public final class StreamContainer extends StreamView implements SurfaceHolder.Callback {
    private SurfaceView output;
    private SurfaceHolder.Callback callback;
    private Stereo3DRenderer stereo;
    private Surface decoderSurface;
    private boolean created;
    private int format;

    public StreamContainer(Context context, AttributeSet attrs) {
        super(context, attrs);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    public void attachSurface(SurfaceHolder.Callback callback, PreferenceConfiguration prefs) {
        this.callback = callback;
        if (prefs.renderMode != 0) {
            ActivityManager manager = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (manager.getDeviceConfigurationInfo().reqGlEsVersion >= 0x30000) {
                GLSurfaceView gl = new GLSurfaceView(getContext());
                gl.setEGLContextClientVersion(3);
                stereo = new Stereo3DRenderer(gl, prefs, surface -> post(() -> {
                    if (output != gl || !created || callback != this.callback) return;
                    if (surface == null) {
                        fallbackToDirect(prefs);
                    } else if (surface.isValid()) {
                        decoderSurface = surface;
                        notifyReady();
                    }
                }));
                gl.setRenderer(stereo);
                gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
                install(gl);
            } else {
                fallbackToDirect(prefs);
            }
        } else {
            install(new SurfaceView(getContext()));
        }
    }

    private void install(SurfaceView view) {
        output = view;
        view.getHolder().addCallback(this);
        addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void fallbackToDirect(PreferenceConfiguration prefs) {
        if (output != null) {
            removeView(output);
            if (stereo != null) stereo.close();
            stereo = null;
        }
        prefs.renderMode = 0;
        requestApplyInsets();
        if (prefs.videoScaleMode != PreferenceConfiguration.ScaleMode.STRETCH) {
            setDesiredAspectRatio((double) prefs.width / prefs.height);
            setFillDisplay(prefs.videoScaleMode == PreferenceConfiguration.ScaleMode.FILL);
        }
        Toast.makeText(getContext(), R.string.stereo_unavailable, Toast.LENGTH_LONG).show();
        install(new SurfaceView(getContext()));
    }

    public Surface getSurface() {
        return decoderSurface;
    }

    private void notifyReady() {
        if (created && decoderSurface != null && decoderSurface.isValid() && callback != null &&
                output.getWidth() > 0 && output.getHeight() > 0) {
            callback.surfaceChanged(output.getHolder(), format, output.getWidth(), output.getHeight());
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        created = true;
        if (callback != null) callback.surfaceCreated(holder);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        this.format = format;
        if (stereo == null) decoderSurface = holder.getSurface();
        notifyReady();
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        created = false;
        decoderSurface = null;
        if (callback != null) callback.surfaceDestroyed(holder);
        if (stereo != null) stereo.close();
    }

    public void release() {
        callback = null;
        if (stereo != null) stereo.close();
    }
}
