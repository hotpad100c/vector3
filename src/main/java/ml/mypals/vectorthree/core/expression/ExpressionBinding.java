package ml.mypals.vectorthree.core.expression;

public record ExpressionBinding(String widget, int component, String source, boolean enabled) {
    public static final int ALL = -1;

    public ExpressionBinding withSource(String source) {
        return new ExpressionBinding(widget, component, source, enabled);
    }

    public ExpressionBinding withEnabled(boolean enabled) {
        return new ExpressionBinding(widget, component, source, enabled);
    }

    public boolean targets(String widget, int component) {
        return this.widget.equals(widget) && this.component == component;
    }
}
