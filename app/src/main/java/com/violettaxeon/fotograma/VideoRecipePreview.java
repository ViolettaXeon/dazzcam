package com.violettaxeon.fotograma;

import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;

import androidx.annotation.RequiresApi;

@RequiresApi(33)
final class VideoRecipePreview {
    private static final String SOURCE = """
            uniform shader frame;
            uniform vec2 size;
            vec3 sampleColor(vec2 uv) {
                return frame.eval(clamp(uv * size, vec2(0.5), size - vec2(0.5))).rgb;
            }
            """ + VideoRecipeShader.GRADE + """
            half4 main(float2 position) {
                half alpha = frame.eval(position).a;
                return half4(half3(grade(position / size, 1.0 / size)) * alpha, alpha);
            }
            """;

    private VideoRecipePreview() {}

    static RenderEffect effect(FilterRecipe recipe, int width, int height) {
        var shader = new RuntimeShader(SOURCE);
        VideoRecipeShader.setRecipe(recipe, shader::setFloatUniform);
        shader.setFloatUniform("size", width, height);
        return RenderEffect.createRuntimeShaderEffect(shader, "frame");
    }
}
