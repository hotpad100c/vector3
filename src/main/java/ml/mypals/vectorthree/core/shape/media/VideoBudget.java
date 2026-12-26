package ml.mypals.vectorthree.core.shape.media;

public final class VideoBudget {
    private static final long MAX_BYTES_PER_VIDEO = 192L << 20;
    private static final int MAX_DECODER_THREADS = 4;

    private VideoBudget() {}

    public static int reverseFrames(long heapBytes, int openVideos, long frameBytes) {
        long share = Math.min(MAX_BYTES_PER_VIDEO, heapBytes / 4 / Math.max(1, openVideos));
        return Math.clamp(share / frameBytes, 2, 120);
    }

    public static int decoderThreads(int processors, int openVideos) {
        return Math.clamp(processors / Math.max(1, openVideos), 1, MAX_DECODER_THREADS);
    }
}
