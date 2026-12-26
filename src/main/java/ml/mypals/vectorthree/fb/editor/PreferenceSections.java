package ml.mypals.vectorthree.fb.editor;

import java.util.ArrayList;
import java.util.List;

public final class PreferenceSections {
    private static final List<Runnable> SECTIONS = new ArrayList<>();

    private PreferenceSections() {}

    public static void add(Runnable section) {
        SECTIONS.add(section);
    }

    public static void render() {
        SECTIONS.forEach(Runnable::run);
    }
}
