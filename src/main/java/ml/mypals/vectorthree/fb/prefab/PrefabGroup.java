package ml.mypals.vectorthree.fb.prefab;

import ml.mypals.vectorthree.core.prefab.PrefabTransform;


import org.jetbrains.annotations.Nullable;

public record PrefabGroup(String id, String name, @Nullable Prefab prefab, @Nullable PrefabTransform transform,
                          float timeScale, int startTick) {
    public boolean placed() {
        return prefab != null && transform != null;
    }

    public PrefabGroup withName(String name) {
        return new PrefabGroup(id, name, prefab, transform, timeScale, startTick);
    }

    public PrefabGroup withStartTick(int startTick) {
        return new PrefabGroup(id, name, prefab, transform, timeScale, startTick);
    }

    public PrefabGroup withPlacement(PrefabTransform transform, float timeScale, int startTick) {
        return new PrefabGroup(id, name, prefab, transform, timeScale, startTick);
    }
}
