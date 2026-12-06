package app.instastyle;

/** Rust(sonata_core) 의 네이티브 LAME MP3 인코더. 못 불러오면 available=false 로 자바 jump3r 를 쓴다. */
final class Mp3Native {
    static final boolean available;
    static {
        boolean ok;
        try { System.loadLibrary("sonata_core"); ok = true; } catch (Throwable t) { ok = false; }
        available = ok;
    }
    private Mp3Native() {}
    static native long nOpen(int rate, int ch, int kbps);
    static native byte[] nEncode(long h, byte[] pcm, int len);
    static native byte[] nFinish(long h);
    static native void nClose(long h);
}
