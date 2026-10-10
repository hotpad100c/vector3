package ml.mypals.vectorthree.mc.gpu;

public record DepthStencilState(CompareOp compare, boolean write) {
    public static final DepthStencilState DEFAULT = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true);
}
