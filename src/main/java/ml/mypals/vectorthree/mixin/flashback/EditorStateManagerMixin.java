package ml.mypals.vectorthree.mixin.flashback;

import ml.mypals.vectorthree.fb.Editors;
import com.moulberry.flashback.state.EditorStateManager;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.mc.vfx.ScreenVFXRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EditorStateManager.class, remap = false)
public class EditorStateManagerMixin {
    @Inject(method = "reset", at = @At("TAIL"))
    private static void vector3$clearOnReplayClosed(CallbackInfo ci) {
        Editors.clearAll();
        ShapeTrackRegistry.clear();
        ScreenVFXRenderer.clear();
        EntityPoses.clear();
        ml.mypals.vectorthree.fb.expression.ExpressionEditor.reset();
        ml.mypals.vectorthree.fb.expression.Globals.reset();
    }
}
