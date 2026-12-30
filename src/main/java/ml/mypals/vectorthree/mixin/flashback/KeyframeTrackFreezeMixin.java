package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.types.FreezeKeyframeType;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import ml.mypals.vectorthree.fb.clips.FreezePairs;
import ml.mypals.vectorthree.fb.clips.ProjectClock;
import ml.mypals.vectorthree.fb.timeline.TrackManagement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = KeyframeTrack.class, remap = false)
public class KeyframeTrackFreezeMixin {
    @Shadow @Final public KeyframeType<?> keyframeType;

    @Inject(method = "createKeyframeChange", at = @At("HEAD"), cancellable = true)
    private void vector3$pairedFreeze(float tick, RealTimeMapping mapping, CallbackInfoReturnable<KeyframeChange> cir) {
        if (keyframeType != FreezeKeyframeType.INSTANCE || ProjectClock.holds().isEmpty()
                || !TrackManagement.audible((KeyframeTrack) (Object) this)) return;
        cir.setReturnValue(FreezePairs.change(tick));
    }
}
