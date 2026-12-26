package com.limelight.utils;

import java.nio.ByteBuffer;

/** Reusable uint8 frame buffers for the 256 x 256 MiDaS model. */
final class ReflectivePaddingInt8Minimal {
    static final int SIZE = 256;
    static final int PIXELS = SIZE * SIZE;
    private static final int BAND = SIZE * 15 / 100;
    private final byte[] rgba = new byte[PIXELS * 4];
    private final byte[] rgb = new byte[PIXELS * 3];
    private final byte[] raw = new byte[PIXELS];
    private final byte[] depth = new byte[PIXELS];
    private boolean firstFrame = true;

    // OpenGL reads bottom-up RGBA, while MiDaS accepts top-down RGB. Reflect
    // the outer rows for letterboxed movies so black bars do not dominate depth.
    void prepare(ByteBuffer pixels, ByteBuffer input, boolean movie) {
        pixels.rewind();
        pixels.get(rgba);
        int dst = 0;
        for (int y = 0; y < SIZE; y++) {
            int edge = Math.min(y, SIZE - 1 - y);
            int sourceY = SIZE - 1 - y;
            int src = sourceY * SIZE * 4;
            int reflectedY = y < BAND ? 2 * BAND - 1 - y : 2 * (SIZE - BAND) - 1 - y;
            int reflection = (SIZE - 1 - reflectedY) * SIZE * 4;
            int blend = movie ? Math.min(12, Math.max(0, BAND - edge)) : 0;
            for (int x = 0; x < SIZE; x++, src += 4, reflection += 4) {
                for (int c = 0; c < 3; c++) {
                    int value = rgba[src + c] & 255;
                    if (blend > 0) {
                        value += (((rgba[reflection + c] & 255) - value) * blend) / 12;
                    }
                    rgb[dst++] = (byte) value;
                }
            }
        }
        input.clear();
        input.put(rgb).flip();
    }

    // Normalize the quantized map, damping small depth changes between frames.
    void normalize(ByteBuffer output) {
        output.rewind();
        output.get(raw);
        int min = 255, max = 0;
        for (byte value : raw) {
            min = Math.min(min, value & 255);
            max = Math.max(max, value & 255);
        }
        for (int i = 0; i < PIXELS; i++) {
            int sample = min == max ? 128 : ((raw[i] & 255) - min) * 255 / (max - min);
            int prev = depth[i] & 255;
            if (!firstFrame && Math.abs(sample - prev) < 48) {
                sample = (sample + 2 * prev + 1) / 3;
            }
            depth[i] = (byte) sample;
        }
        firstFrame = false;
        output.clear();
        output.put(depth).flip();
    }
}
