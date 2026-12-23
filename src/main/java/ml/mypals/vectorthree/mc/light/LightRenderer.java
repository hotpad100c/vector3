package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.light.VoxelLayout;
import ml.mypals.vectorthree.core.fade.effects.GodRaysSettings;
import ml.mypals.vectorthree.mc.vfx.effects.DepthOfFieldEffect;
import ml.mypals.vectorthree.mc.vfx.effects.ScreenPass;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class LightRenderer {
    private static final List<Light> PENDING = new ArrayList<>();
    private static List<Light> current = List.of();
    private static Light previewOriginal, previewReplacement;
    private static final int MAP_SIZE = 256;
    private static RenderPipeline surfacePipeline, surfaceCompositePipeline, shadowPipeline, shadowBlurPipeline,
            volumePipeline, volumeCompositePipeline, visibilityPipeline;
    private static GpuBuffer settings, blurAcross, blurDown;
    private static RenderTarget surfaceTarget, shadowTarget, shadowBlurTarget, volumeTarget;
    private static final int MAX_MAPS = 16;
    private static final Map<Light, VisibilityMap> MAPS = new LinkedHashMap<>(16, 0.75f, true);

    private record VisibilityMap(RenderTarget target, int generation) {}

    private LightRenderer() {}

    public static void begin() { PENDING.clear(); }
    public static void request(Light light) { PENDING.add(light); }
    public static void finish() { current = List.copyOf(PENDING); }
    public static void preview(Light original, Light replacement) {
        previewOriginal = original;
        previewReplacement = replacement;
    }
    public static void clearPreview() {
        previewOriginal = null;
        previewReplacement = null;
    }
    private static Light previewed(Light light) {
        return previewOriginal != null && previewOriginal.equals(light) ? previewReplacement : light;
    }

    private static Light shown(Light requested) {
        Light light = previewed(requested);
        return LightParents.hidden(light) ? null : LightParents.toWorld(light);
    }
    public static void clear() {
        clearPreview();
        VoxelWorld.clear();
        PENDING.clear();
        current = List.of();
        if (surfaceTarget != null) {
            surfaceTarget.destroyBuffers();
            surfaceTarget = null;
        }
        if (shadowTarget != null) {
            shadowTarget.destroyBuffers();
            shadowTarget = null;
        }
        if (shadowBlurTarget != null) {
            shadowBlurTarget.destroyBuffers();
            shadowBlurTarget = null;
        }
        if (volumeTarget != null) {
            volumeTarget.destroyBuffers();
            volumeTarget = null;
        }
        for (VisibilityMap map : MAPS.values()) map.target.destroyBuffers();
        MAPS.clear();
    }
    public static boolean hasLights() { return !current.isEmpty(); }

    static List<Light> activeLights() {
        return current.stream().map(LightRenderer::shown).filter(java.util.Objects::nonNull)
                .filter(light -> light.intensity() > 0 && light.radius() > 0).toList();
    }

    public static void render(RenderTarget main, GodRaysSettings localRays) {
        if (current.isEmpty() || !DepthOfFieldEffect.hasCapturedDepth() || main.width <= 0 || main.height <= 0) return;
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        if (!camera.isInitialized()) return;
        ensure();
        ensureSurface(main);
        ensureShadow(main);
        RenderTarget scene = ScreenPass.scratch(main);
        ScreenPass.copy(main, scene);
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                surfaceTarget.getColorTexture(), new Vector4f(0));
        boolean hasVolume = current.stream().map(LightRenderer::shown).filter(java.util.Objects::nonNull)
                .anyMatch(light -> light.intensity() > 0 && light.volume() > 0);
        if (hasVolume) {
            ensureVolume(main);
            assert volumeTarget.getColorTexture() != null;
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                    volumeTarget.getColorTexture(), new Vector4f(0));
        }
        boolean voxelReady = VoxelWorld.update(Minecraft.getInstance().level, camera.position(),
                activeLights().stream().filter(light -> light.shadow() > 0).toList(),
                camera.isDetached() ? null : camera.entity());
        Vector3f forward = new Vector3f(camera.forwardVector());
        Vector3f up = new Vector3f(camera.upVector());
        Vector3f right = new Vector3f(forward).cross(up).normalize();
        Matrix4f cameraView = new Matrix4f(
                right.x, up.x, -forward.x, 0,
                right.y, up.y, -forward.y, 0,
                right.z, up.z, -forward.z, 0,
                0, 0, 0, 1);
        for (Light requested : current) {
            Light light = shown(requested);
            if (light == null || light.intensity() <= 0 || light.radius() <= 0) continue;
            boolean visibilityMap = voxelReady && light.volume() > 0 && light.shadow() > 0
                    && VoxelWorld.contains(light.position());
            boolean hemisphere = light.type() == Light.Type.AREA
                    || light.type() == Light.Type.SPOT && light.outerAngle() <= 80;
            Vector3f offset = new Vector3f((float) (light.position().x - camera.position().x),
                    (float) (light.position().y - camera.position().y),
                    (float) (light.position().z - camera.position().z));
            Matrix4fc projection = DepthOfFieldEffect.perspectiveMatrix();
            Matrix4fc inverse = DepthOfFieldEffect.inversePerspectiveMatrix();
            Vector3f direction = new Vector3f((float) light.direction().x,
                    (float) light.direction().y, (float) light.direction().z);
            Vector3f areaRight = new Vector3f(direction).cross(0, 1, 0);
            if (areaRight.lengthSquared() < 1e-6f) areaRight.set(1, 0, 0);
            areaRight.normalize();
            Vector3f areaUp = new Vector3f(areaRight).cross(direction).normalize();
            // Everything is expressed in the bobbed view the frame was rendered in.
            Matrix4f view = new Matrix4f(DepthOfFieldEffect.bobMatrix()).mul(cameraView);
            Matrix4f worldOf = new Matrix4f(view).invert();
            Vector3f viewPosition = view.transformPosition(new Vector3f(offset));
            Vector3f viewDirection = view.transformDirection(new Vector3f(direction));
            Vector3f viewRight = view.transformDirection(new Vector3f(areaRight));
            Vector3f viewUp = view.transformDirection(new Vector3f(areaUp));
            Vector3f origin = new Vector3f(VoxelWorld.originX(camera.position()),
                    VoxelWorld.originY(camera.position()), VoxelWorld.originZ(camera.position()))
                    .add(worldOf.m30(), worldOf.m31(), worldOf.m32());
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var data = Std140Builder.onStack(stack, 384)
                        .putVec4(viewPosition.x, viewPosition.y, viewPosition.z, light.radius())
                        .putVec4(light.red(), light.green(), light.blue(), light.intensity())
                        .putVec4(DepthOfFieldEffect.perspectiveX(), DepthOfFieldEffect.perspectiveY(),
                                1f / main.width, 1f / main.height)
                        .putVec4(light.volume(), light.shadow(), localRays == null ? 0 : localRays.intensity(),
                                localRays == null ? 0 : localRays.samples())
                        .putVec4(projection.m00(), projection.m01(), projection.m02(), projection.m03())
                        .putVec4(projection.m10(), projection.m11(), projection.m12(), projection.m13())
                        .putVec4(projection.m20(), projection.m21(), projection.m22(), projection.m23())
                        .putVec4(projection.m30(), projection.m31(), projection.m32(), projection.m33())
                        .putVec4(inverse.m00(), inverse.m01(), inverse.m02(), inverse.m03())
                        .putVec4(inverse.m10(), inverse.m11(), inverse.m12(), inverse.m13())
                        .putVec4(inverse.m20(), inverse.m21(), inverse.m22(), inverse.m23())
                        .putVec4(inverse.m30(), inverse.m31(), inverse.m32(), inverse.m33())
                        .putVec4(viewDirection.x, viewDirection.y, viewDirection.z, light.type().ordinal())
                        .putVec4(light.areaWidth(), light.areaHeight(),
                                (float) Math.cos(Math.toRadians(light.innerAngle())),
                                (float) Math.cos(Math.toRadians(light.outerAngle())))
                        .putVec4(viewRight.x, viewRight.y, viewRight.z, light.areaReach())
                        .putVec4(viewUp.x, viewUp.y, viewUp.z,
                                AlbedoCapture.ready()
                                        ? (RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 2 : 1) : 0)
                        .putVec4(worldOf.m00(), worldOf.m10(), worldOf.m20(), 0)
                        .putVec4(worldOf.m01(), worldOf.m11(), worldOf.m21(), 0)
                        .putVec4(worldOf.m02(), worldOf.m12(), worldOf.m22(), 0)
                        .putVec4(origin.x, origin.y, origin.z, voxelReady ? 1 : 0)
                        .putIVec4(VoxelWorld.minX(), VoxelWorld.minY(), VoxelWorld.minZ(), visibilityMap ? 1 : 0)
                        .putIVec4(Math.floorMod(VoxelWorld.minX(), VoxelLayout.GX),
                                Math.floorMod(VoxelWorld.minY(), VoxelLayout.GY),
                                Math.floorMod(VoxelWorld.minZ(), VoxelLayout.GZ), hemisphere ? 1 : 0)
                        .putIVec4(VoxelLayout.GX, VoxelLayout.GY, VoxelLayout.GZ, VoxelWorld.boxCount()).get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(settings.slice(), data);
            }
            if (light.shadow() > 0) {
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                        () -> "vector3_light_shadow", shadowTarget.getColorTextureView(), Optional.empty())) {
                    pass.setPipeline(RenderSystem.getCompiledPipeline(shadowPipeline));
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
                    pass.setUniform("VoxelTags", VoxelWorld.tags());
                    pass.setUniform("VoxelBits", VoxelWorld.bits());
                    pass.setUniform("VoxelPages", VoxelWorld.pages());
                    pass.setUniform("VoxelShapes", VoxelWorld.shapes());
                    pass.setUniform("VoxelBoxes", VoxelWorld.boxes());
                    pass.setUniform("LightSettings", settings);
                    pass.draw(3, 1, 0, 0);
                }
                blurShadow(shadowTarget, shadowBlurTarget, blurAcross);
                blurShadow(shadowBlurTarget, shadowTarget, blurDown);
            }
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "vector3_light_surface", surfaceTarget.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(surfacePipeline));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("InSampler", scene.getColorTextureView(), ScreenPass.nearest());
                pass.setUniform("AlbedoSampler", AlbedoCapture.ready()
                        ? AlbedoCapture.colorView() : scene.getColorTextureView(), ScreenPass.nearest());
                pass.setUniform("AlbedoDepthSampler", AlbedoCapture.ready()
                        ? AlbedoCapture.depthView() : DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
                pass.setUniform("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
                pass.setUniform("ShadowSampler", shadowTarget.getColorTextureView(), ScreenPass.nearest());
                pass.setUniform("LightSettings", settings);
                pass.draw(3, 1, 0, 0);
            }
            GpuTextureView visibility = visibilityMap ? visibility(light).getColorTextureView()
                    : DepthOfFieldEffect.distanceView();
            if (light.volume() > 0) {
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                        () -> "vector3_light_volume", volumeTarget.getColorTextureView(), Optional.empty())) {
                    pass.setPipeline(RenderSystem.getCompiledPipeline(volumePipeline));
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
                    pass.setUniform("VisibilitySampler", visibility, ScreenPass.nearest());
                    pass.setUniform("VoxelTags", VoxelWorld.tags());
                    pass.setUniform("VoxelBits", VoxelWorld.bits());
                    pass.setUniform("VoxelPages", VoxelWorld.pages());
                    pass.setUniform("VoxelShapes", VoxelWorld.shapes());
                    pass.setUniform("VoxelBoxes", VoxelWorld.boxes());
                    pass.setUniform("LightSettings", settings);
                    pass.draw(3, 1, 0, 0);
                }
            }
        }
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "vector3_light_surface_composite", main.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(surfaceCompositePipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("InSampler", scene.getColorTextureView(), ScreenPass.nearest());
            pass.setUniform("LightSampler", surfaceTarget.getColorTextureView(), ScreenPass.nearest());
            pass.draw(3, 1, 0, 0);
        }
        if (hasVolume) {
            ScreenPass.copy(main, scene);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "vector3_light_volume_composite", main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(volumeCompositePipeline));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("InSampler", volumeTarget.getColorTextureView(), ScreenPass.linear());
                pass.setUniform("SceneSampler", scene.getColorTextureView(), ScreenPass.nearest());
                pass.setUniform("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
                pass.draw(3, 1, 0, 0);
            }
        }
    }

    private static RenderTarget visibility(Light light) {
        boolean still = !VoxelWorld.entityNear(light);
        VisibilityMap map = MAPS.get(light);
        if (map != null && still && map.generation == VoxelWorld.generation()) return map.target;
        RenderTarget target = map != null ? map.target
                : MAPS.size() < MAX_MAPS ? newMap() : MAPS.remove(MAPS.keySet().iterator().next()).target;
        bakeVisibility(target);
        MAPS.put(light, new VisibilityMap(target, still ? VoxelWorld.generation() : -1));
        return target;
    }

    private static RenderTarget newMap() {
        return new TextureTarget("vector3_light_visibility", MAP_SIZE, MAP_SIZE, GpuFormat.RGBA32_FLOAT, null);
    }

    private static void bakeVisibility(RenderTarget target) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "vector3_light_visibility", target.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(visibilityPipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("VoxelTags", VoxelWorld.tags());
            pass.setUniform("VoxelBits", VoxelWorld.bits());
            pass.setUniform("VoxelPages", VoxelWorld.pages());
            pass.setUniform("VoxelShapes", VoxelWorld.shapes());
            pass.setUniform("VoxelBoxes", VoxelWorld.boxes());
            pass.setUniform("LightSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void blurShadow(RenderTarget from, RenderTarget to, GpuBuffer direction) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "vector3_light_shadow_blur", to.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(shadowBlurPipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("InSampler", from.getColorTextureView(), ScreenPass.nearest());
            pass.setUniform("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
            pass.setUniform("ShadowBlur", direction);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void writeDirection(GpuBuffer buffer, float x, float y) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(x, y, 0, 0).get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
        }
    }

    private static void ensure() {
        if (surfacePipeline != null) return;
        BindGroupLayout surfaceLayout = BindGroupLayout.builder()
                .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("AlbedoSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("AlbedoDepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("DistanceSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("ShadowSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("LightSettings", UniformType.UNIFORM_BUFFER).build();
        surfacePipeline = ScreenPass.pipeline("light_surface", surfaceLayout,
                GpuFormat.RGBA16_FLOAT, BlendFunction.ADDITIVE);
        surfaceCompositePipeline = ScreenPass.pipeline("light_surface_composite", BindGroupLayout.builder()
                .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("LightSampler", UniformType.COMBINED_IMAGE_SAMPLER).build(),
                GpuFormat.RGBA8_UNORM, null);
        shadowPipeline = ScreenPass.pipeline("light_shadow", BindGroupLayout.builder()
                .withUniform("DistanceSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("VoxelTags", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBits", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelPages", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelShapes", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBoxes", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_FLOAT)
                .withUniform("LightSettings", UniformType.UNIFORM_BUFFER).build(),
                GpuFormat.RGBA16_FLOAT, null);
        shadowBlurPipeline = ScreenPass.pipeline("light_shadow_blur", BindGroupLayout.builder()
                .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("DistanceSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("ShadowBlur", UniformType.UNIFORM_BUFFER).build(),
                GpuFormat.RGBA16_FLOAT, null);
        blurAcross = RenderSystem.getDevice().createBuffer(() -> "vector3_light_shadow_blur_across",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        blurDown = RenderSystem.getDevice().createBuffer(() -> "vector3_light_shadow_blur_down",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        visibilityPipeline = ScreenPass.pipeline("light_visibility", BindGroupLayout.builder()
                .withUniform("VoxelTags", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBits", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelPages", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelShapes", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBoxes", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_FLOAT)
                .withUniform("LightSettings", UniformType.UNIFORM_BUFFER).build(),
                GpuFormat.RGBA32_FLOAT, null);
        volumePipeline = ScreenPass.pipeline("light_volume", BindGroupLayout.builder()
                .withUniform("DistanceSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("VisibilitySampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("VoxelTags", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBits", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelPages", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelShapes", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                .withUniform("VoxelBoxes", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_FLOAT)
                .withUniform("LightSettings", UniformType.UNIFORM_BUFFER).build(),
                GpuFormat.RGBA16_FLOAT, BlendFunction.ADDITIVE);
        volumeCompositePipeline = ScreenPass.pipeline("light_volume_composite", BindGroupLayout.builder()
                .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("SceneSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("DistanceSampler", UniformType.COMBINED_IMAGE_SAMPLER).build(),
                GpuFormat.RGBA8_UNORM, null);
        settings = RenderSystem.getDevice().createBuffer(() -> "vector3_light_settings",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 384);
    }

    private static void ensureShadow(RenderTarget main) {
        int width = Math.max(1, main.width / 2), height = Math.max(1, main.height / 2);
        if (shadowTarget == null || shadowBlurTarget == null) {
            shadowTarget = new TextureTarget("vector3_light_shadow", width, height, GpuFormat.RGBA16_FLOAT, null);
            shadowBlurTarget = new TextureTarget("vector3_light_shadow_blur", width, height, GpuFormat.RGBA16_FLOAT, null);
        } else if (shadowTarget.width != width || shadowTarget.height != height) {
            shadowTarget.resize(width, height);
            shadowBlurTarget.resize(width, height);
        }
        writeDirection(blurAcross, 1f / width, 0);
        writeDirection(blurDown, 0, 1f / height);
    }

    private static void ensureSurface(RenderTarget main) {
        if (surfaceTarget == null) {
            surfaceTarget = new TextureTarget("vector3_light_surface", main.width, main.height,
                    GpuFormat.RGBA16_FLOAT, null);
        } else if (surfaceTarget.width != main.width || surfaceTarget.height != main.height) {
            surfaceTarget.resize(main.width, main.height);
        }
    }

    private static void ensureVolume(RenderTarget main) {
        int width = Math.max(1, main.width / 2), height = Math.max(1, main.height / 2);
        if (volumeTarget == null) {
            volumeTarget = new TextureTarget("vector3_light_volume", width, height, GpuFormat.RGBA16_FLOAT, null);
        } else if (volumeTarget.width != width || volumeTarget.height != height) {
            volumeTarget.resize(width, height);
        }
    }
}
