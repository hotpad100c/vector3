package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL11;

public enum IndexType {
    SHORT(GL11.GL_UNSIGNED_SHORT, 2),
    INT(GL11.GL_UNSIGNED_INT, 4);

    public final int gl, bytes;

    IndexType(int gl, int bytes) {
        this.gl = gl;
        this.bytes = bytes;
    }
}
