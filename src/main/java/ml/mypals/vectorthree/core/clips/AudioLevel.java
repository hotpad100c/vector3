package ml.mypals.vectorthree.core.clips;

public interface AudioLevel {
    float vector3$volume();

    float vector3$pitch();

    void vector3$setLevel(float volume, float pitch);

    final class Playing {
        public static float volume = 1;

        private Playing() {}
    }
}
