package ml.mypals.vectorthree.mc.gpu;

import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

/** Packs values the way a std140 uniform block lays them out. */
public final class Std140Builder {
    private final ByteBuffer buffer;

    private Std140Builder(ByteBuffer buffer) {
        this.buffer = buffer;
        buffer.order(java.nio.ByteOrder.nativeOrder());
    }

    public static Std140Builder onStack(MemoryStack stack, int size) {
        return new Std140Builder(stack.malloc(size));
    }

    public static Std140Builder intoBuffer(ByteBuffer buffer) {
        return new Std140Builder(buffer);
    }

    private void align(int bytes) {
        int position = buffer.position();
        int rest = position % bytes;
        if (rest != 0) buffer.position(position + bytes - rest);
    }

    public Std140Builder putFloat(float value) {
        align(4);
        buffer.putFloat(value);
        return this;
    }

    public Std140Builder putInt(int value) {
        align(4);
        buffer.putInt(value);
        return this;
    }

    public Std140Builder putVec2(float x, float y) {
        align(8);
        buffer.putFloat(x).putFloat(y);
        return this;
    }

    public Std140Builder putVec3(float x, float y, float z) {
        align(16);
        buffer.putFloat(x).putFloat(y).putFloat(z);
        return this;
    }

    public Std140Builder putVec4(float x, float y, float z, float w) {
        align(16);
        buffer.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
        return this;
    }

    public Std140Builder putIVec4(int x, int y, int z, int w) {
        align(16);
        buffer.putInt(x).putInt(y).putInt(z).putInt(w);
        return this;
    }

    public Std140Builder putMat4f(Matrix4fc matrix) {
        align(16);
        matrix.get(buffer.position(), buffer);
        buffer.position(buffer.position() + 64);
        return this;
    }

    public ByteBuffer get() {
        buffer.flip();
        return buffer;
    }
}
