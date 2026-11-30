package javax.sound.sampled;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** 안드로이드에는 javax.sound 가 없다. MP3 인코더(jump3r LameEncoder)가 쓰는 부분만 같은 모양으로 둔다. */
public class AudioFormat {
    public static class Encoding {
        public static final Encoding PCM_SIGNED = new Encoding("PCM_SIGNED");
        private final String name;
        public Encoding(String name) { this.name = name; }
        @Override public String toString() { return name; }
        @Override public boolean equals(Object o) { return o instanceof Encoding && ((Encoding) o).name.equals(name); }
        @Override public int hashCode() { return name.hashCode(); }
    }

    private final Encoding encoding;
    private final float sampleRate, frameRate;
    private final int bits, channels, frameSize;
    private final boolean bigEndian;
    private final Map<String, Object> props;

    public AudioFormat(Encoding e, float sampleRate, int bits, int channels, int frameSize, float frameRate, boolean bigEndian) {
        this(e, sampleRate, bits, channels, frameSize, frameRate, bigEndian, null);
    }

    public AudioFormat(Encoding e, float sampleRate, int bits, int channels, int frameSize, float frameRate, boolean bigEndian, Map<String, Object> p) {
        encoding = e; this.sampleRate = sampleRate; this.bits = bits; this.channels = channels;
        this.frameSize = frameSize; this.frameRate = frameRate; this.bigEndian = bigEndian;
        props = p == null ? new HashMap<String, Object>() : new HashMap<>(p);
    }

    public AudioFormat(float sampleRate, int bits, int channels, boolean signed, boolean bigEndian) {
        this(signed ? Encoding.PCM_SIGNED : new Encoding("PCM_UNSIGNED"), sampleRate, bits, channels, channels * bits / 8, sampleRate, bigEndian);
    }

    public Encoding getEncoding() { return encoding; }
    public float getSampleRate() { return sampleRate; }
    public int getSampleSizeInBits() { return bits; }
    public int getChannels() { return channels; }
    public int getFrameSize() { return frameSize; }
    public float getFrameRate() { return frameRate; }
    public boolean isBigEndian() { return bigEndian; }
    public Map<String, Object> properties() { return Collections.unmodifiableMap(props); }
    public Object getProperty(String k) { return props.get(k); }
}
