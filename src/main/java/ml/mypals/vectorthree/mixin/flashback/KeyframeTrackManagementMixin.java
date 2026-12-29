package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframeType;
import ml.mypals.vectorthree.fb.timeline.TrackManagement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = KeyframeTrack.class, remap = false)
public class KeyframeTrackManagementMixin implements TrackManagement.Holder {
    @Unique private boolean vector3$locked;
    @Unique private boolean vector3$solo;

    @Override public boolean vector3$locked() { return vector3$locked; }
    @Override public void vector3$setLocked(boolean value) { vector3$locked = value; }
    @Override public boolean vector3$solo() { return vector3$solo; }
    @Override public void vector3$setSolo(boolean value) {
        vector3$solo = value;
        TrackManagement.soloChanged();
    }

    @Inject(method = "createKeyframeChange", at = @At("HEAD"), cancellable = true)
    private void vector3$applySolo(float tick, RealTimeMapping mapping, CallbackInfoReturnable<KeyframeChange> cir) {
        KeyframeTrack track = (KeyframeTrack) (Object) this;
        // Shapes keep moving, for their children's sake, and are hidden where they are applied.
        if (track.keyframeType == ShapeKeyframeType.INSTANCE) return;
        if (!TrackManagement.audible(track)) cir.setReturnValue(null);
    }
}
