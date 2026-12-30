package ml.mypals.vectorthree.fb.shape;

import java.util.function.Consumer;

@FunctionalInterface
public interface ShapeTrackEditor {
    void edit(ShapeKeyframe keyframe, Consumer<Consumer<ShapeKeyframe>> update);
}
