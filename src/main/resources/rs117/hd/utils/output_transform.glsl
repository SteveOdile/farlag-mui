#pragma once

#include <uniforms/global.glsl>

#include <utils/color_utils.glsl>
#include <utils/color_blindness.glsl>
#include <utils/color_filters.glsl>
#include <utils/hash.glsl>
#include <utils/misc.glsl>

// Farlag MUI Awakening: subtle, luminance-dependent cinematic grade.
// Operates on display-referred RGB; preserves neutral black and white.
// Applied before accessibility filters and gamma correction.
vec3 farlagAwakeningGrade(vec3 rgb) {
    rgb = clamp(rgb, 0.0, 1.0);
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    float midtone = 4.0 * luma * (1.0 - luma);
    float curved = luma * luma * (3.0 - 2.0 * luma);
    rgb += vec3((curved - luma) * 0.18);
    rgb = mix(vec3(luma), rgb, 1.0 + 0.06 * midtone);
    float shadow = (1.0 - smoothstep(0.05, 0.55, luma)) * midtone;
    float highlight = smoothstep(0.45, 0.95, luma) * midtone;
    rgb += shadow * vec3(-0.012, 0.002, 0.018);
    rgb += highlight * vec3(0.016, 0.006, -0.010);
    return clamp(rgb, 0.0, 1.0);
}

vec3 applyColorAdjustments(vec3 srgb) {
    srgb = clamp(srgb, 0.0, 1.0);
    if (uboGlobal.saturation != 1.0 || uboGlobal.contrast != 1.0) {
        vec3 hsv = srgbToHsv(srgb);
        hsv.y *= uboGlobal.saturation;
        hsv.z = 0.5 + (hsv.z - 0.5) * uboGlobal.contrast;
        srgb = hsvToSrgb(hsv);
    }
    srgb = farlagAwakeningGrade(srgb);
    srgb = colorBlindnessCompensation(srgb);
    #if APPLY_COLOR_FILTER
        srgb = applyColorFilter(srgb);
    #endif
    return srgb;
}

vec3 applyOutputCorrection(vec3 srgb) {
    srgb = pow(srgb, vec3(uboGlobal.gammaCorrection));

    #if WINDOWS_HDR_CORRECTION
        srgb = windowsHdrCorrection(srgb);
    #endif

    // Reduce color banding
    srgb += (hash12(gl_FragCoord.xy + uboGlobal.elapsedTime) - 0.5) / 255.0;

    return srgb;
}
