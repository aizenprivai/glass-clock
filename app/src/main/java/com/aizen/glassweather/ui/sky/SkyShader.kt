package com.aizen.glassweather.ui.sky

/**
 * AGSL source of the realistic sky (Android 13+): procedural volumetric clouds lit by the sun,
 * sun disc and glow behind them, stars, soft rain streaks in depth layers, bokeh snow, low fog,
 * and lightning that lights the clouds from inside. All parameters are uniforms set per frame.
 */
internal const val SKY_SHADER = """
uniform float2 res;
uniform float time;
uniform float night;     // 0 day .. 1 night
uniform float golden;    // dawn/dusk glow
uniform float2 sun;      // sun centre, px
uniform float sunVis;    // 0..1
uniform float2 moon;     // moon centre, px
uniform float moonVis;   // 0..1
uniform float cover;     // cloud coverage 0..1
uniform float dark;      // cloud darkness 0..1 (rain, storm)
uniform float rain;      // 0..1
uniform float snow;      // 0..1
uniform float fog;       // 0..1
uniform float flash;     // lightning 0..1
uniform float wind;      // 0..1
uniform half3 skyTop;
uniform half3 skyBottom;

float hash(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
               mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.03 + float2(13.7, 7.1);
        a *= 0.5;
    }
    return v;
}

// One cloud layer: x = density, y = light (0 shadowed .. 1 lit), z = thickness.
float3 clouds(float2 uv, float scale, float speed, float seed, float2 toLight) {
    float2 p = float2(uv.x * scale + time * speed + seed, uv.y * scale * 1.7 + seed * 0.37);
    float2 q = float2(fbm(p * 0.35 + float2(time * 0.01, 0.0)), fbm(p * 0.35 + float2(4.7, -time * 0.008)));
    p += (q - 0.5) * 0.9;                        // domain warp: billowy, slowly morphing
    float d = fbm(p) + 0.12 * noise(p * 8.0);
    float d2 = fbm(p + toLight * 0.18);          // a step towards the light
    float th = mix(0.68, 0.30, cover);
    float dens = smoothstep(th, th + 0.16, d);
    float light = clamp(0.55 + (d - d2) * 2.6, 0.0, 1.0);
    float thick = smoothstep(th, th + 0.45, d);
    return float3(dens, light, thick);
}

float rainLayer(float2 uv, float cols, float speed, float width, float amount) {
    float slant = 0.08 + wind * 0.35;
    float2 p = float2(uv.x + uv.y * slant, uv.y) * float2(cols, cols * 0.11);
    p.y -= time * speed;
    float2 cell = floor(p);
    float2 f = fract(p);
    float r = hash(cell);
    if (r > amount) return 0.0;
    float cx = 0.2 + 0.6 * fract(r * 13.1);
    float x = abs(f.x - cx);
    float body = 1.0 - smoothstep(0.0, width, x);
    float y = fract(f.y + r * 7.0);
    float streak = smoothstep(0.0, 0.55, y) * (1.0 - smoothstep(0.55, 0.62, y));
    return body * streak;
}

float snowLayer(float2 uv, float cells, float speed, float size, float amount) {
    float2 p = uv * cells;
    p.y -= time * speed;
    p.x += sin(time * 0.6 + p.y * 0.7) * 0.35;
    float2 cell = floor(p);
    float2 f = fract(p);
    float r = hash(cell);
    if (r > amount) return 0.0;
    float2 c = float2(0.25 + 0.5 * fract(r * 9.3), 0.25 + 0.5 * fract(r * 5.7));
    float d = length(f - c);
    return 1.0 - smoothstep(size * 0.4, size, d);
}

half4 main(float2 fc) {
    float2 uv = fc / res.y;
    float yf = fc.y / res.y;                    // 0 top .. 1 bottom
    float2 sunUv = sun / res.y;

    // Sky gradient + horizon haze.
    half3 col = mix(skyTop, skyBottom, half(smoothstep(0.0, 1.0, yf)));

    // Stars (hidden by day and behind clouds later).
    if (night > 0.05) {
        float2 sp = fc / 3.0;
        float2 cell = floor(sp / 6.0);
        float h = hash(cell);
        if (h > 0.985) {
            float2 c = (cell + 0.5) * 6.0;
            float tw = 0.6 + 0.4 * sin(time * (1.0 + h * 3.0) + h * 40.0);
            float s = 1.0 - smoothstep(0.0, 1.4, length(sp - c));
            col += half3(s * tw * night * (1.0 - yf * 0.8));
        }
    }

    // Sun: wide warm glow + disc.
    float ds = length(fc - sun) / res.y;
    half3 sunCol = mix(half3(1.0, 0.93, 0.75), half3(1.0, 0.62, 0.35), half(golden));
    float glow = exp(-ds * 5.5) * 0.45 + exp(-ds * 22.0) * 0.7;
    col += sunCol * half(glow * sunVis * (1.0 - cover * 0.55));
    float disc = 1.0 - smoothstep(0.034, 0.040, ds);
    col = mix(col, half3(1.0, 1.0, 0.97), half(disc * sunVis));

    // Moon: soft halo, disc with faint maria.
    if (moonVis > 0.0) {
        float dm = length(fc - moon) / res.y;
        col += half3(0.75, 0.8, 0.95) * half(exp(-dm * 9.0) * 0.35 * moonVis);
        float md = 1.0 - smoothstep(0.026, 0.030, dm);
        float maria = fbm((fc - moon) / res.y * 60.0) ;
        half3 mc = half3(0.93, 0.94, 0.97) - half3(0.16, 0.15, 0.12) * half(smoothstep(0.45, 0.75, maria));
        col = mix(col, mc, half(md * moonVis));
    }

    // Clouds: far layer then near layer (parallax), lit from the sun's side.
    float2 toSun = normalize(sunUv - uv + 0.0001);
    float vmask = mix(1.0 - smoothstep(0.25, 0.85, yf), 1.0, cover * cover);
    half3 litDay = mix(half3(1.0, 1.0, 1.0), half3(0.62, 0.66, 0.72), half(dark));
    half3 shadeDay = mix(half3(0.62, 0.67, 0.76), half3(0.24, 0.27, 0.33), half(dark));
    half3 litNight = mix(half3(0.30, 0.34, 0.44), half3(0.16, 0.18, 0.23), half(dark));
    half3 shadeNight = mix(half3(0.10, 0.12, 0.18), half3(0.05, 0.06, 0.08), half(dark));
    half3 lit = mix(litDay, litNight, half(night));
    half3 shade = mix(shadeDay, shadeNight, half(night));
    lit = mix(lit, half3(1.0, 0.78, 0.6), half(golden * 0.45 * (1.0 - dark)));

    // Light comes from the sun when it shows, otherwise from above.
    float2 toLight = normalize(toSun * sunVis + float2(0.0, -1.0));
    float wspeed = 0.012 + wind * 0.05;
    for (int k = 0; k < 2; k++) {
        float3 c = (k == 0) ? clouds(uv, 5.0, wspeed * 0.6, 3.0, toLight)
                            : clouds(uv, 2.8, wspeed, 11.0, toLight);
        float a = c.x * vmask * ((k == 0) ? 0.8 : 1.0);
        half3 cc = mix(shade, lit, half(c.y)) * half(1.0 - c.z * (0.18 + 0.3 * dark));
        // Silver lining: thin edges near the sun glow.
        float edge = c.x * (1.0 - c.x) * 4.0;
        cc += sunCol * half(edge * exp(-ds * 4.0) * sunVis * 0.8 * (1.0 - dark) * (1.0 - cover * 0.7));
        // Lightning lights the thick parts from inside.
        cc += half3(0.85, 0.88, 1.0) * half(flash * (0.25 + c.z * 0.75));
        col = mix(col, cc, half(a));
    }

    // Low fog drifting near the ground.
    if (fog > 0.0) {
        float fz = fbm(float2(uv.x * 1.6 + time * 0.02, yf * 3.0)) ;
        float fm = smoothstep(0.25, 0.95, yf) * (0.55 + 0.45 * fz) * fog;
        half3 fogCol = mix(half3(0.86, 0.88, 0.9), half3(0.32, 0.34, 0.38), half(night));
        col = mix(col, fogCol, half(fm));
    }

    // Rain: three depth layers (near = wider, softer, faster).
    if (rain > 0.0) {
        float r = rainLayer(uv, 90.0, 2.6, 0.06, rain * 0.55) * 0.25
                + rainLayer(uv + 0.31, 55.0, 2.1, 0.08, rain * 0.6) * 0.33
                + rainLayer(uv + 0.67, 30.0, 1.6, 0.11, rain * 0.5) * 0.22;
        col += half3(0.85, 0.9, 1.0) * half(r * (1.0 - night * 0.4));
        col *= half(1.0 - rain * 0.12);
    }

    if (snow > 0.0) {
        float s = snowLayer(uv, 24.0, 0.18, 0.11, snow * 0.6) * 0.55
                + snowLayer(uv + 0.5, 14.0, 0.26, 0.13, snow * 0.6) * 0.8
                + snowLayer(uv + 0.21, 8.0, 0.36, 0.16, snow * 0.45);
        col += half3(s);
    }

    col += half3(flash * 0.18);
    // Gentle vignette for a photographic feel.
    float2 v = fc / res - 0.5;
    col *= half(1.0 - dot(v, v) * 0.35);
    return half4(clamp(col, 0.0, 1.0), 1.0);
}
"""
