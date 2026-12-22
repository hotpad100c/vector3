package ml.mypals.vectorthree.mc.render;

import ml.mypals.exit.api.Exit;
import ml.mypals.exit.api.ExitChannel;
import ml.mypals.exit.api.ExitOptions;
import ml.mypals.exit.api.PortalOverrides;
import ml.mypals.ryansrenderingkit.shape.DrawScope;
import ml.mypals.vectorthree.core.Mod;

public final class ShapeExit {
    public static final String SHAPE_FLAG = "vector3:bypass_shaders";
    public static final PortalOverrides KEEP_FORMATS = PortalOverrides.DEFAULT.withSkipExtension(PortalOverrides.Switch.KEEP);

    public static final DrawScope DRAW_SCOPE = (shape, draw) -> portal(draw);

    private static ExitChannel channel;
    private static int ownPortals;

    private ShapeExit() {}

    private static ExitChannel channel() {
        if (channel == null) channel = Exit.channel(Mod.id("shapes"), ExitOptions.DEFAULT);
        return channel;
    }

    // The UI layer is drawn after the level, where the shader pack no longer applies.
    public static boolean isActive() {
        return Exit.isActive() && !ScreenLayer.isRendering();
    }

    public static boolean isRouting() {
        return ownPortals > 0 && Exit.isRouting();
    }

    public static void portal(Runnable body) {
        portal(PortalOverrides.DEFAULT, body);
    }

    public static void portal(PortalOverrides overrides, Runnable body) {
        if (ScreenLayer.isRendering() || ownPortals == 0 && Exit.inPortal()) {
            body.run();
            return;
        }
        ownPortals++;
        try {
            channel().portal(overrides, body);
        } finally {
            ownPortals--;
        }
    }
}
