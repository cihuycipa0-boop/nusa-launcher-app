package git.artdeell.mojo.nusa;

import java.util.concurrent.atomic.AtomicInteger;

/** Penghitung frame game. Dipanggil setiap game mengirim frame baru ke TextureView. */
public final class FpsMeter {
    private static final AtomicInteger FRAMES = new AtomicInteger();
    private static volatile boolean sSeenFrame = false;

    private FpsMeter() {}

    public static void onFrame() {
        FRAMES.incrementAndGet();
        sSeenFrame = true;
    }

    public static boolean hasSeenFrame() {
        return sSeenFrame;
    }

    /** Ambil jumlah frame sejak panggilan terakhir lalu reset. */
    public static int drain() {
        return FRAMES.getAndSet(0);
    }
}
