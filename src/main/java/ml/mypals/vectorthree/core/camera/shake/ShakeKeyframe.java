package ml.mypals.vectorthree.core.camera.shake;

public interface ShakeKeyframe {
    float vector3$frequencyX();

    float vector3$frequencyY();

    void vector3$setBase(float frequencyX, float amplitudeX, float frequencyY, float amplitudeY);
}
