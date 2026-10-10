package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.core.Mod;
import com.mojang.blaze3d.platform.NativeImage;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.core.shape.media.ImageDecoder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Effect textures given either as a resource ID or as an image file on disk. */
public final class EffectTextures {
    private static final Map<Path, Optional<ResourceLocation>> FILES = new HashMap<>();

    private static final Map<Path, Long> MISSING = new HashMap<>();
    private static final long RECHECK_NANOS = 1_000_000_000L;

    private EffectTextures() {}

    public static GpuTextureView view(String source) {
        if (source == null || source.isBlank()) return null;
        ResourceLocation id = file(source.trim());
        if (id == null) {
            id = ResourceLocation.tryParse(source.trim());
            if (id == null || Minecraft.getInstance().getResourceManager().getResource(id).isEmpty()) return null;
        }
        return new GpuTextureView(Minecraft.getInstance().getTextureManager().getTexture(id).getId(), 0, 0);
    }

    private static ResourceLocation file(String source) {
        Path path;
        try {
            path = Path.of(source);
            if (!path.isAbsolute()) path = Minecraft.getInstance().gameDirectory.toPath().resolve(path);
            path = path.toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            return null;
        }
        Optional<ResourceLocation> cached = FILES.get(path);
        if (cached != null) return cached.orElse(null);
        long now = System.nanoTime();
        Long missedAt = MISSING.get(path);
        if (missedAt != null && now - missedAt < RECHECK_NANOS) return null;
        if (!Files.isRegularFile(path)) {
            MISSING.put(path, now);
            return null;
        }
        MISSING.remove(path);
        ResourceLocation id = null;
        try {
            NativeImage image = ImageDecoder.decode(path);
            id = Mod.idFor("effect_texture", path.toString());
            final Path imagePath = path;
            Minecraft.getInstance().getTextureManager().register(id,
                    new DynamicTexture(image));
        } catch (IOException | RuntimeException exception) {
            Mod.LOGGER.warn("Could not load effect texture {}", path, exception);
            id = null;
        }
        FILES.put(path, Optional.ofNullable(id));
        return id;
    }

    public static void clear() {
        Minecraft minecraft = Minecraft.getInstance();
        for (Optional<ResourceLocation> id : FILES.values()) id.ifPresent(minecraft.getTextureManager()::release);
        FILES.clear();
        MISSING.clear();
    }
}
