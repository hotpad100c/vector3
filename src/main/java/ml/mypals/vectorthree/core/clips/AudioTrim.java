package ml.mypals.vectorthree.core.clips;

import java.nio.file.Path;

public interface AudioTrim {
    int vector3$audioIn();

    int vector3$audioLength();

    void vector3$setAudioTrim(int in, int length);

    int vector3$audioTicks();

    void vector3$setPath(Path path);
}
