package com.limelight.utils;

import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLSurfaceView;
import android.view.Surface;

import com.limelight.LimeLog;
import com.limelight.preferences.PreferenceConfiguration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import static android.opengl.GLES20.*;
import static com.limelight.utils.ReflectivePaddingInt8Minimal.PIXELS;
import static com.limelight.utils.ReflectivePaddingInt8Minimal.SIZE;

/** Artemis MiDaS side-by-side conversion. At most one frame is in inference. */
public final class Stereo3DRenderer implements GLSurfaceView.Renderer, AutoCloseable {
    public interface OnSurfaceReadyListener {
        void onStereo3DSurfaceReady(Surface surface);
    }

    public static volatile float fps, threeDFps, drawDelay;
    public static volatile String renderer = "CPU";
    public static volatile boolean isActive;

    private static final int EXTERNAL = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    private final GLSurfaceView view;
    private final PreferenceConfiguration prefs;
    private final OnSurfaceReadyListener listener;
    private final boolean movie;
    private final StereoDepthEstimator estimator = new StereoDepthEstimator();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ByteBuffer pixels = ByteBuffer.allocateDirect(PIXELS * 4).order(ByteOrder.nativeOrder());
    private final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] transform = new float[16];
    private final AtomicBoolean frameAvailable = new AtomicBoolean();
    private final int[] textures = new int[3];
    private final int[] framebuffer = new int[1];
    private Future<ByteBuffer> pending;
    private SurfaceTexture video;
    private Surface surface;
    private volatile boolean closed;
    private boolean hasDepth, inferenceFailed;
    private int program, position, matrix, parallax;
    private int width, height, draws, maps;
    private long statsStart, totalDrawNs;

    public Stereo3DRenderer(GLSurfaceView view, PreferenceConfiguration prefs, OnSurfaceReadyListener listener) {
        this.view = view;
        this.prefs = prefs;
        this.listener = listener;
        movie = prefs.renderMode == 2;
        quad.put(new float[] {-1, -1, 1, -1, -1, 1, 1, 1}).flip();
    }

    @Override
    public synchronized void onSurfaceCreated(GL10 gl, EGLConfig config) {
        if (closed) return;
        try {
            createProgram();
            createTextures();
            video = new SurfaceTexture(textures[0]);
            video.setDefaultBufferSize(prefs.width, prefs.height);
            video.setOnFrameAvailableListener(texture -> {
                if (!closed && frameAvailable.compareAndSet(false, true)) view.requestRender();
            });
            surface = new Surface(video);
            worker.execute(() -> {
                try {
                    estimator.open(view.getContext().getAssets());
                    if (!closed) listener.onStereo3DSurfaceReady(surface);
                } catch (IOException | RuntimeException | LinkageError e) {
                    LimeLog.warning("Unable to load MiDaS: " + e);
                    if (!closed) listener.onStereo3DSurfaceReady(null);
                }
            });
        } catch (RuntimeException | LinkageError e) {
            LimeLog.warning("Unable to start stereo renderer: " + e);
            listener.onStereo3DSurfaceReady(null);
        }
    }

    private void createProgram() {
        program = glCreateProgram();
        attachShader(GL_VERTEX_SHADER, ShaderUtils.VERTEX);
        attachShader(GL_FRAGMENT_SHADER, ShaderUtils.FRAGMENT);
        glLinkProgram(program);
        int[] status = new int[1];
        glGetProgramiv(program, GL_LINK_STATUS, status, 0);
        if (status[0] == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        position = glGetAttribLocation(program, "position");
        matrix = glGetUniformLocation(program, "transform");
        parallax = glGetUniformLocation(program, "parallax");
        glUniform1i(glGetUniformLocation(program, "video"), 0);
        glUniform1i(glGetUniformLocation(program, "depthMap"), 1);
        glUniform1f(glGetUniformLocation(program, "convergence"), prefs.convergenceRatio);
        glUniform1f(glGetUniformLocation(program, "balance"), prefs.balanceShift);
    }

    private void attachShader(int type, String code) {
        int shader = glCreateShader(type);
        glShaderSource(shader, code);
        glCompileShader(shader);
        glAttachShader(program, shader);
        glDeleteShader(shader);
    }

    private void createTextures() {
        glGenTextures(3, textures, 0);
        for (int i = 0; i < textures.length; i++) {
            int target = i == 0 ? EXTERNAL : GL_TEXTURE_2D;
            glBindTexture(target, textures[i]);
            glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(target, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(target, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            if (i != 0) {
                int format = i == 1 ? GL_LUMINANCE : GL_RGBA;
                glTexImage2D(target, 0, format, SIZE, SIZE, 0, format, GL_UNSIGNED_BYTE, null);
            }
        }
        glGenFramebuffers(1, framebuffer, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[0]);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[2], 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete depth input framebuffer");
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        this.width = width;
        this.height = height;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (closed || !frameAvailable.getAndSet(false)) return;
        long start = System.nanoTime();
        glActiveTexture(GL_TEXTURE0);
        video.updateTexImage();
        video.getTransformMatrix(transform);
        glUseProgram(program);
        glBindTexture(EXTERNAL, textures[0]);
        glUniformMatrix4fv(matrix, 1, false, transform, 0);
        glVertexAttribPointer(position, 2, GL_FLOAT, false, 0, quad);
        glEnableVertexAttribArray(position);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, textures[1]);

        if (pending != null && pending.isDone()) consumeDepth();
        if (pending == null && !inferenceFailed && !closed) {
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[0]);
            draw(0, SIZE, SIZE, 0);
            pixels.clear();
            glReadPixels(0, 0, SIZE, SIZE, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            synchronized (this) {
                if (closed) return;
                pending = worker.submit(() -> estimator.estimate(pixels, movie));
            }
        }
        // Movie mode pairs the depth map with its frame. Never stall Android's
        // GL thread indefinitely if inference fails or a delegate stops responding.
        if (movie && pending != null) consumeDepth();
        float strength = hasDepth ? prefs.parallaxDepth * 0.042f : 0;
        draw(0, width / 2, height, -strength);
        draw(width / 2, width - width / 2, height, strength);
        updateStats(start);
    }

    private void consumeDepth() {
        try {
            ByteBuffer depth = pending.get(100, TimeUnit.MILLISECONDS);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, SIZE, SIZE, GL_LUMINANCE, GL_UNSIGNED_BYTE, depth);
            hasDepth = true;
            pending = null;
            maps++;
        } catch (TimeoutException timeout) {
            // Reuse the last map for this frame and collect the result on the next one.
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException failure) {
            LimeLog.warning("Stereo depth disabled: " + failure.getCause());
            inferenceFailed = true;
            hasDepth = false;
            pending = null;
            renderer = "SBS";
        }
    }

    private void draw(int x, int w, int h, float shift) {
        glViewport(x, 0, w, h);
        glUniform1f(parallax, shift);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    private void updateStats(long start) {
        isActive = true;
        if (statsStart == 0) statsStart = start;
        long end = System.nanoTime();
        totalDrawNs += end - start;
        draws++;
        if (end - statsStart >= 1_000_000_000L) {
            fps = draws * 1_000_000_000f / (end - statsStart);
            threeDFps = maps * 1_000_000_000f / (end - statsStart);
            drawDelay = totalDrawNs / (draws * 1_000_000f);
            totalDrawNs = draws = maps = 0;
            statsStart = end;
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        isActive = false;
        fps = threeDFps = drawDelay = 0;
        // GLSurfaceView tears down its context and GL resources on detach.
        // Queue native cleanup behind any ongoing inference on the same thread.
        worker.execute(estimator::close);
        worker.shutdown();
        if (surface != null) surface.release();
        if (video != null) {
            video.setOnFrameAvailableListener(null);
            video.release();
        }
    }
}
