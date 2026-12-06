package com.violettaxeon.fotograma;

import android.content.Context;
import android.opengl.GLES20;

import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;

@UnstableApi
record VideoRecipeEffect(FilterRecipe recipe) implements GlEffect {
    @Override
    public BaseGlShaderProgram toGlShaderProgram(Context context, boolean useHdr)
            throws VideoFrameProcessingException {
        try {
            return new RecipeProgram(recipe, useHdr);
        } catch (GlUtil.GlException error) {
            throw new VideoFrameProcessingException(error);
        }
    }

    private static final class RecipeProgram extends BaseGlShaderProgram {
        private static final String VERTEX = """
                attribute vec4 position;
                varying vec2 uv;
                void main() {
                    gl_Position = position;
                    uv = position.xy * 0.5 + 0.5;
                }
                """;
        private static final String FRAGMENT = """
                precision highp float;
                uniform sampler2D frame;
                uniform vec2 pixel;
                varying vec2 uv;
                vec3 sampleColor(vec2 coord) {
                    return texture2D(frame, coord).rgb;
                }
                """ + VideoRecipeShader.GRADE + """
                void main() {
                    gl_FragColor = vec4(grade(uv, pixel), 1.0);
                }
                """;

        private final GlProgram program;

        RecipeProgram(FilterRecipe recipe, boolean useHdr) throws GlUtil.GlException {
            super(useHdr, 1);
            program = new GlProgram(VERTEX, FRAGMENT);
            program.setBufferAttribute("position", GlUtil.getNormalizedCoordinateBounds(), 4);
            VideoRecipeShader.setRecipe(recipe, program::setFloatsUniform);
        }

        @Override public Size configure(int width, int height) {
            program.setFloatsUniform("pixel", new float[]{1f / width, 1f / height});
            return new Size(width, height);
        }

        @Override public void drawFrame(int inputTexId, long presentationTimeUs)
                throws VideoFrameProcessingException {
            try {
                program.use();
                program.setSamplerTexIdUniform("frame", inputTexId, 0);
                program.bindAttributesAndUniforms();
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                GlUtil.checkGlError();
            } catch (GlUtil.GlException error) {
                throw VideoFrameProcessingException.from(error, presentationTimeUs);
            }
        }

        @Override public void release() throws VideoFrameProcessingException {
            try {
                super.release();
            } finally {
                try {
                    program.delete();
                } catch (GlUtil.GlException error) {
                    throw new VideoFrameProcessingException(error);
                }
            }
        }
    }
}
