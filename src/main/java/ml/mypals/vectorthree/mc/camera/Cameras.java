package ml.mypals.vectorthree.mc.camera;

import ml.mypals.vectorthree.mixin.minecraft.GameRendererInvoker;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

public final class Cameras {
    private Cameras() {}

    /** The vertical field of view in degrees that the level is drawn with. */
    public static float fov(Camera camera) {
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        return (float) ((GameRendererInvoker) minecraft.gameRenderer).vector3$fov(camera, partialTick, true);
    }
}
