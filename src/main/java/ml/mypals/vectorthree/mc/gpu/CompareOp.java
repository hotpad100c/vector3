package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL11;

public enum CompareOp {
    ALWAYS_PASS(GL11.GL_ALWAYS),
    LESS_THAN_OR_EQUAL(GL11.GL_LEQUAL),
    LESS_THAN(GL11.GL_LESS),
    EQUAL(GL11.GL_EQUAL),
    GREATER_THAN(GL11.GL_GREATER),
    GREATER_THAN_OR_EQUAL(GL11.GL_GEQUAL),
    NOT_EQUAL(GL11.GL_NOTEQUAL),
    NEVER_PASS(GL11.GL_NEVER);

    public final int gl;

    CompareOp(int gl) {
        this.gl = gl;
    }
}
