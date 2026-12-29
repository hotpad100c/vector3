package ml.mypals.vectorthree.mixin.flashback;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.expression.EvalContext;
import ml.mypals.vectorthree.fb.timeline.KeyframeScope;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = EditorState.class, remap = false)
public class EditorStateExpressionMixin {
    @WrapMethod(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V")
    private void vector3$expressionContext(KeyframeHandler handler, float tick, long stamp, Operation<Void> original) {
        EvalContext.begin(tick);
        ShapeTrackRegistry.beginBatch();
        try {
            original.call(handler, tick, stamp);
        } finally {
            ShapeTrackRegistry.endBatch();
            EvalContext.end();
        }
    }

    @ModifyExpressionValue(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V",
            at = @At(value = "INVOKE", target = "Lcom/moulberry/flashback/state/EditorState;getCurrentScene(J)Lcom/moulberry/flashback/state/EditorScene;"))
    private EditorScene vector3$expressionScene(EditorScene scene) {
        EvalContext.scene(scene);
        return scene;
    }

    @ModifyExpressionValue(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V",
            at = @At(value = "FIELD", target = "Lcom/moulberry/flashback/state/EditorScene;keyframeTracks:Ljava/util/List;"))
    private List<KeyframeTrack> vector3$scopedTracks(List<KeyframeTrack> tracks, @Local(argsOnly = true) KeyframeHandler handler) {
        return KeyframeScope.tracks(handler, tracks);
    }
}
