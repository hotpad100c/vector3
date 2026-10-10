package ml.mypals.vectorthree.mc;

import ml.mypals.vectorthree.mixin.minecraft.ClientLevelInvoker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class Levels {
    private Levels() {}

    public static @Nullable Entity entity(@Nullable ClientLevel level, UUID id) {
        return level == null ? null : ((ClientLevelInvoker) level).vector3$entities().get(id);
    }
}
