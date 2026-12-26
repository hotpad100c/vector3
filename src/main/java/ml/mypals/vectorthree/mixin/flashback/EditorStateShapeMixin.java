package ml.mypals.vectorthree.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import ml.mypals.vectorthree.fb.shape.ShapeHold;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframeType;
import ml.mypals.vectorthree.fb.timeline.TrackManagement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Map;

@Mixin(value = EditorState.class, remap = false)
public abstract class EditorStateShapeMixin {
    @Shadow public abstract EditorScene getCurrentScene(long stamp);

    @WrapOperation(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V",
            at = @At(value = "INVOKE", target = "Lcom/moulberry/flashback/state/KeyframeTrack;createKeyframeChange(FLcom/moulberry/flashback/state/RealTimeMapping;)Lcom/moulberry/flashback/keyframe/change/KeyframeChange;"))
    private KeyframeChange vector3$shapeChange(KeyframeTrack track, float tick, RealTimeMapping mapping,
            Operation<KeyframeChange> original, @Local(argsOnly = true) long stamp,
            @Share("shapeTracks") LocalRef<Map<String, List<KeyframeTrack>>> shapeTracks) {
        KeyframeChange change = original.call(track, tick, mapping);
        if (track.keyframeType != ShapeKeyframeType.INSTANCE) return change;
        EditorScene scene = getCurrentScene(stamp);
        if (change == null) {
            if (shapeTracks.get() == null) shapeTracks.set(ShapeHold.tracksByShape(scene));
            change = ShapeHold.change(track, shapeTracks.get(), tick, mapping);
        }
        return TrackManagement.audible(scene, track) ? change : ShapeKeyframeType.hidden(change);
    }
}
