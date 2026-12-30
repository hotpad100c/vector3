package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.keyframe.impl.FreezeKeyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = FreezeKeyframe.class, remap = false)
public interface FreezeKeyframeAccessor {
    @Accessor("frozenDelay")
    int vector3$frozenDelay();
}
