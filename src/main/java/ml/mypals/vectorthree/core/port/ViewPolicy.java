package ml.mypals.vectorthree.core.port;

import org.jetbrains.annotations.Nullable;

public interface ViewPolicy {
    boolean mainViewDetached();

    boolean focusOverlayActive();

    @Nullable SkyOverride skyOverride();

    @Nullable CameraOffset cameraShake();

    record SkyOverride(float r, float g, float b, float a) {}

    record CameraOffset(float forward, float up, float left) {}

    ViewPolicy NONE = new ViewPolicy() {
        public boolean mainViewDetached() { return false; }
        public boolean focusOverlayActive() { return false; }
        public @Nullable SkyOverride skyOverride() { return null; }
        public @Nullable CameraOffset cameraShake() { return null; }
    };
}
