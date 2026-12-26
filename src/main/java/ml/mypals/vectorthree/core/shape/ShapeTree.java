package ml.mypals.vectorthree.core.shape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public final class ShapeTree {
    private final Map<String, String> parents = new LinkedHashMap<>();
    private final Map<String, List<String>> children = new LinkedHashMap<>();
    private final List<String> roots = new ArrayList<>();

    /** Shapes whose parent is missing or part of a cycle with them are listed as roots, so none disappear. */
    public ShapeTree(Map<String, String> declaredParents) {
        declaredParents.forEach((id, parent) -> {
            boolean attached = parent != null && declaredParents.containsKey(parent)
                    && !reaches(parent, id, current -> single(declaredParents.get(current)));
            if (attached) {
                parents.put(id, parent);
                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(id);
            } else {
                roots.add(id);
            }
        });
    }

    public List<String> roots() {
        return roots;
    }

    public List<String> children(String id) {
        return children.getOrDefault(id, List.of());
    }

    public boolean canParent(String child, String parent) {
        return !reaches(parent, child, current -> single(parents.get(current)));
    }

    public Set<String> withAncestors(Predicate<String> matches) {
        Set<String> shown = new LinkedHashSet<>();
        for (String root : roots) collect(root, matches, shown);
        return shown;
    }

    private boolean collect(String id, Predicate<String> matches, Set<String> shown) {
        boolean show = matches.test(id);
        for (String child : children(id)) show |= collect(child, matches, shown);
        if (show) shown.add(id);
        return show;
    }

    public static boolean reaches(String from, String target, Function<String, Collection<String>> parentsOf) {
        List<String> open = new ArrayList<>(List.of(from));
        Set<String> visited = new HashSet<>();
        while (!open.isEmpty()) {
            String current = open.removeLast();
            if (current.equals(target)) return true;
            if (visited.add(current)) open.addAll(parentsOf.apply(current));
        }
        return false;
    }

    private static List<String> single(String id) {
        return id == null ? List.of() : List.of(id);
    }
}
