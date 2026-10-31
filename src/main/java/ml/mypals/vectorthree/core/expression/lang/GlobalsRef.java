package ml.mypals.vectorthree.core.expression.lang;

import java.util.List;

record GlobalsRef(Scope scope) implements Value.Obj {
    @Override
    public Value member(String name) {
        return scope.global(name);
    }

    @Override
    public List<String> members() {
        return scope.globalNames();
    }

    @Override
    public String describe() {
        return "global";
    }
}
