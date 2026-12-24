#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec3 viewDir;
out vec4 fragColor;

vec3 hsv2rgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0/3.0, 1.0/3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}
vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0/3.0, 2.0/3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-6)), d / (q.x + 1e-6), q.x);
}
vec3 hueShift(vec3 rgb, float s) {
    vec3 h = rgb2hsv(rgb);
    h.x = fract(h.x + s);
    return hsv2rgb(h);
}

vec3 sampleGamma(vec3 d, float t, int mode) {
    vec3 c1 = TextureMat[0].rgb;
    vec3 c2 = TextureMat[1].rgb;
    vec3 c3 = TextureMat[2].rgb;
    vec3 c4 = TextureMat[3].rgb;
    if (mode == 1) return c1;
    float p = fract(atan(d.z, d.x) / 6.2831853 + d.y * 0.45 + t * 0.035);
    if (mode == 2) {
        float k = 0.5 - 0.5 * cos(p * 6.2831853);
        return mix(c1, c2, k);
    }
    if (mode == 3) {
        float x = p * 3.0;
        if (x < 1.0) return mix(c1, c2, x);
        if (x < 2.0) return mix(c2, c3, x - 1.0);
        return mix(c3, c1, x - 2.0);
    }
    float x = p * 4.0;
    if (x < 1.0) return mix(c1, c2, x);
    if (x < 2.0) return mix(c2, c3, x - 1.0);
    if (x < 3.0) return mix(c3, c4, x - 2.0);
    return mix(c4, c1, x - 3.0);
}

void main() {
    vec3 d = normalize(viewDir);
    float t = ColorModulator.x * ModelOffset.y;
    // Smooth equirectangular spherical projection around the whole sky!
    float u = fract(atan(d.z, d.x) / 6.2831853 + 0.5 + t * 0.008);
    float v = clamp(0.5 - asin(clamp(d.y, -1.0, 1.0)) / 3.1415926, 0.002, 0.998);
    vec3 rgb = texture(Sampler0, vec2(u, v)).rgb;

    if (ModelOffset.x > 0.001) {
        rgb = hueShift(rgb, ModelOffset.x);
    }
    int colorMode = int(TextureMat[0].w + 0.5);
    float strength = clamp(TextureMat[1].w, 0.0, 1.0);
    if (colorMode >= 1 && strength > 0.01) {
        vec3 gc = sampleGamma(d, t, colorMode);
        float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
        vec3 tinted = mix(rgb * (gc * 1.45 + 0.18), gc * (0.35 + lum * 0.95), 0.5);
        rgb = mix(rgb, tinted, strength);
    }
    fragColor = vec4(clamp(rgb, 0.0, 1.0), clamp(ColorModulator.z, 0.0, 1.0));
}
