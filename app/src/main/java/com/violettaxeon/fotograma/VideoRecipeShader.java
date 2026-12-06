package com.violettaxeon.fotograma;

import java.util.function.BiConsumer;

final class VideoRecipeShader {
    private VideoRecipeShader() {}

    // Both renderers use normalized coordinates and the same adjustments as PhotoRecipe.
    // Each renderer provides sampleColor for its own texture type.
    static final String GRADE = """
            uniform vec4 tone;
            uniform vec4 light;
            uniform vec4 color;
            uniform vec4 finish;

            vec3 grade(vec2 uv, vec2 pixel) {
                vec3 rgb = sampleColor(uv);
                vec3 neighbors = (
                    sampleColor(uv - vec2(pixel.x, 0.0)) +
                    sampleColor(uv + vec2(pixel.x, 0.0)) +
                    sampleColor(uv - vec2(0.0, pixel.y)) +
                    sampleColor(uv + vec2(0.0, pixel.y))) * 0.25;
                rgb = clamp(rgb + finish.y * (rgb - neighbors), 0.0, 1.0);

                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float y = clamp(luma * tone.x, 0.0, 1.0);
                float dark = 1.0 - y;
                float lift = light.x * dark * dark * y
                           + light.y * y * y + light.z * y * dark;
                float adjusted = clamp((y + lift - 0.5) * tone.y + 0.5
                                     + tone.z - tone.w * dark, 0.0, 1.0);

                float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
                rgb = vec3(adjusted) + (rgb - vec3(luma)) * (light.w + color.w * (1.0 - chroma))
                    + color.rgb;
                vec2 position = uv * 2.0 - 1.0;
                float edge = clamp((dot(position, position) - 0.25) / 1.75, 0.0, 1.0);
                return clamp(mix(rgb, vec3(finish.z), finish.x * edge * edge), 0.0, 1.0);
            }
            """;

    static void setRecipe(FilterRecipe recipe, BiConsumer<String, float[]> uniform) {
        uniform.accept("tone", new float[]{recipe.exposureGain(), recipe.contrastGain(),
                recipe.brightness() * .0025f, recipe.blackPoint() * .0016f});
        uniform.accept("light", new float[]{recipe.shadows() * .0035f, recipe.highlights() * .003f,
                recipe.brilliance() * .006f, recipe.saturationGain()});
        uniform.accept("color", new float[]{recipe.redShift(), recipe.greenShift(), recipe.blueShift(),
                recipe.vibrance() * .007f});
        uniform.accept("finish", new float[]{recipe.vignetteStrength(), recipe.detail() - recipe.smoothing(),
                recipe.vignette() < 0 ? 1f : 0f, 0f});
    }
}
