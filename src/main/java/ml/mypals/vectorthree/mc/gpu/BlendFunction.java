package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL11;

public record BlendFunction(int srcColor, int dstColor, int srcAlpha, int dstAlpha) {
    public static final BlendFunction TRANSLUCENT = new BlendFunction(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    public static final BlendFunction ADDITIVE = new BlendFunction(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
}
