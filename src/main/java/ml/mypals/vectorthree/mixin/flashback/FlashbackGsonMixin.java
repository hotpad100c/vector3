package ml.mypals.vectorthree.mixin.flashback;

import com.google.gson.GsonBuilder;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.state.EditorSceneHistory;
import ml.mypals.vectorthree.fb.custom.CustomKeyframe;
import ml.mypals.vectorthree.fb.custom.CustomKeyframes;
import ml.mypals.vectorthree.fb.editor.SavedHistory;
import ml.mypals.vectorthree.fb.prefab.PrefabGroupStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlashbackGson.class)
public class FlashbackGsonMixin {
    // A hierarchy adapter, so CustomKeyframe subclasses such as ShapeKeyframe are covered too.
    @Inject(method = "build", at = @At("RETURN"), remap = false)
    private static void vector3$registerCustomKeyframeAdapter(CallbackInfoReturnable<GsonBuilder> cir) {
        cir.getReturnValue().registerTypeHierarchyAdapter(CustomKeyframe.class, CustomKeyframes.SERIALIZER);
        cir.getReturnValue().registerTypeAdapter(PrefabGroupStore.class, PrefabGroupStore.ADAPTER);
        cir.getReturnValue().registerTypeAdapter(EditorSceneHistory.class, new SavedHistory());
    }
}
