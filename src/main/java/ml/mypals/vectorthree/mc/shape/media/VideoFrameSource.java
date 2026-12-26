package ml.mypals.vectorthree.mc.shape.media;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.core.shape.media.FrameCache;
import ml.mypals.vectorthree.core.shape.media.VideoBudget;
import ml.mypals.vectorthree.core.shape.media.VideoFrame;
import ml.mypals.vectorthree.core.shape.media.VideoResolution;
import net.minecraft.client.Minecraft;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.ffmpeg.global.avutil;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

final class VideoFrameSource {
    private static final double SEEK_THRESHOLD_SECONDS = 1.0;
    private static final double REVERSE_WINDOW_SECONDS = 1.0;
    private static final AtomicInteger OPEN = new AtomicInteger();
    private static final long LOADING_DELAY_NANOS = 250_000_000L;
    private static final long SHARPEN_DELAY_NANOS = 150_000_000L;

    private final Thread thread;
    private final Object requestLock = new Object();
    private volatile boolean closed;
    private double requestedSeconds;
    private int requestedLevel;
    private boolean requestedExact;
    private long requestId;
    private long servedId = -1;

    private volatile boolean ready;
    private volatile boolean failed;
    private volatile long seekStartedNanos;
    private volatile int width = 1;
    private volatile int height = 1;
    private volatile double durationSeconds;

    private final AtomicReference<VideoFrame> latestFrame = new AtomicReference<>();
    private final AtomicLong frameVersion = new AtomicLong();
    private long consumedVersion = -1;

    static VideoFrameSource open(String file) {
        if (file == null || file.isBlank()) return null;
        return new VideoFrameSource(file);
    }

    private VideoFrameSource(String file) {
        int decoderThreads = VideoBudget.decoderThreads(Runtime.getRuntime().availableProcessors(), OPEN.incrementAndGet());
        thread = new Thread(() -> {
            try {
                runDecodeLoop(file, decoderThreads);
            } finally {
                OPEN.decrementAndGet();
            }
        }, "vector3-video-decode");
        thread.setDaemon(true);
        thread.start();
    }

    boolean isReady() { return ready; }
    boolean failed() { return failed; }
    boolean isLoading() {
        if (failed) return false;
        if (!ready || frameVersion.get() == 0) return true;
        long started = seekStartedNanos;
        return started != 0 && System.nanoTime() - started > LOADING_DELAY_NANOS;
    }
    int width() { return width; }
    int height() { return height; }
    double duration() { return durationSeconds; }

    // Exact requests never accept a frame coarser than asked for; others show it until a sharper one is worth decoding.
    void request(double seconds, int level, boolean exact) {
        synchronized (requestLock) {
            if (seconds != requestedSeconds || exact && (!requestedExact || level < requestedLevel)) requestId++;
            requestedSeconds = seconds;
            requestedLevel = level;
            requestedExact = exact;
            requestLock.notifyAll();
        }
    }

    boolean awaitOpen(long timeoutMillis) {
        return await(timeoutMillis, () -> ready || failed) && ready;
    }

    boolean awaitServed(long timeoutMillis) {
        return await(timeoutMillis, () -> servedId >= requestId);
    }

    private boolean await(long timeoutMillis, java.util.function.BooleanSupplier done) {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        synchronized (requestLock) {
            try {
                while (!done.getAsBoolean() && !failed && !closed) {
                    long left = deadline - System.nanoTime();
                    if (left <= 0) return false;
                    requestLock.wait(Math.max(1, left / 1_000_000L));
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    @Nullable VideoFrame pollFrame() {
        long version = frameVersion.get();
        if (version == consumedVersion) return null;
        consumedVersion = version;
        return latestFrame.get();
    }

    private void runDecodeLoop(String file, int decoderThreads) {
        FFmpegFrameGrabber grabber;
        try {
            Path path = Path.of(file);
            if (!path.isAbsolute()) path = Minecraft.getInstance().gameDirectory.toPath().resolve(path);
            path = path.toAbsolutePath().normalize();
            grabber = new FFmpegFrameGrabber(path.toFile());
            // RGBA bytes read as little-endian ints are already the ABGR NativeImage wants.
            grabber.setPixelFormat(avutil.AV_PIX_FMT_RGBA);
            grabber.setVideoOption("threads", Integer.toString(decoderThreads));
            grabber.start();
        } catch (Exception exception) {
            Mod.LOGGER.warn("Could not open video file {}", file, exception);
            failed = true;
            synchronized (requestLock) { requestLock.notifyAll(); }
            return;
        }
        width = Math.max(1, grabber.getImageWidth());
        height = Math.max(1, grabber.getImageHeight());
        long lengthMicros = grabber.getLengthInTime();
        durationSeconds = lengthMicros > 0 ? lengthMicros / 1_000_000.0 : 0;
        ready = true;
        synchronized (requestLock) { requestLock.notifyAll(); }

        try {
            decodeUntilClosed(grabber, file);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception exception) {
                Mod.LOGGER.warn("Failed to close video decoder for {}", file, exception);
            }
        }
    }

    // Decoders only run forwards, so going backwards decodes a window before the target once and then
    // serves the following backward steps from this cache. A cached frame at t shows for requests in
    // (t - interval, t], the same "first frame at or after" rule forward decoding uses. Decode thread only.
    private final FrameCache cache = new FrameCache();
    private int level;

    private void decodeUntilClosed(FFmpegFrameGrabber grabber, String file) throws InterruptedException {
        double interval = grabber.getFrameRate() > 0 ? 1 / grabber.getFrameRate() : 1 / 30.0;
        double lastDecodedSeconds = -1;
        double lastRequested = Double.NaN;
        long requestedSince = 0;
        int sharpenedTo = Integer.MAX_VALUE;
        while (!closed) {
            double seconds;
            long id;
            int wanted;
            boolean exact, sharpen;
            synchronized (requestLock) {
                seconds = requestedSeconds;
                id = requestId;
                wanted = requestedLevel;
                exact = requestedExact;
                sharpen = seconds == lastRequested && coarserThan(wanted) && wanted < sharpenedTo
                        && (exact || System.nanoTime() - requestedSince > SHARPEN_DELAY_NANOS);
                if (seconds == lastRequested && !sharpen) {
                    if (servedId != id) {
                        servedId = id;
                        requestLock.notifyAll();
                    } else {
                        cache.trim(seconds, maxFrames());
                        requestLock.wait(200);
                    }
                    continue;
                }
            }
            if (sharpen) {
                sharpenedTo = wanted;
                seconds = Math.min(seconds, latestFrame.get().seconds());
            } else {
                lastRequested = seconds;
                requestedSince = System.nanoTime();
                sharpenedTo = Integer.MAX_VALUE;
            }
            if (sharpen || exact) cache.dropCoarserThan(wanted);
            try {
                if (serveCached(seconds, interval)) continue;
                if (level != wanted) {
                    level = wanted;
                    grabber.setImageWidth(VideoResolution.scaled(width, level));
                    grabber.setImageHeight(VideoResolution.scaled(height, level));
                }
                int maxFrames = maxFrames();
                double reverseWindow = Math.min(REVERSE_WINDOW_SECONDS, (maxFrames - 2) * interval);

                // A single bad seek/grab must not kill this thread, or the shape would freeze on its last
                // frame forever. Each request is isolated so a failure only skips that frame.
                try {
                    boolean backward = !sharpen && lastDecodedSeconds >= 0 && seconds < lastDecodedSeconds;
                    boolean farJump = lastDecodedSeconds < 0 || backward || sharpen
                            || seconds - lastDecodedSeconds > SEEK_THRESHOLD_SECONDS;
                    double windowStart = seconds;
                    if (farJump) {
                        seekStartedNanos = System.nanoTime();
                        windowStart = backward ? Math.max(0, seconds - reverseWindow) : seconds;
                        grabber.setTimestamp((long) (windowStart * 1_000_000));
                        lastDecodedSeconds = -1;
                    } else if (lastDecodedSeconds >= seconds) {
                        continue;
                    }

                    VideoFrame target = null;
                    Frame frame;
                    while ((frame = grabber.grabImage()) != null) {
                        lastDecodedSeconds = frame.timestamp / 1_000_000.0;
                        boolean reached = lastDecodedSeconds >= seconds - 1.0e-4;
                        if (reached || backward && lastDecodedSeconds > windowStart - interval) {
                            VideoFrame copy = copyFrame(frame, lastDecodedSeconds);
                            cache.put(copy);
                            if (reached) target = copy;
                        }
                        if (reached) break;
                    }
                    if (target != null && !backward) cache.keepOnly(target);
                    if (target == null) target = cache.last();
                    if (target != null) publish(target);
                    cache.trim(seconds, maxFrames);
                } catch (Exception exception) {
                    Mod.LOGGER.warn("Video seek/decode failed for {} at {}s, skipping", file, seconds, exception);
                    lastDecodedSeconds = -1;
                } finally {
                    seekStartedNanos = 0;
                }
            } finally {
                if (!exact || !coarserThan(wanted) || wanted >= sharpenedTo) {
                    synchronized (requestLock) {
                        servedId = id;
                        requestLock.notifyAll();
                    }
                }
            }
        }
    }

    private boolean coarserThan(int wanted) {
        VideoFrame shown = latestFrame.get();
        return shown != null && shown.level() > wanted;
    }

    private int maxFrames() {
        return VideoBudget.reverseFrames(Runtime.getRuntime().maxMemory(), OPEN.get(), 4L * VideoResolution.scaled(width, level) * VideoResolution.scaled(height, level));
    }

    private boolean serveCached(double seconds, double interval) {
        VideoFrame frame = cache.find(seconds, interval);
        if (frame == null) return false;
        publish(frame);
        return true;
    }

    private void publish(VideoFrame frame) {
        if (latestFrame.getAndSet(frame) == frame) return;
        cache.show(frame);
        frameVersion.incrementAndGet();
    }

    private VideoFrame copyFrame(Frame frame, double seconds) {
        int width = frame.imageWidth, height = frame.imageHeight, stride = frame.imageStride;
        int[] pixels = cache.acquire(width * height);
        ByteBuffer bytes = ((ByteBuffer) frame.image[0]).duplicate().order(ByteOrder.LITTLE_ENDIAN);
        if (stride == width * 4) {
            bytes.position(0);
            bytes.asIntBuffer().get(pixels, 0, width * height);
        } else {
            for (int y = 0; y < height; y++) {
                bytes.position(y * stride);
                bytes.asIntBuffer().get(pixels, y * width, width);
            }
        }
        return new VideoFrame(pixels, width, height, level, seconds);
    }

    void close() {
        closed = true;
        synchronized (requestLock) { requestLock.notifyAll(); }
    }
}
