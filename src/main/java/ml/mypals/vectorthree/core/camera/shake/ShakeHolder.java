package ml.mypals.vectorthree.core.camera.shake;

import org.jetbrains.annotations.Nullable;

public interface ShakeHolder {
    @Nullable ShakeParams vector3$shake();

    void vector3$setShake(@Nullable ShakeParams params);

    default double @Nullable [] vector3$phases() {
        return null;
    }

    default void vector3$setPhases(double @Nullable [] phases) {}
}
