#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Starfall Vanilla+ Ultra-Optimized Single-Pass World Shader (100% OpenGL 3.3 / Blaze3D safe — single InSampler!)
// Uniform packing via DynamicTransforms:
//   ColorModulator: x = strength, y = bloom, z = fog/atmosphere, w = ao/contrast
//   ModelOffset:    x = sunHeight (-1..1), y = sunset (0..1), z = rain (0..1)
//   ModelViewMat[0]: (texelX, texelY, 0.0, 0.0)
//   ModelViewMat[1]: (skyR, skyG, skyB, dimKind [0=overworld,1=nether,2=end])
//   ModelViewMat[2]: (sunScreenX, sunScreenY, sunFacing, quality [0=ultraFPS,1=balanced,2=rich])
//   ModelViewMat[3]: (preset [0=vanilla+,1=trailer,2=cozy,3=crisp], goldenHour, underWater, 0.0)

uniform sampler2D InSampler;

in vec2 uv;
out vec4 fragColor;

vec3 vanillaFilmic(vec3 x) {
    // Gentle highlight roll-off preserving iconic vanilla Minecraft colours
    vec3 a = x * (2.35 * x + 0.12);
    vec3 b = x * (2.15 * x + 0.56) + 0.05;
    return clamp(mix(x, a / b, 0.42), 0.0, 1.0);
}

void main() {
    vec3 base = texture(InSampler, uv).rgb;
    float strength = clamp(ColorModulator.x, 0.0, 1.5);
    if (strength <= 0.001) {
        fragColor = vec4(base, 1.0);
        return;
    }

    float bloomAmt   = ColorModulator.y;
    float fogAmt     = ColorModulator.z;
    float aoAmt      = ColorModulator.w;

    float sunHeight  = ModelOffset.x;
    float sunset     = ModelOffset.y;
    float rain       = ModelOffset.z;

    vec2 texel       = ModelViewMat[0].xy;
    vec3 skyCol      = ModelViewMat[1].rgb;
    float dimKind    = ModelViewMat[1].w;

    vec2 sunPos      = ModelViewMat[2].xy;
    float sunFacing  = ModelViewMat[2].z;
    float quality    = ModelViewMat[2].w;

    float preset     = ModelViewMat[3].x;
    float goldenAmt  = ModelViewMat[3].y;
    float underWater = ModelViewMat[3].z;

    vec3 col = base;
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));

    // 1. Local Shadow Depth & Soft Vanilla Contrast (4 fast taps, disabled in Ultra-FPS)
    vec3 nAvg = base;
    if (quality >= 0.5 && (aoAmt > 0.01 || bloomAmt > 0.01)) {
        vec2 o1 = texel * 2.2;
        vec3 s0 = texture(InSampler, clamp(uv + vec2( o1.x,  o1.y), vec2(0.001), vec2(0.999))).rgb;
        vec3 s1 = texture(InSampler, clamp(uv + vec2(-o1.x,  o1.y), vec2(0.001), vec2(0.999))).rgb;
        vec3 s2 = texture(InSampler, clamp(uv + vec2( o1.x, -o1.y), vec2(0.001), vec2(0.999))).rgb;
        vec3 s3 = texture(InSampler, clamp(uv + vec2(-o1.x, -o1.y), vec2(0.001), vec2(0.999))).rgb;
        nAvg = (s0 + s1 + s2 + s3) * 0.25;

        if (aoAmt > 0.01) {
            float nLum = dot(nAvg, vec3(0.2126, 0.7152, 0.0722));
            // Pixels darker than local neighbourhood sit in block crevices -> gentle cool-tinted shadow depth
            float crevice = clamp((nLum - lum) * 2.4, 0.0, 0.45);
            float highlight = clamp((lum - nLum) * 1.15, 0.0, 0.22);
            float shadowMul = 1.0 - crevice * 0.52 * aoAmt;
            col *= mix(vec3(0.90, 0.94, 1.06) * shadowMul, vec3(1.0), shadowMul);
            col += col * highlight * 0.26 * aoAmt;
        }
    }

    // 2. Vanilla-Preserving Sunlight, Golden Hour & Warm Torch Glow
    if (dimKind < 0.5) {
        float day = smoothstep(-0.18, 0.25, sunHeight);
        // Detect warm light sources (torches, lanterns, fire, lava, sunset clouds)
        float warmLight = smoothstep(0.42, 0.92, col.r) * smoothstep(0.08, 0.52, col.r - col.b);

        // Cool blue shadow lift + warm sunlit highlights (signature Minecraft Trailer palette)
        vec3 coolShadow = mix(vec3(0.88, 0.93, 1.08), vec3(0.94, 0.97, 1.05), day);
        vec3 warmSun    = mix(vec3(0.94, 0.96, 1.06), vec3(1.07, 1.03, 0.95), day);
        vec3 goldTint   = vec3(1.18, 0.95, 0.74);
        warmSun = mix(warmSun, goldTint, sunset * goldenAmt * (1.0 - rain * 0.75) * 0.72);

        vec3 grade = mix(coolShadow, warmSun, smoothstep(0.16, 0.72, lum));
        if (preset > 1.5 && preset < 2.5) {
            // Warm Cozy preset
            grade *= vec3(1.07, 1.01, 0.90);
        } else if (preset > 0.5 && preset < 1.5) {
            // Minecraft Trailer preset: richer shadow-light separation
            grade *= mix(vec3(0.93, 0.96, 1.06), vec3(1.08, 1.04, 0.96), smoothstep(0.22, 0.78, lum));
        }
        col *= grade;

        // Cozy amber torch / lantern radiance
        col += vec3(0.11, 0.052, 0.008) * warmLight * (0.45 + 0.65 * (1.0 - day));
    } else if (dimKind < 1.5) {
        // Nether: warm ember glow & rich crimson shadows
        col *= mix(vec3(0.96, 0.88, 0.88), vec3(1.12, 0.98, 0.86), smoothstep(0.2, 0.8, lum));
    } else {
        // The End: luminous violet-cyan clarity
        col *= mix(vec3(0.92, 0.90, 1.08), vec3(1.06, 1.02, 1.12), smoothstep(0.2, 0.8, lum));
    }

    // 3. Soft Atmospheric Horizon Haze & Underwater Tint
    if (fogAmt > 0.01) {
        if (underWater > 0.5) {
            float depthFade = smoothstep(0.15, 0.95, abs(uv.y - 0.45) + 0.25);
            col = mix(col * vec3(0.88, 1.02, 1.09), vec3(0.12, 0.44, 0.68), 0.16 * fogAmt * depthFade);
        } else if (dimKind < 0.5) {
            float horizonBand = exp(-pow((uv.y - 0.52) / 0.28, 2.0));
            float brightMask = smoothstep(0.32, 0.85, lum);
            vec3 sunHaze = vec3(1.06, 0.68, 0.40);
            vec3 hazeCol = mix(skyCol, sunHaze, sunset * goldenAmt * (1.0 - rain * 0.75) * 0.68);
            col = mix(col, hazeCol, horizonBand * brightMask * 0.22 * fogAmt);
        }
    }

    // 4. Warm Vanilla Bloom (4-tap in Ultra-FPS / Balanced, 8-tap wide halo in Rich!)
    if (bloomAmt > 0.01) {
        vec3 glowAcc = vec3(0.0);
        if (quality < 0.5) {
            vec2 o = texel * 3.0;
            vec3 b0 = texture(InSampler, clamp(uv + vec2( o.x,  o.y), vec2(0.001), vec2(0.999))).rgb;
            vec3 b1 = texture(InSampler, clamp(uv + vec2(-o.x,  o.y), vec2(0.001), vec2(0.999))).rgb;
            vec3 b2 = texture(InSampler, clamp(uv + vec2( o.x, -o.y), vec2(0.001), vec2(0.999))).rgb;
            vec3 b3 = texture(InSampler, clamp(uv + vec2(-o.x, -o.y), vec2(0.001), vec2(0.999))).rgb;
            glowAcc = (b0 + b1 + b2 + b3) * 0.25;
        } else {
            // Wide soft ring (4 taps) combined with tight ring (nAvg) for silky bloom!
            vec2 o2 = texel * (quality > 1.5 ? 6.5 : 4.8);
            vec3 w0 = texture(InSampler, clamp(uv + vec2( o2.x,  0.0), vec2(0.001), vec2(0.999))).rgb;
            vec3 w1 = texture(InSampler, clamp(uv + vec2(-o2.x,  0.0), vec2(0.001), vec2(0.999))).rgb;
            vec3 w2 = texture(InSampler, clamp(uv + vec2( 0.0,  o2.y), vec2(0.001), vec2(0.999))).rgb;
            vec3 w3 = texture(InSampler, clamp(uv + vec2( 0.0, -o2.y), vec2(0.001), vec2(0.999))).rgb;
            vec3 wide = (w0 + w1 + w2 + w3) * 0.25;
            glowAcc = mix(nAvg, wide, 0.58);
        }
        float bLum = dot(glowAcc, vec3(0.2126, 0.7152, 0.0722));
        float hi = smoothstep(0.66, 1.05, bLum);
        col += glowAcc * hi * bloomAmt * 0.62;
    }

    // 5. Soft Golden-Hour Sun Atmospheric Halo (masked by bright sky pixels so it never bleeds over dark interiors!)
    if (dimKind < 0.5 && underWater < 0.5 && sunFacing > 0.02 && rain < 0.85 && goldenAmt > 0.01) {
        vec2 toSun = sunPos - uv;
        float sunDist = length(toSun * vec2(1.55, 1.0));
        float halo = exp(-sunDist * 2.8) * sunFacing * (1.0 - rain) * (0.42 + 0.58 * sunset);
        float skyMask = smoothstep(0.30, 0.72, lum);
        vec3 sunCol = mix(vec3(1.0, 0.94, 0.80), vec3(1.0, 0.60, 0.28), sunset);
        col += sunCol * halo * (0.35 + 0.65 * skyMask) * 0.36 * goldenAmt;
    }

    // 6. Clean Vanilla+ Vibrance & Soft Filmic Tone Balance
    float l2 = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float mx = max(col.r, max(col.g, col.b));
    float mn = min(col.r, min(col.g, col.b));
    float vibTarget = (preset > 0.5 && preset < 1.5) ? 1.22 : (preset > 2.5 ? 1.08 : 1.15);
    float vib = mix(1.0, vibTarget, 1.0 - (mx - mn));
    col = mix(vec3(l2), col, vib);
    col = vanillaFilmic(col);

    // Subtle soft contrast boost for crisp vanilla blocks
    col = clamp((col - 0.5) * 1.05 + 0.5, 0.0, 1.0);

    vec3 outCol = mix(base, col, clamp(strength, 0.0, 1.0));
    fragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
}
