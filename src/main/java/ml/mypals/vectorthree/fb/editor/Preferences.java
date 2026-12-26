package ml.mypals.vectorthree.fb.editor;

import net.fabricmc.loader.api.FabricLoader;

public final class Preferences {
    private static final PreferenceFile FILE = new PreferenceFile(
            FabricLoader.getInstance().getConfigDir().resolve("vector3").resolve("preferences.json"));

    private Preferences() {}

    public static boolean get(String key, boolean fallback) {
        return FILE.get(key, fallback);
    }

    public static int get(String key, int fallback, int min, int max) {
        return FILE.get(key, fallback, min, max);
    }

    public static void set(String key, boolean value) {
        FILE.set(key, value);
    }

    public static void set(String key, int value) {
        FILE.set(key, value);
    }
}
