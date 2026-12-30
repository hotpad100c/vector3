package ml.mypals.vectorthree.core.port;

import java.util.Map;

public interface Splines {
    double catmullRom(float p0, float p1, float p2, float p3, float t1, float t2, float t3, float amount);

    double hermite(Map<Float, Double> points, float at);
}
