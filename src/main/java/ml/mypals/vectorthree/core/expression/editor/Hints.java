package ml.mypals.vectorthree.core.expression.editor;


import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface Hints {
    List<String> members(String target);

    @Nullable String describe(String expression);

    List<String> names();

    List<Suggestion> arguments(String function);
}
