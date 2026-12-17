package ml.mypals.vectorthree.mc.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.Model;
import org.jetbrains.annotations.Nullable;

/**
 * EMF re-runs its animations while the model is being drawn, after Vector3 has posed it, so the pose is applied again
 * from EmfHooks. EmfHooks (which links against EMF) is never loaded when EMF isn't installed.
 */
public final class EmfCompat {
    public static final boolean LOADED = FabricLoader.getInstance().isModLoaded("entity_model_features");

    static @Nullable Model<?> model;
    static @Nullable Object state;

    private EmfCompat() {}

    public static void register() {
        if (LOADED) EmfHooks.register();
    }

    public static void posed(Model<?> posedModel, @Nullable Object posedState) {
        if (!LOADED) return;
        model = posedState == null ? null : posedModel;
        state = posedState;
    }
}
