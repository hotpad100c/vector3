package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.ReflectionSettings;

import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class ReflectionEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;
    private ReflectionEffect() {}

    public static void render(RenderTarget main, ReflectionSettings value) {
        if (!DepthOfFieldEffect.hasCapturedDepth() || value.intensity() <= 0.001f) return;
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) return;
        GpuTextureView mask = ReflectionMaterialMask.view(minecraft.level,
                BlockPos.containing(camera.getPosition()), value.materials());
        if (mask == null) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("reflection", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withSampler("DistanceSampler")
                    .withSampler("MaterialSampler")
                    .withUniform("ReflectionSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_reflection",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 96);
        }
        Vector3f forward = new Vector3f(camera.getLookVector());
        Vector3f up = new Vector3f(camera.getUpVector());
        Vector3f right = new Vector3f(forward).cross(up).normalize();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 96)
                    .putVec4(value.intensity(), value.maxDistance(), value.thickness(), value.steps())
                    .putVec4(1f / main.width, 1f / main.height, DepthOfFieldEffect.projectionX(),
                            DepthOfFieldEffect.projectionY())
                    .putVec4((float) (camera.getPosition().x - ReflectionMaterialMask.originX()),
                            (float) (camera.getPosition().y - ReflectionMaterialMask.originY()),
                            (float) (camera.getPosition().z - ReflectionMaterialMask.originZ()), 0)
                    .putVec4(right.x, right.y, right.z, 0)
                    .putVec4(up.x, up.y, up.z, 0)
                    .putVec4(forward.x, forward.y, forward.z, 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        assert Gpu.color(target) != null;
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_reflection", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.bindTexture("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
            pass.bindTexture("MaterialSampler", mask, ScreenPass.nearest());
            pass.setUniform("ReflectionSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }

    public static void clear() { ReflectionMaterialMask.clear(); }
}
