package com.limelight.utils;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.os.Build;

import com.limelight.LimeLog;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.gpu.GpuDelegate;
import org.tensorflow.lite.nnapi.NnApiDelegate;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

import static com.limelight.utils.ReflectivePaddingInt8Minimal.PIXELS;

/** Open, run, and close all delegates on the same inference thread. */
final class StereoDepthEstimator implements AutoCloseable {
    private final ReflectivePaddingInt8Minimal frames = new ReflectivePaddingInt8Minimal();
    private final ByteBuffer input = ByteBuffer.allocateDirect(PIXELS * 3).order(ByteOrder.nativeOrder());
    private final ByteBuffer output = ByteBuffer.allocateDirect(PIXELS).order(ByteOrder.nativeOrder());
    private Interpreter interpreter;
    private GpuDelegate gpu;
    private NnApiDelegate nnapi;
    private MappedByteBuffer model;

    void open(AssetManager assets) throws IOException {
        try (AssetFileDescriptor file = assets.openFd("midas-midas-v2-w8a8.tflite");
             FileInputStream stream = file.createInputStream()) {
            model = stream.getChannel().map(FileChannel.MapMode.READ_ONLY,
                    file.getStartOffset(), file.getDeclaredLength());
        }
        try {
            gpu = new GpuDelegate();
            interpreter = new Interpreter(model, new Interpreter.Options().addDelegate(gpu));
            Stereo3DRenderer.renderer = "GPU";
            return;
        } catch (RuntimeException | LinkageError e) {
            LimeLog.warning("MiDaS GPU unavailable: " + e);
            close();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                nnapi = new NnApiDelegate();
                interpreter = new Interpreter(model, new Interpreter.Options().addDelegate(nnapi));
                Stereo3DRenderer.renderer = "NNAPI";
                return;
            } catch (RuntimeException | LinkageError e) {
                LimeLog.warning("MiDaS NNAPI unavailable: " + e);
                close();
            }
        }
        openCpu();
    }

    private void openCpu() {
        interpreter = new Interpreter(model, new Interpreter.Options().setNumThreads(3));
        Stereo3DRenderer.renderer = "CPU";
    }

    ByteBuffer estimate(ByteBuffer rgba, boolean movie) {
        frames.prepare(rgba, input, movie);
        output.clear();
        try {
            interpreter.run(input, output);
        } catch (RuntimeException | LinkageError e) {
            if (gpu == null && nnapi == null) throw e;
            LimeLog.warning("Switching MiDaS inference to CPU: " + e);
            close();
            openCpu();
            input.rewind();
            output.clear();
            interpreter.run(input, output);
        }
        frames.normalize(output);
        return output;
    }

    @Override
    public void close() {
        if (interpreter != null) interpreter.close();
        if (gpu != null) gpu.close();
        if (nnapi != null) nnapi.close();
        interpreter = null;
        gpu = null;
        nnapi = null;
    }
}
