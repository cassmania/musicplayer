package app.instastyle;

import android.content.Context;
import android.net.Uri;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonWriter;
import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.schabi.newpipe.extractor.MediaFormat;

/** 받기 대기열. 한 번에 2개씩. 상태는 화면(localStorage)이 들고 있고, 여기서는 진행만 알린다. */
final class Jobs {
    private Jobs() {}

    interface Listener { void on(String json); }
    static volatile Listener listener;
    static final AtomicInteger ACTIVE = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Map<String, AtomicBoolean> STOP = new ConcurrentHashMap<>();
    static volatile String lastLine = "";

    static void add(Context c, String json) {
        final Context app = c.getApplicationContext();
        final JsonObject j;
        try { j = JsonParser.object().from(json); } catch (Exception e) { return; }
        final String id = j.getString("id", "");
        if (id.isEmpty() || STOP.containsKey(id)) return;
        final AtomicBoolean stop = new AtomicBoolean();
        STOP.put(id, stop);
        ACTIVE.incrementAndGet();
        DlService.update(app);
        emit(id, "wait", "기다리는 중", 0, null, null);
        POOL.submit(new Runnable() { @Override public void run() { work(app, j, id, stop); } });
    }

    static void cancel(String id) {
        AtomicBoolean s = STOP.get(id);
        if (s != null) s.set(true);
    }

    private static void work(Context app, JsonObject j, String id, AtomicBoolean stop) {
        File dir = new File(app.getCacheDir(), "jobs/" + id);
        try {
            Core.retryRefused(stop, RETRY_WAITS, n -> {
                if (n > 0) {
                    android.util.Log.i("Dl", "403 재시도 " + n + " " + id);
                    emit(id, "run", "거절당해 새 주소로 다시 시도 " + n + "/" + RETRY_WAITS.length, 0, null, null);
                }
                // 시도마다 폴더를 따로 쓴다: 앞 시도의 소리 받기 스레드가 아직 쓰고 있을 수 있다
                run(app, j, id, stop, new File(dir, String.valueOf(n)));
            });
        } catch (Throwable e) {
            if (stop.get()) emit(id, "stop", "멈춤", 0, null, null);
            else { android.util.Log.w("Dl", "받기 실패 " + j.getString("url", ""), e); emit(id, "error", msg(e), 0, null, null); }
        } finally {
            del(dir);
            STOP.remove(id);
            ACTIVE.decrementAndGet();
            DlService.update(app);
        }
    }

    private static final long[] RETRY_WAITS = {1000, 4000, 10000};

    private static void run(Context app, JsonObject j, String id, AtomicBoolean stop, File dir) throws Exception {
        dir.mkdirs();
        if (stop.get()) throw new java.io.IOException("멈춤");
        final String mode = j.getString("mode", "mp3");
        emit(id, "run", "정보 읽는 중", 0, null, null);
        Core.Pick p = Core.pick(j.getString("url", ""), mode, j.getInt("q", 1080));
        String title = p.info.getName(), artist = p.info.getUploaderName();
        if (artist != null && artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8);
        String name = Core.safeName(title);
        Uri u;
        String mime = "mp3".equals(mode) ? "audio/mpeg" : "audio/*";
        if ("mp4".equals(mode)) {
            String ext = p.webm ? "webm" : "mp4";
            File v = new File(dir, "v." + ext);
            final float vs = p.muxed ? 1f : 0.9f;
            // 영상과 소리를 동시에 받는다(따로 받으면 시간이 두 배)
            final File a = new File(dir, p.webm ? "a.webm" : "a.m4a");
            final java.io.IOException[] aErr = new java.io.IOException[1];
            Thread at = null;
            if (!p.muxed) {
                final Core.Pick pp = p;
                at = new Thread(() -> {
                    try { Core.fetch(pp.audio.getContent(), pp.audio.getDeliveryMethod(), a, stop, (d, t) -> {}); }
                    catch (java.io.IOException e) { aErr[0] = e; }
                }, "dl-audio");
                at.start();
            }
            fetch(id, p.video.getContent(), p.video, v, stop, 0, vs, "영상 받는 중");
            File out = v;
            if (!p.muxed) {
                emit(id, "run", "소리 받는 중", vs, null, null);
                try { at.join(); } catch (InterruptedException e) { throw new java.io.IOException("멈춤"); }
                if (aErr[0] != null) throw aErr[0];
                out = new File(dir, "out." + ext);
                Media.mux(v, a, out, p.webm, stop, f -> emit(id, "run", "합치는 중", 0.9f + f * 0.1f, null, null));
            }
            u = Store.save(app, out, name + "." + ext, "video/" + ext, true, title, artist);
            mime = "video/" + ext;
        } else {
            MediaFormat fmt = p.audio.getFormat();
            File a = new File(dir, "a." + (fmt == null ? "bin" : fmt.suffix));
            boolean mp3 = "mp3".equals(mode);
            fetch(id, p.audio.getContent(), p.audio, a, stop, 0, mp3 ? 0.4f : 1f, "받는 중");
            if (mp3) {
                emit(id, "run", "MP3로 바꾸는 중", 0.4f, null, null);
                byte[] tag = Media.id3(title, artist, Media.cover(Core.largest(p.info.getThumbnails(), j.getString("thumb", ""))));
                File out = new File(dir, "out.mp3");
                if (fmt == MediaFormat.MP3) {   // 사운드클라우드 등 원래 MP3 → 태그만 붙인다
                    try (java.io.OutputStream o = new java.io.FileOutputStream(out); java.io.InputStream in = new java.io.FileInputStream(a)) {
                        if (tag != null) o.write(tag);
                        byte[] buf = new byte[65536];
                        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
                    }
                } else {
                    int kbps = j.getInt("q", 320);
                    Media.toMp3(a, out, kbps, tag, stop, f -> emit(id, "run", "MP3로 바꾸는 중", 0.4f + f * 0.6f, null, null));
                }
                u = Store.save(app, out, name + ".mp3", "audio/mpeg", false, title, artist);
            } else {
                String suffix = fmt == null ? "m4a" : fmt.suffix;
                u = Store.save(app, a, name + "." + suffix, fmt == null ? "audio/mp4" : fmt.mimeType, false, title, artist);
            }
        }
        emit(id, "done", p.video != null ? "완료 · " + p.video.getResolution() : "완료", 1, u.toString(), mime);
    }

    private static void fetch(String id, String url, org.schabi.newpipe.extractor.stream.Stream s, File f, AtomicBoolean stop,
                              float from, float to, String what) throws java.io.IOException {
        Core.fetch(url, s.getDeliveryMethod(), f, stop, (done, total) -> {
            if (total > 0) emit(id, "run", what, from + (to - from) * done / (float) total, null, null);
        });
    }

    static String msg(Throwable e) {
        String m = e.getMessage();
        String n = e.getClass().getSimpleName();
        if (n.contains("AgeRestricted")) return "나이 제한 영상이라 받을 수 없습니다";
        if (n.contains("GeoRestricted")) return "이 나라에서 볼 수 없는 영상입니다";
        if (n.contains("Private")) return "비공개 영상입니다";
        if (n.contains("ReCaptcha")) return "유튜브가 잠시 막았습니다. 잠시 뒤 다시 해 주세요";
        if (e instanceof java.net.UnknownHostException) return "인터넷에 연결돼 있지 않습니다";
        return m == null || m.isEmpty() ? n : m.length() > 160 ? m.substring(0, 160) : m;
    }

    private static final Map<String, long[]> LAST = new ConcurrentHashMap<>();

    /** 화면에 알린다. 진행은 1% 넘게 바뀌었거나 0.3초 지났을 때만 */
    static void emit(String id, String st, String msg, float p, String uri, String mime) {
        long now = System.currentTimeMillis();
        long[] l = LAST.get(id);
        int pc = Math.round(p * 100);
        if ("run".equals(st) && l != null && l[0] == pc && now - l[1] < 300) return;
        LAST.put(id, new long[]{pc, now});
        if (!"run".equals(st) && !"wait".equals(st)) LAST.remove(id);
        JsonObject o = new JsonObject();
        o.put("id", id); o.put("st", st); o.put("msg", msg); o.put("p", p);
        if (uri != null) { o.put("uri", uri); o.put("mime", mime); }
        lastLine = msg + ("run".equals(st) ? " " + pc + "%" : "");
        Listener li = listener;
        if (li != null) li.on(JsonWriter.string(o));
    }

    private static void del(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) del(x);
        f.delete();
    }
}
