package ml.mypals.vectorthree.core.expression;

public record GlobalVariable(String name, String source) {
    public GlobalVariable withName(String name) {
        return new GlobalVariable(name, source);
    }

    public GlobalVariable withSource(String source) {
        return new GlobalVariable(name, source);
    }
}
