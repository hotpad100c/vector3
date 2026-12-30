package ml.mypals.vectorthree.fb.editor;

import java.util.function.Supplier;

// Edits made outside an ImGui frame (e.g. by the MCP server) must not query ImGui state.
public final class ScriptedEdit {
    private static int depth;

    private ScriptedEdit() {}

    public static boolean active() {
        return depth > 0;
    }

    public static <T> T run(Supplier<T> edit) {
        depth++;
        try {
            return edit.get();
        } finally {
            depth--;
        }
    }
}
