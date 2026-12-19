#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Starfall Vanilla+ Optimized Single-Pass World Shader
// Uniform packing via DynamicTransforms (zero custom UBO overhead!):
//   ColorModulator: x = strength, y = bloom, z = fog, w = ao
//   ModelOffset:    x = sunHeight (-1..1), y = sunset (0..1), z = rain (0..1)
//   ModelViewMat[0]: (texelX, texelY, nearPlane, farPlane)
//   ModelViewMat[1]: (skyR, skyG, skyB, dimKind [0=overworld,1=nether,2=end])
//   ModelViewMat[2]: (sunScreenX, sunScreenY, sunFacing, quality [0=ultraFPS,1=balanced,2=rich])
//   ModelViewMat[3]: (preset [0=vanilla+,1=trailer,2=cozy,3=crisp], goldenHour, underWater, 0)

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

in vec2 uv;
out vec4 fragColor;

float linearDepth(float d, float nearP, float farP) {
    float z = d * 2.0 - 1.0;
    return (2.0 * nearP * farP) / max(0.0001, farP + nearP - z * (farP - nearP));
}

vec3 vanillaFilmic(vec3 x) {
    // Gentle highlight compression that preserves true vanilla Minecraft hues
    vec3 a = x * (2.25 * x + 0.14);
    vec3 b = x * (2.10 * x + 0.60) + 0.055;
    return clamp(mix(x, a / b, 0.36), 0.0, 1.0);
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
    float nearP      = ModelViewMat[0].z;
    float farP       = ModelViewMat[0].w;

    vec3 skyCol      = ModelViewMat[1].rgb;
    float dimKind    = ModelViewMat[1].w;

    vec2 sunPos      = ModelViewMat[2].xy;
    float sunFacing  = ModelViewMat[2].z;
    float quality    = ModelViewMat[2].w;

    float preset     = ModelViewMat[3].x;
    float goldenAmt  = ModelViewMat[3].y;
    float underWater = ModelViewMat[3].z;

    float rawD = texture(DepthSampler, uv).r;
    bool isSky = rawD >= 0.9994;
    float dist = isSky ? farP : linearDepth(rawD, nearP, farP);

    vec3 col = base;

    // 1. Fast Contact Ambient Occlusion (4 depth taps, skipped on sky / distant blocks / Ultra-FPS!)
    if (!isSky && quality >= 0.5 && aoAmt > 0.01 && dist < 38.0) {
        float radius = clamp(2.4 / max(1.0, dist * 0.28), 1.0, 3.0);
        vec2 o = texel * radius;
        float d0 = linearDepth(texture(DepthSampler, uv + vec2( o.x,  o.y)).r, nearP, farP);
        float d1 = linearDepth(texture(DepthSampler, uv + vec2(-o.x,  o.y)).r, nearP, farP);
        float d2 = linearDepth(texture(DepthSampler, uv + vec2( o.x, -o.y)).r, nearP, farP);
        float d3 = linearDepth(texture(DepthSampler, uv + vec2(-o.x, -o.y)).r, nearP, farP);

        float occ = 0.0;
        float range = 0.95;
        float bias = 0.045;
        occ += smoothstep(bias, range, dist - d0) * step(dist - d0, 2.2);
        occ += smoothstep(bias, range, dist - d1) * step(dist - d1, 2.2);
        occ += smoothstep(bias, range, dist - d2) * step(dist - d2, 2.2);
        occ += smoothstep(bias, range, dist - d3) * step(dist - d3, 2.2);

        float fade = 1.0 - smoothstep(22.0, 38.0, dist);
        float ao = 1.0 - clamp(occ * 0.145 * aoAmt * fade, 0.0, 0.36);
        // Slightly cool shadow tint in crevices — pure Minecraft Trailer look!
        col *= mix(vec3(0.92, 0.95, 1.04) * ao, vec3(1.0), ao);
    }

    // 2. Vanilla-Preserving Time-of-Day & Warm Torch Grading
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
    if (dimKind < 0.5) {
        // Overworld: crisp daylight, warm golden hour, cozy twilight
        float day = smoothstep(-0.15, 0.25, sunHeight);
        float warmLight = smoothstep(0.55, 0.95, col.r) * smoothstep(0.15, 0.65, col.r - col.b);
        vec3 dayTint = mix(vec3(0.95, 0.97, 1.04), vec3(1.03, 1.015, 0.985), day);
        vec3 goldTint = vec3(1.12, 0.97, 0.84);
        vec3 worldTint = mix(dayTint, goldTint, sunset * goldenAmt * (1.0 - rain * 0.75) * 0.65);

        if (preset > 1.5 && preset < 2.5) {
            // Warm Cozy preset
            worldTint *= vec3(1.05, 1.00, 0.93);
        } else if (preset > 0.5 && preset < 1.5) {
            // Minecraft Trailer preset: crisp light & cool shade contrast
            worldTint *= mix(vec3(0.96, 0.98, 1.03), vec3(1.04, 1.02, 0.98), smoothstep(0.25, 0.75, lum));
        }
        col *= isSky ? mix(vec3(1.0), worldTint, 0.45) : worldTint;
        // Subtle cozy glow tint on torches / lanterns / fire
        col += vec3(0.055, 0.026, 0.004) * warmLight * (0.45 + 0.55 * (1.0 - day));
    } else if (dimKind < 1.5) {
        // Nether: warm atmospheric amber embers
        col *= vec3(1.05, 0.97, 0.93);
    } else {
        // The End: crisp starry violet-indigo clarity
        col *= vec3(0.99, 0.97, 1.05);
    }

    // 3. Soft Atmospheric Aerial Perspective (Depth Haze)
    if (!isSky && fogAmt > 0.01) {
        float fogDist = underWater > 0.5 ? 28.0 : max(68.0, farP * 0.92);
        float fogFrac = clamp(pow(dist / fogDist, 1.9) * 0.52 * fogAmt, 0.0, 0.78);
        vec3 hazeCol = skyCol;
        if (underWater > 0.5) {
            hazeCol = vec3(0.14, 0.42, 0.64);
        } else if (dimKind < 0.5) {
            vec3 sunHaze = vec3(1.02, 0.70, 0.46);
            hazeCol = mix(skyCol, sunHaze, sunset * goldenAmt * (1.0 - rain * 0.75) * 0.58);
        } else if (dimKind < 1.5) {
            hazeCol = vec3(0.32, 0.11, 0.07);
        } else {
            hazeCol = vec3(0.11, 0.08, 0.19);
        }
        col = mix(col, hazeCol, fogFrac);
    }

    // 4. Fast 4-Tap Warm Vanilla Bloom (highlights torches, lava, lanterns & sun without blurring blocks)
    if (bloomAmt > 0.01) {
        vec2 off = texel * (quality > 1.5 ? 3.2 : 2.3);
        vec3 b0 = texture(InSampler, uv + vec2( off.x,  off.y)).rgb;
        vec3 b1 = texture(InSampler, uv + vec2(-off.x,  off.y)).rgb;
        vec3 b2 = texture(InSampler, uv + vec2( off.x, -off.y)).rgb;
        vec3 b3 = texture(InSampler, uv + vec2(-off.x, -off.y)).rgb;
        vec3 avg = (b0 + b1 + b2 + b3) * 0.25;
        float bLum = dot(avg, vec3(0.2126, 0.7152, 0.0722));
        float hi = smoothstep(0.74, 1.12, bLum);
        col += avg * hi * bloomAmt * 0.52;
    }

    // 5. Soft Volumetric Sun Halo & Light Shafts (4 fast radial depth taps in Balanced/Rich)
    if (dimKind < 0.5 && underWater < 0.5 && sunFacing > 0.02 && rain < 0.85 && goldenAmt > 0.01) {
        vec2 toSun = sunPos - uv;
        float sunDist = length(toSun * vec2(1.6, 1.0));
        float halo = exp(-sunDist * 3.1) * sunFacing * (1.0 - rain) * (0.35 + 0.65 * sunset);
        float shaft = 1.0;
        if (quality >= 0.5) {
            float skyHits = 0.0;
            for (int i = 1; i <= 4; i++) {
                vec2 su = uv + toSun * (float(i) * 0.18);
                if (su.x >= 0.0 && su.x <= 1.0 && su.y >= 0.0 && su.y <= 1.0) {
                    float sd = texture(DepthSampler, su).r;
                    skyHits += step(0.9990, sd);
                }
            }
            shaft = 0.25 + 0.75 * (skyHits * 0.25);
        }
        vec3 sunCol = mix(vec3(1.0, 0.95, 0.84), vec3(1.0, 0.64, 0.34), sunset);
        col += sunCol * halo * shaft * 0.32 * goldenAmt;
    }

    // 6. Clean Vanilla+ Vibrance & Soft Filmic Tone Balance
    float l2 = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float mx = max(col.r, max(col.g, col.b));
    float mn = min(col.r, min(col.g, col.b));
    float vibTarget = (preset > 0.5 && preset < 1.5) ? 1.13 : (preset > 2.5 ? 1.04 : 1.08);
    float vib = mix(1.0, vibTarget, 1.0 - (mx - mn));
    col = mix(vec3(l2), col, vib);
    col = vanillaFilmic(col);

    // Subtle crispness blend controlled by user strength slider
    vec3 outCol = mix(base, col, clamp(strength, 0.0, 1.0));
    fragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
}
