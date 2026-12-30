package ml.mypals.vectorthree.core.curve;

import org.jetbrains.annotations.Nullable;

public interface CurveHolder {
    @Nullable SpeedCurve vector3$curve();

    void vector3$setCurve(@Nullable SpeedCurve curve);
}
