package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.mixin.minecraft.EffectInstanceAccessor;
import ml.mypals.vectorthree.mixin.minecraft.ShaderInstanceAccessor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;

/** One draw call sequence into one render target, with the GL state it touches put back when it closes. */
public final class RenderPass implements AutoCloseable {
    private record Bound(GpuTextureView view, GpuSampler sampler) {}

    private final Map<String, Bound> textures = new HashMap<>();
    private final Map<String, GpuBufferSlice> blocks = new HashMap<>();
    private final Map<String, GpuBufferSlice> texels = new HashMap<>();
    private final int[] viewport = new int[4];
    private final int[] blendFunc = new int[4];
    private final boolean[] colorMask = new boolean[4];
    private final int previousFramebuffer, previousDepthFunc, previousVao;
    private final boolean wasBlend, wasDepthTest, wasCull, wasScissor, wasDepthMask, wasOffset;
    private boolean offsetChanged;

    private RenderPipeline pipeline;
    private GpuBufferSlice vertices;
    private GpuBuffer indices;
    private IndexType indexType;
    private boolean usedUnits;
    private int highestUnit = -1;

    RenderPass(Supplier<String> label, GpuTextureView color, OptionalInt clearColor, @Nullable GpuTextureView depth,
               OptionalDouble clearDepth) {
        previousFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        previousDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        wasDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        wasCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        wasScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        wasOffset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        wasDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        blendFunc[0] = GL11.glGetInteger(GL14Compat.BLEND_SRC_RGB);
        blendFunc[1] = GL11.glGetInteger(GL14Compat.BLEND_DST_RGB);
        blendFunc[2] = GL11.glGetInteger(GL14Compat.BLEND_SRC_ALPHA);
        blendFunc[3] = GL11.glGetInteger(GL14Compat.BLEND_DST_ALPHA);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            java.nio.ByteBuffer mask = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < 4; i++) colorMask[i] = mask.get(i) != 0;
        }

        int framebuffer = color.framebuffer();
        if (framebuffer < 0) throw new IllegalArgumentException("Not a render target attachment: " + label.get());
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._viewport(0, 0, color.width(), color.height());
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        if (clearColor.isPresent() || clearDepth.isPresent() && depth != null) {
            int bits = 0;
            if (clearColor.isPresent()) {
                int argb = clearColor.getAsInt();
                GlStateManager._clearColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f,
                        (argb >>> 24) / 255f);
                bits |= GL11.GL_COLOR_BUFFER_BIT;
            }
            if (clearDepth.isPresent() && depth != null) {
                GlStateManager._clearDepth(clearDepth.getAsDouble());
                GlStateManager._depthMask(true);
                bits |= GL11.GL_DEPTH_BUFFER_BIT;
            }
            GlStateManager._clear(bits, false);
        }
    }

    public void setPipeline(RenderPipeline pipeline) {
        this.pipeline = pipeline;
        GlStateManager._glUseProgram(pipeline.program());
        ColorTargetState target = pipeline.colorTarget();
        int mask = target.writeMask();
        GlStateManager._colorMask((mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0, (mask & 8) != 0);
        if (target.blendFunction().isPresent()) {
            BlendFunction blend = target.blendFunction().get();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(blend.srcColor(), blend.dstColor(), blend.srcAlpha(), blend.dstAlpha());
        } else {
            GlStateManager._disableBlend();
        }
        DepthStencilState depth = pipeline.depth();
        if (depth == null) {
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
        } else {
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(depth.compare().gl);
            GlStateManager._depthMask(depth.write());
        }
        if (pipeline.cull()) GlStateManager._enableCull();
        else GlStateManager._disableCull();
        if (pipeline.biasScale() != 0 || pipeline.biasUnits() != 0) {
            GlStateManager._enablePolygonOffset();
            GlStateManager._polygonOffset(pipeline.biasScale(), pipeline.biasUnits());
            offsetChanged = true;
        } else if (wasOffset) {
            GlStateManager._disablePolygonOffset();
            offsetChanged = true;
        }
        textures.clear();
        blocks.clear();
        texels.clear();
        vertices = null;
        indices = null;
    }

    public void bindTexture(String name, @Nullable GpuTextureView view, GpuSampler sampler) {
        if (view == null) return;
        textures.put(name, new Bound(view, sampler));
    }

    public void setUniform(String name, GpuBuffer buffer) {
        setUniform(name, buffer.slice());
    }

    public void setUniform(String name, GpuBufferSlice slice) {
        for (BindGroupLayout.Entry entry : pipeline.layout().entries()) {
            if (!entry.name().equals(name)) continue;
            if (entry.type() == UniformType.TEXEL_BUFFER) texels.put(name, slice);
            else blocks.put(name, slice);
            return;
        }
    }

    public void setUniform(String name, float value) {
        int at = pipeline.uniformLocation(name);
        if (at >= 0) GL20.glUniform1f(at, value);
    }

    public void setUniform(String name, float x, float y) {
        int at = pipeline.uniformLocation(name);
        if (at >= 0) GL20.glUniform2f(at, x, y);
    }

    public void setUniform(String name, float x, float y, float z) {
        int at = pipeline.uniformLocation(name);
        if (at >= 0) GL20.glUniform3f(at, x, y, z);
    }

    public void setUniform(String name, float x, float y, float z, float w) {
        int at = pipeline.uniformLocation(name);
        if (at >= 0) GL20.glUniform4f(at, x, y, z, w);
    }

    public void setUniform(String name, int value) {
        int at = pipeline.uniformLocation(name);
        if (at >= 0) GL20.glUniform1i(at, value);
    }

    public void setUniform(String name, Matrix4fc matrix) {
        int at = pipeline.uniformLocation(name);
        if (at < 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            GL20.glUniformMatrix4fv(at, false, buffer);
        }
    }

    public void setVertexBuffer(int slot, GpuBufferSlice slice) {
        vertices = slice;
    }

    public void setIndexBuffer(GpuBuffer buffer, IndexType type) {
        indices = buffer;
        indexType = type;
    }

    public void enableScissor(int x, int y, int width, int height) {
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(x, y, width, height);
    }

    public void disableScissor() {
        GlStateManager._disableScissorTest();
    }

    private void flush() {
        for (BindGroupLayout.Entry entry : pipeline.layout().entries()) {
            switch (entry.type()) {
                case COMBINED_IMAGE_SAMPLER -> {
                    Bound bound = textures.get(entry.name());
                    int unit = pipeline.samplerUnit(entry.name());
                    if (bound == null || unit < 0) continue;
                    GlStateManager._activeTexture(GL13Compat.TEXTURE0 + unit);
                    GlStateManager._bindTexture(bound.view().id());
                    if (bound.view().levels() > 0) {
                        int level = bound.view().level();
                        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL12.GL_TEXTURE_BASE_LEVEL, Math.max(0, level));
                        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LEVEL,
                                level < 0 ? bound.view().levels() - 1 : level);
                    }
                    GL33.glBindSampler(unit, bound.sampler().id());
                    highestUnit = Math.max(highestUnit, unit);
                }
                case TEXEL_BUFFER -> {
                    GpuBufferSlice slice = texels.get(entry.name());
                    int unit = pipeline.texelUnit(entry.name());
                    if (slice == null || unit < 0) continue;
                    GlStateManager._activeTexture(GL13Compat.TEXTURE0 + unit);
                    GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, slice.buffer().texelTexture(entry.texelFormat()));
                    highestUnit = Math.max(highestUnit, unit);
                }
                case UNIFORM_BUFFER -> {
                    GpuBufferSlice slice = blocks.get(entry.name());
                    int point = pipeline.blockPoint(entry.name());
                    if (slice == null || point < 0) continue;
                    GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, point, slice.buffer().id(), slice.offset(), slice.length());
                }
            }
        }
        usedUnits = true;
    }

    public void draw(int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        flush();
        VertexFormat format = pipeline.vertexFormat();
        GlStateManager._glBindVertexArray(pipeline.vao());
        if (format != null && vertices != null) {
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertices.buffer().id());
            format.setupBufferState();
        }
        int mode = pipeline.topology().mode().asGLMode;
        if (instanceCount > 1) GL31.glDrawArraysInstanced(mode, firstVertex, vertexCount, instanceCount);
        else GL11.glDrawArrays(mode, firstVertex, vertexCount);
        if (format != null && vertices != null) format.clearBufferState();
    }

    public void drawIndexed(int indexCount, int instanceCount, int firstIndex, int baseVertex, int firstInstance) {
        flush();
        VertexFormat format = pipeline.vertexFormat();
        GlStateManager._glBindVertexArray(pipeline.vao());
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertices.buffer().id());
        long vertexOffset = vertices.offset();
        format.setupBufferState();
        GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, indices.id());
        int mode = pipeline.topology().mode().asGLMode;
        long byteOffset = (long) firstIndex * indexType.bytes;
        if (instanceCount > 1) {
            GL32.glDrawElementsInstancedBaseVertex(mode, indexCount, indexType.gl, byteOffset, instanceCount, baseVertex);
        } else {
            GL32.glDrawElementsBaseVertex(mode, indexCount, indexType.gl, byteOffset, baseVertex);
        }
        format.clearBufferState();
    }

    @Override
    public void close() {
        if (usedUnits) {
            for (int unit = 0; unit <= highestUnit; unit++) {
                GlStateManager._activeTexture(GL13Compat.TEXTURE0 + unit);
                GL33.glBindSampler(unit, 0);
                GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
            }
            GlStateManager._activeTexture(GL13Compat.TEXTURE0);
        }
        GlStateManager._glBindVertexArray(previousVao);
        BufferUploader.reset();
        GlStateManager._glUseProgram(0);
        // Vanilla skips glUseProgram for the program it applied last; this pass left another one in use.
        ShaderInstanceAccessor.vector3$setLastProgramId(-1);
        ShaderInstanceAccessor.vector3$setLastAppliedShader(null);
        EffectInstanceAccessor.vector3$setLastProgramId(-1);
        EffectInstanceAccessor.vector3$setLastAppliedEffect(null);
        GlStateManager._disableScissorTest();
        if (wasScissor) GlStateManager._enableScissorTest();
        if (wasBlend) GlStateManager._enableBlend();
        else GlStateManager._disableBlend();
        GlStateManager._blendFuncSeparate(blendFunc[0], blendFunc[1], blendFunc[2], blendFunc[3]);
        if (wasDepthTest) GlStateManager._enableDepthTest();
        else GlStateManager._disableDepthTest();
        GlStateManager._depthFunc(previousDepthFunc);
        GlStateManager._depthMask(wasDepthMask);
        if (wasCull) GlStateManager._enableCull();
        else GlStateManager._disableCull();
        GlStateManager._colorMask(colorMask[0], colorMask[1], colorMask[2], colorMask[3]);
        if (offsetChanged) {
            if (wasOffset) GlStateManager._enablePolygonOffset();
            else GlStateManager._disablePolygonOffset();
        }
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebuffer);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    private static final class GL14Compat {
        static final int BLEND_SRC_RGB = org.lwjgl.opengl.GL14.GL_BLEND_SRC_RGB;
        static final int BLEND_DST_RGB = org.lwjgl.opengl.GL14.GL_BLEND_DST_RGB;
        static final int BLEND_SRC_ALPHA = org.lwjgl.opengl.GL14.GL_BLEND_SRC_ALPHA;
        static final int BLEND_DST_ALPHA = org.lwjgl.opengl.GL14.GL_BLEND_DST_ALPHA;
    }

    private static final class GL13Compat {
        static final int TEXTURE0 = org.lwjgl.opengl.GL13.GL_TEXTURE0;
    }
}
