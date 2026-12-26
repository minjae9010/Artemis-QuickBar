package com.limelight.utils;

final class ShaderUtils {
    private ShaderUtils() {}

    static final String VERTEX = """
            attribute vec2 position;
            varying vec2 uv;
            void main() {
                gl_Position = vec4(position, 0.0, 1.0);
                uv = 0.5 * (position + 1.0);
            }
            """;

    // The decoder can crop or flip the video texture. Use the same transform
    // for inference and both eyes, including non-aligned desktop resolutions.
    static final String FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision highp float;
            varying vec2 uv;
            uniform samplerExternalOES video;
            uniform sampler2D depthMap;
            uniform mat4 transform;
            uniform float parallax;
            uniform float convergence;
            uniform float balance;
            void main() {
                vec2 src = uv;
                if (parallax != 0.0) {
                    vec2 p = vec2(uv.x, 1.0 - uv.y);
                    vec2 stepSize = vec2(1.5 / 256.0, 0.0);
                    float depth = 0.5 * texture2D(depthMap, p).r +
                        0.125 * (texture2D(depthMap, p + stepSize).r +
                                 texture2D(depthMap, p - stepSize).r +
                                 texture2D(depthMap, p + stepSize.yx).r +
                                 texture2D(depthMap, p - stepSize.yx).r);
                    float d = depth - convergence;
                    d /= max(0.001, d < 0.0 ? convergence : 1.0 - convergence);
                    float weight = (parallax < 0.0) == (d < 0.0) ? balance : 1.0 - balance;
                    float edge = smoothstep(0.0, 0.10, min(uv.x, 1.0 - uv.x));
                    src.x = clamp(src.x - parallax * d * weight * edge, 0.0, 1.0);
                }
                gl_FragColor = texture2D(video, (transform * vec4(src, 0.0, 1.0)).xy);
            }
            """;
}
