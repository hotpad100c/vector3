package ml.mypals.vectorthree.mixin.minecraft.area;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.shape.area.AreaShape;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class AreaOutlineSubmitMixin {
    @Unique
    private static final Identifier vector3$AREA_OUTLINE_CHAIN = Mod.id("area_entity_outline");
    @Unique
    private boolean vector3$areaOutlines;

    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void vector3$submitAreaOutlines(LevelRenderState levelRenderState, SubmitNodeCollector collector,
            boolean bl, CallbackInfo ci) {
        vector3$areaOutlines = false;
        if (!(collector instanceof SubmitNodeStorage submits) || levelRenderState.cameraRenderState == null) return;
        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;
        for (String shapeId : ShapeTrackRegistry.shapeIds()) {
            if (ShapeTrackRegistry.shape(shapeId) instanceof AreaShape area && area.hasOutline()) {
                area.submitOutline(submits, cameraPos);
                vector3$areaOutlines = true;
            }
        }
        if (vector3$areaOutlines) levelRenderState.shouldShowEntityOutlines = true;
    }

    // Our chain matches vanilla's entity_outline for 0/1 alpha, so it only replaces it on frames with area outlines.
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"),
            index = 0)
    private Identifier vector3$areaOutlineChain(Identifier id) {
        return vector3$areaOutlines ? vector3$AREA_OUTLINE_CHAIN : id;
    }
}
