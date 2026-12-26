package ml.mypals.vectorthree.mc.shape.line;

import java.awt.Color;
import ml.mypals.ryansrenderingkit.shape.line.LineShape;
import net.minecraft.world.phys.Vec3;

// RRK's line moves its own position to the middle of its points on every rebuild; this one leaves the position
// alone and draws the points relative to it.
public final class LocalLineShape extends LineShape {
    public LocalLineShape(Vec3 start, Vec3 end, Color color, float lineWidth, boolean seeThrough) {
        super(RenderingType.BATCH, transformer -> {}, start, end, color, lineWidth, seeThrough);
    }

    @Override
    protected void generateRawGeometry(boolean lerp) {
        getModelVertexes().clear();
        getModelVertexes().add(getStart(lerp));
        getModelVertexes().add(getEnd(lerp));
        setIndexBuffer(new int[]{0, 1});
    }
}
