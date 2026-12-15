#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// ColorModulator: x = saturation, y = contrast, z = brightness, w = vibrance
// ModelOffset: x = vignette strength, y = warmth (-1..1)

uniform sampler2D InSampler;

in vec2 uv;

out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, uv).rgb;
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    // vibrance boosts dull colours more than already saturated ones
    float maxc = max(c.r, max(c.g, c.b));
    float minc = min(c.r, min(c.g, c.b));
    float sat = maxc - minc;
    float s = ColorModulator.x * (1.0 + ColorModulator.w * (1.0 - sat));
    c = mix(vec3(lum), c, s);
    c = (c - 0.5) * ColorModulator.y + 0.5;
    c *= ColorModulator.z;
    c += vec3(0.06, 0.0, -0.06) * ModelOffset.y;
    float vig = smoothstep(0.85, 0.25, length(uv - 0.5));
    c *= mix(1.0, vig, ModelOffset.x);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
