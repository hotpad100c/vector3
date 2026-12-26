package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.timeline.TrackGroups;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = KeyframeTrack.class, remap = false)
public class KeyframeTrackFoldGroupMixin implements TrackGroups.TrackHolder {
    // Saved with the track by Flashback's reflective Gson.
    @Unique private String vector3$trackGroup;

    @Override public String vector3$trackGroup() { return vector3$trackGroup; }
    @Override public void vector3$setTrackGroup(String id) { vector3$trackGroup = id; }
}
