package ml.mypals.vectorthree.mc.render;

import ml.mypals.vectorthree.mc.gpu.GpuSampler;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.Supplier;

/** What a draw of immediate geometry needs besides the vertices: a pipeline and the textures bound to it. */
public record DrawType(String name, RenderPipeline pipeline, List<Texture> textures) {
    public record Texture(String sampler, Supplier<GpuTextureView> view, GpuSampler filter) {}

    public static DrawType of(String name, RenderPipeline pipeline) {
        return new DrawType(name, pipeline, List.of());
    }

    /** A pipeline drawn with one texture from the texture manager. */
    public static DrawType textured(String name, RenderPipeline pipeline, String sampler, ResourceLocation texture,
                                    GpuSampler filter) {
        return new DrawType(name, pipeline, List.of(new Texture(sampler, () -> view(texture), filter)));
    }

    public static GpuTextureView view(ResourceLocation id) {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(id);
        return new GpuTextureView(texture.getId(), 0, 0);
    }
}
