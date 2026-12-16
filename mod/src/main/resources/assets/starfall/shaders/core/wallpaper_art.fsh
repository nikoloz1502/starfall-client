#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec2 uv;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    float flags = ColorModulator.w;
    float screenAspect = max(0.25, ColorModulator.z);
    vec2 resolution = vec2(220.0 * screenAspect, 220.0);
    vec2 screen = flags >= 4.0 ? (floor(uv * resolution) + 0.5) / resolution : uv;

    // Cover-fit 16:9 artwork into any window aspect ratio
    float imgAspect = 16.0 / 9.0;
    vec2 centered = screen - 0.5;
    if (screenAspect > imgAspect) {
        centered.y *= imgAspect / screenAspect;
    } else {
        centered.x *= screenAspect / imgAspect;
    }

    // Subtle living Ken Burns breathing pan/zoom (freezes cleanly when animations are off)
    float t = ColorModulator.x;
    float zoom = 0.945 + 0.020 * sin(t * 0.16);
    vec2 drift = vec2(sin(t * 0.13) * 0.015, cos(t * 0.105) * 0.010);
    vec2 p = centered * zoom + 0.5 + drift;
    vec2 texUv = clamp(vec2(p.x, 1.0 - p.y), 0.001, 0.999);

    vec3 color = texture(Sampler0, texUv).rgb;

    // Very delicate animated atmospheric shimmer/motes so the art breathes softly without obscuring it
    vec2 gridUv = screen * vec2(screenAspect * 10.0, 10.0) + vec2(t * 0.06, -t * 0.04);
    vec2 id = floor(gridUv);
    vec2 f = fract(gridUv) - 0.5;
    float r = hash21(id);
    if (r > 0.86) {
        vec2 off = vec2(hash21(id + 7.1) - 0.5, hash21(id + 13.7) - 0.5) * 0.65;
        float d = length(f - off);
        float twinkle = 0.5 + 0.5 * sin(t * (1.2 + r * 2.4) + r * 28.0);
        float mote = smoothstep(0.09, 0.0, d) * twinkle * 0.16;
        color += vec3(0.92, 0.96, 1.0) * mote;
    }

    if (mod(flags, 2.0) > 0.5) {
        float light = dot(color, vec3(0.299, 0.587, 0.114));
        color = mix(color, ModelOffset * (light * 1.45 + 0.05), 0.22);
    }

    fragColor = vec4(color, 1.0);
}
