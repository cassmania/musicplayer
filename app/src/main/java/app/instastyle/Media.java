package app.instastyle;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import de.sciss.jump3r.lowlevel.LameEncoder;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;

/** 안드로이드 기능으로 하는 변환: AAC·Opus → MP3(MediaCodec 으로 풀고 jump3r 로 묶음), 영상+소리 → MP4(MediaMuxer, 다시 인코딩 없음). */
final class Media {
    private Media() {}

    interface Progress { void at(float frac); }

    /** 소리 파일 → MP3. ID3(제목·가수·표지)를 앞에 붙인다. */
    static void toMp3(File src, File dst, int kbps, byte[] id3, AtomicBoolean stop, Progress cb) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(src.getPath());
        int track = -1;
        for (int i = 0; i < ex.getTrackCount(); i++)
            if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith("audio/")) { track = i; break; }
        if (track < 0) { ex.release(); throw new IOException("소리 트랙이 없습니다"); }
        ex.selectTrack(track);
        MediaFormat f = ex.getTrackFormat(track);
        long dur = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
        MediaCodec dec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
        dec.configure(f, null, null, 0);
        dec.start();
        int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        LameEncoder enc = null;
        long nat = 0;   // 네이티브(Rust LAME) 인코더 손잡이. 0 이면 jump3r
        boolean natTried = false;
        byte[] mp3 = null, pcm = new byte[0];
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inDone = false;
        try (OutputStream out = new java.io.BufferedOutputStream(new FileOutputStream(dst), 1 << 16)) {
            if (id3 != null) out.write(id3);
            while (true) {
                if (stop.get()) throw new IOException("멈춤");
                if (!inDone) {
                    int ii = dec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer b = dec.getInputBuffer(ii);
                        int n = ex.readSampleData(b, 0);
                        if (n < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true; }
                        else { dec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int oi = dec.dequeueOutputBuffer(info, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else if (oi >= 0) {
                    if (info.size > 0) {
                        if (!natTried) {
                            natTried = true;
                            if (Mp3Native.available) try { nat = Mp3Native.nOpen(rate, Math.min(ch, 2), kbps); } catch (Throwable t) { nat = 0; }
                        }
                        if (nat == 0 && enc == null) {
                            int outCh = Math.min(ch, 2);
                            enc = new LameEncoder(new javax.sound.sampled.AudioFormat(rate, 16, outCh, true, false), kbps,
                                    outCh == 1 ? LameEncoder.CHANNEL_MODE_MONO : LameEncoder.CHANNEL_MODE_JOINT_STEREO, LameEncoder.QUALITY_MIDDLE, false);
                            mp3 = new byte[enc.getMP3BufferSize()];
                        }
                        ByteBuffer b = dec.getOutputBuffer(oi);
                        b.position(info.offset).limit(info.offset + info.size);
                        if (pcm.length < info.size) pcm = new byte[info.size];
                        b.order(ByteOrder.LITTLE_ENDIAN).get(pcm, 0, info.size);
                        int len = ch > 2 ? firstTwo(pcm, info.size, ch) : info.size;
                        if (nat != 0) {
                            byte[] m = Mp3Native.nEncode(nat, pcm, len);
                            if (m == null) throw new IOException("MP3 변환 실패");
                            out.write(m);
                        } else {
                            int step = enc.getPCMBufferSize();
                            for (int o = 0; o < len; o += step) {
                                int n = enc.encodeBuffer(pcm, o, Math.min(step, len - o), mp3);
                                if (n > 0) out.write(mp3, 0, n);
                            }
                        }
                        if (dur > 0) cb.at(Math.min(1f, info.presentationTimeUs / (float) dur));
                    }
                    dec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            if (nat != 0) {
                byte[] m = Mp3Native.nFinish(nat);
                nat = 0;
                if (m != null) out.write(m);
            }
            if (enc != null) {
                int n = enc.encodeFinish(mp3);
                if (n > 0) out.write(mp3, 0, n);
                enc.close();
            }
        } finally {
            if (nat != 0) Mp3Native.nClose(nat);
            dec.stop();
            dec.release();
            ex.release();
        }
        if (!natTried) throw new IOException("소리를 풀지 못했습니다");   // 네이티브·jump3r 어느 쪽이든 한 번도 못 받았을 때만
    }

    /** 5.1 같은 여러 채널은 앞 두 채널만 남긴다(16비트). 남은 길이를 돌려준다 */
    private static int firstTwo(byte[] p, int size, int ch) {
        int frames = size / (2 * ch), o = 0;
        for (int i = 0; i < frames; i++) {
            int s = i * 2 * ch;
            p[o++] = p[s]; p[o++] = p[s + 1]; p[o++] = p[s + 2]; p[o++] = p[s + 3];
        }
        return o;
    }

    /** 소리 없는 영상 + 소리 → MP4(H.264+AAC) 또는 WebM(VP9+Opus). 다시 인코딩하지 않고 시간 순서대로 섞어 담는다. */
    static void mux(File video, File audio, File dst, boolean webm, AtomicBoolean stop, Progress cb) throws IOException {
        MediaExtractor vx = new MediaExtractor(), ax = new MediaExtractor();
        vx.setDataSource(video.getPath());
        ax.setDataSource(audio.getPath());
        MediaMuxer mx = new MediaMuxer(dst.getPath(), webm ? MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            int vt = pickTrack(vx, "video/"), at = pickTrack(ax, "audio/");
            MediaFormat vf = vx.getTrackFormat(vt);
            long dur = vf.containsKey(MediaFormat.KEY_DURATION) ? vf.getLong(MediaFormat.KEY_DURATION) : 0;
            int ov = mx.addTrack(vf), oa = mx.addTrack(ax.getTrackFormat(at));
            mx.start();
            ByteBuffer buf = ByteBuffer.allocate(8 << 20);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean vEnd = false, aEnd = false;
            while (!vEnd || !aEnd) {
                if (stop.get()) throw new IOException("멈춤");
                boolean useV = !vEnd && (aEnd || vx.getSampleTime() <= ax.getSampleTime());
                MediaExtractor x = useV ? vx : ax;
                int n = x.readSampleData(buf, 0);
                if (n < 0) { if (useV) vEnd = true; else aEnd = true; continue; }
                info.set(0, n, x.getSampleTime(), (x.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                mx.writeSampleData(useV ? ov : oa, buf, info);
                if (useV && dur > 0) cb.at(Math.min(1f, info.presentationTimeUs / (float) dur));
                x.advance();
            }
            mx.stop();
        } finally {
            mx.release();
            vx.release();
            ax.release();
        }
    }

    private static int pickTrack(MediaExtractor x, String prefix) throws IOException {
        for (int i = 0; i < x.getTrackCount(); i++)
            if (x.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith(prefix)) { x.selectTrack(i); return i; }
        throw new IOException(prefix + " 트랙이 없습니다");
    }

    // ── ID3v2.3 태그(제목·가수·표지) ──
    static byte[] id3(String title, String artist, byte[] jpeg) {
        try {
            ByteArrayOutputStream frames = new ByteArrayOutputStream();
            text(frames, "TIT2", title);
            text(frames, "TPE1", artist);
            if (jpeg != null) {
                ByteArrayOutputStream d = new ByteArrayOutputStream();
                d.write(0);
                d.write("image/jpeg".getBytes("ISO-8859-1"));
                d.write(0);
                d.write(3);   // 앞 표지
                d.write(0);   // 설명 없음
                d.write(jpeg);
                frame(frames, "APIC", d.toByteArray());
            }
            byte[] body = frames.toByteArray();
            ByteArrayOutputStream t = new ByteArrayOutputStream();
            t.write(new byte[]{'I', 'D', '3', 3, 0, 0});
            int s = body.length;   // 크기는 7비트씩(synchsafe)
            t.write(new byte[]{(byte) ((s >> 21) & 0x7f), (byte) ((s >> 14) & 0x7f), (byte) ((s >> 7) & 0x7f), (byte) (s & 0x7f)});
            t.write(body);
            return t.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    private static void text(ByteArrayOutputStream o, String id, String s) throws IOException {
        if (s == null || s.isEmpty()) return;
        ByteArrayOutputStream d = new ByteArrayOutputStream();
        d.write(1);                          // UTF-16(BOM 포함)
        d.write(s.getBytes("UTF-16"));       // 자바의 UTF-16 은 BOM 을 붙인다
        d.write(0); d.write(0);
        frame(o, id, d.toByteArray());
    }

    private static void frame(ByteArrayOutputStream o, String id, byte[] data) throws IOException {
        o.write(id.getBytes("ISO-8859-1"));
        int s = data.length;
        o.write(new byte[]{(byte) (s >> 24), (byte) (s >> 16), (byte) (s >> 8), (byte) s, 0, 0});
        o.write(data);
    }

    /** 표지 그림: 받아서 폭 640 이하 JPEG 로 */
    static byte[] cover(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            byte[] raw;
            try (InputStream in = c.getInputStream()) { raw = Net.readAll(in); }
            Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (b == null) return null;
            if (b.getWidth() > 640) {
                Bitmap s = Bitmap.createScaledBitmap(b, 640, Math.round(b.getHeight() * 640f / b.getWidth()), true);
                b.recycle();
                b = s;
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 88, o);
            b.recycle();
            return o.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }
}
