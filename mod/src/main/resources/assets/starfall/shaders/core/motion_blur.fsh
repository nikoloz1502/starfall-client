#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// ColorModulator: x = velX (screen UV), y = velY (screen UV), z = radialStrength, w = accumMix (0..0.88)
// ModelOffset:    x = samples (6..16), y = strength (0..1), z = timeFrac (for subtle dither)

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

in vec2 uv;
out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec2 vel = ColorModulator.xy;
    float radial = ColorModulator.z;
    float accum = ColorModulator.w;
    int samples = clamp(int(ModelOffset.x + 0.5), 4, 16);

    // Combine camera turn velocity + optional sprint radial motion outward from crosshair
    vec2 fromCenter = uv - 0.5;
    float edgeBoost = 0.65 + 0.70 * length(fromCenter);
    vec2 blurVec = vel * edgeBoost + fromCenter * radial * length(fromCenter);
    float mag = length(blurVec);

    vec3 curr;
    if (mag > 0.0005 && samples > 1) {
        // Clamp max smear so fast 180-deg flicks stay smooth & readable
        vec2 stepVec = blurVec * min(mag, 0.075) / max(mag, 1e-5);
        float dither = (hash12(gl_FragCoord.xy + ModelOffset.z * 71.0) - 0.5) / float(samples);
        vec3 sum = vec3(0.0);
        float wSum = 0.0;
        for (int i = 0; i < 16; i++) {
            if (i >= samples) break;
            float t = (float(i) + 0.5) / float(samples) - 0.5 + dither;
            // Smooth bell weight so center stays crispest and edges feather cleanly
            float w = 1.0 - 0.55 * abs(t * 2.0);
            vec2 sampleUv = clamp(uv + stepVec * t, vec2(0.001), vec2(0.999));
            sum += texture(InSampler, sampleUv).rgb * w;
            wSum += w;
        }
        curr = sum / max(wSum, 1e-4);
    } else {
        curr = texture(InSampler, uv).rgb;
    }

    if (accum > 0.005) {
        vec3 prev = texture(PrevSampler, uv).rgb;
        curr = mix(curr, prev, clamp(accum, 0.0, 0.88));
    }

    fragColor = vec4(clamp(curr, 0.0, 1.0), 1.0);
}
