package ml.mypals.vectorthree.mixin.minecraft.pose;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AgeableListModel.class)
public interface AgeableListModelInvoker {
    @Invoker("headParts")
    Iterable<ModelPart> vector3$headParts();

    @Invoker("bodyParts")
    Iterable<ModelPart> vector3$bodyParts();
}
