package ml.mypals.vectorthree.mixin.flashback;

import ml.mypals.vectorthree.fb.curve.SpeedCurves;
import ml.mypals.vectorthree.fb.prefab.PrefabGroups;
import com.google.gson.*;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.TimelapseKeyframe;
import com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe;
import ml.mypals.vectorthree.fb.custom.CustomKeyframe;
import ml.mypals.vectorthree.fb.custom.CustomKeyframeType;
import ml.mypals.vectorthree.fb.custom.CustomKeyframes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Type;

/** Flashback's Keyframe adapter only knows its own types; save and load vector3's custom ones. */
@Mixin(Keyframe.TypeAdapter.class)
public class KeyframeTypeAdapterMixin {
    @Inject(method = "serialize(Lcom/moulberry/flashback/keyframe/Keyframe;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;", at = @At("HEAD"), cancellable = true, remap = false)
    private void vector3$serialize(Keyframe keyframe, Type type, JsonSerializationContext context,
            CallbackInfoReturnable<JsonElement> cir) {
        if (keyframe instanceof CustomKeyframe<?> custom) cir.setReturnValue(CustomKeyframes.write(custom, context));
        // Flashback reads these two here but throws when writing them.
        else if (keyframe instanceof TrackEntityKeyframe || keyframe instanceof TimelapseKeyframe) {
            JsonObject json = context.serialize(keyframe).getAsJsonObject();
            json.add("interpolation_type", context.serialize(keyframe.interpolationType()));
            cir.setReturnValue(json);
        }
    }

    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lcom/moulberry/flashback/keyframe/Keyframe;", at = @At("HEAD"), cancellable = true, remap = false)
    private void vector3$deserialize(JsonElement element, Type type, JsonDeserializationContext context,
            CallbackInfoReturnable<Keyframe> cir) {
        if (!element.isJsonObject()) return;
        JsonObject json = element.getAsJsonObject();
        if (!json.has("type")) return;
        CustomKeyframeType<?> custom = CustomKeyframes.byId(json.get("type").getAsString());
        if (custom != null) cir.setReturnValue(CustomKeyframes.read(custom, json, context));
    }

    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lcom/moulberry/flashback/keyframe/Keyframe;", at = @At("RETURN"), remap = false)
    private void vector3$deserializeGroup(JsonElement element, Type type, JsonDeserializationContext context,
            CallbackInfoReturnable<Keyframe> cir) {
        if (element.isJsonObject() && cir.getReturnValue() != null) {
            PrefabGroups.readGroup(cir.getReturnValue(), element.getAsJsonObject());
            SpeedCurves.read(cir.getReturnValue(), element.getAsJsonObject());
            ml.mypals.vectorthree.core.pose.ModelPartHolder.read(cir.getReturnValue(), element.getAsJsonObject());
            ml.mypals.vectorthree.fb.channel.ChannelMasks.read(cir.getReturnValue(), element.getAsJsonObject());
        }
    }
}
