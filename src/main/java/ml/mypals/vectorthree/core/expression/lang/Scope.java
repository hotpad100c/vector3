package ml.mypals.vectorthree.core.expression.lang;

import java.util.List;

public interface Scope {
    double tick();

    Value value();

    Value track(String name);

    Value entity(String id);

    Value camera();

    default Value self() {
        throw new ExprError("self is not available here");
    }

    default Value global(String name) {
        throw new ExprError("there are no global variables here");
    }

    default List<String> globalNames() {
        return List.of();
    }

    default void let(String name, Value value) {
    }

    static Scope ofTick(double tick) {
        return new Scope() {
            @Override public double tick() { return tick; }
            @Override public Value value() { throw new ExprError("value is not available here"); }
            @Override public Value track(String name) { throw new ExprError("no track \"" + name + "\""); }
            @Override public Value entity(String id) { throw new ExprError("no entity \"" + id + "\""); }
            @Override public Value camera() { throw new ExprError("camera is not available here"); }
        };
    }
}
