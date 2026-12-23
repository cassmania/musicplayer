package app.instastyle;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.playlist.PlaylistInfo;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

/** 검색·목록 펼치기·스트림 고르기·내려받기(안드로이드 기능은 쓰지 않는다 → PC에서 시험 가능). */
final class Core {
    private Core() {}

    static final Localization KO = new Localization("ko", "KR");
    private static volatile boolean ready;

    static synchronized void init() {
        if (ready) return;
        NewPipe.init(new Net(), KO, new ContentCountry("KR"));
        ready = true;
    }

    // ── 검색 ── 이어보기는 토큰으로(추출기·다음 쪽을 들고 있는다, 최근 20개까지)
    private static final Map<String, Object[]> PAGES = Collections.synchronizedMap(new java.util.LinkedHashMap<String, Object[]>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Object[]> e) { return size() > 20; }
    });
    private static int seq;

    static String search(String src, String query) throws Exception {
        init();
        StreamingService s = "sc".equals(src) ? ServiceList.SoundCloud : ServiceList.YouTube;
        List<String> f = new ArrayList<>();
        if ("ytm".equals(src)) f.add(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS);   // 비로그인이면 노래(songs) 필터는 0개 → 앨범·싱글을 펼쳐 받는다
        else if ("yt".equals(src)) f.add(YoutubeSearchQueryHandlerFactory.VIDEOS);
        else if ("ytpl".equals(src)) f.add(YoutubeSearchQueryHandlerFactory.PLAYLISTS);
        SearchExtractor ex = s.getSearchExtractor(query, f, "");
        ex.fetchPage();
        return page(src, ex, ex.getInitialPage());
    }

    static String more(String token) throws Exception {
        Object[] e = PAGES.remove(token);
        if (e == null) throw new IOException("검색이 오래돼 더 볼 수 없습니다. 다시 검색해 주세요");
        SearchExtractor ex = (SearchExtractor) e[0];
        return page((String) e[2], ex, ex.getPage((Page) e[1]));
    }

    private static String page(String src, SearchExtractor ex, InfoItemsPage<InfoItem> p) {
        JsonArray items = new JsonArray();
        for (InfoItem it : p.getItems()) {
            JsonObject o = item(it, src);
            if (o != null) items.add(o);
        }
        String next = null;
        if (p.hasNextPage()) {
            synchronized (Core.class) { next = "p" + (++seq); }
            PAGES.put(next, new Object[]{ex, p.getNextPage(), src});
        }
        JsonObject out = new JsonObject();
        out.put("items", items);
        out.put("next", next);
        return JsonWriter.string(out);
    }

    static JsonObject item(InfoItem it, String src) {
        JsonObject o = new JsonObject();
        o.put("url", it.getUrl());
        o.put("title", it.getName());
        o.put("thumb", thumb(it.getThumbnails()));
        o.put("src", src);
        if (it instanceof StreamInfoItem) {
            StreamInfoItem s = (StreamInfoItem) it;
            o.put("kind", "video");
            o.put("channel", s.getUploaderName());
            o.put("duration", s.getDuration());
            o.put("views", s.getViewCount());
            o.put("date", s.getTextualUploadDate());
        } else if (it instanceof PlaylistInfoItem) {
            PlaylistInfoItem pl = (PlaylistInfoItem) it;
            o.put("kind", "playlist");
            o.put("channel", pl.getUploaderName());
            o.put("count", pl.getStreamCount());
        } else return null;
        return o;
    }

    /** 폭 320 근처(목록용) 그림 주소 */
    static String thumb(List<Image> imgs) {
        Image best = null;
        for (Image i : imgs) {
            if (best == null) { best = i; continue; }
            int w = i.getWidth() > 0 ? i.getWidth() : 320, bw = best.getWidth() > 0 ? best.getWidth() : 320;
            if (Math.abs(w - 320) < Math.abs(bw - 320)) best = i;
        }
        return best == null ? "" : best.getUrl();
    }

    /** 표지용 가장 큰 그림(없으면 fallback) */
    static String largest(List<Image> imgs, String fallback) {
        Image best = null;
        for (Image i : imgs) if (best == null || i.getWidth() > best.getWidth()) best = i;
        return best == null ? fallback : best.getUrl();
    }

    /** 링크 하나 → 영상 목록(영상이면 1개, 재생목록이면 전부, 최대 500개) */
    static String resolve(String url) throws Exception {
        init();
        JsonArray items = new JsonArray();
        StreamingService s = NewPipe.getServiceByUrl(url);
        if (s.getLinkTypeByUrl(url) == StreamingService.LinkType.PLAYLIST) {
            PlaylistInfo pl = PlaylistInfo.getInfo(s, url);
            for (StreamInfoItem it : pl.getRelatedItems()) items.add(item(it, "yt"));
            Page next = pl.getNextPage();
            while (next != null && items.size() < 500) {
                InfoItemsPage<StreamInfoItem> p = PlaylistInfo.getMoreItems(s, url, next);
                for (StreamInfoItem it : p.getItems()) items.add(item(it, "yt"));
                next = p.hasNextPage() ? p.getNextPage() : null;
            }
        } else {
            StreamInfo info = StreamInfo.getInfo(s, url);
            JsonObject o = new JsonObject();
            o.put("url", info.getUrl());
            o.put("title", info.getName());
            o.put("channel", info.getUploaderName());
            o.put("duration", info.getDuration());
            o.put("views", info.getViewCount());
            o.put("thumb", thumb(info.getThumbnails()));
            o.put("kind", "video");
            items.add(o);
        }
        JsonObject out = new JsonObject();
        out.put("items", items);
        return JsonWriter.string(out);
    }

    // ── 스트림 고르기 ──
    static final class Pick {
        StreamInfo info;
        AudioStream audio;     // 음원(또는 영상의 소리)
        VideoStream video;     // 영상(소리 없는 것이면 audio 와 합친다)
        boolean muxed;         // video 에 소리가 이미 들어 있음
        boolean webm;          // 1080p 넘는 VP9 영상 + Opus 소리 → WebM 으로 합친다
    }

    static Pick pick(String url, String mode, int maxHeight) throws Exception {
        init();
        Pick p = new Pick();
        p.info = StreamInfo.getInfo(url);
        p.audio = bestAudio(p.info.getAudioStreams());
        if ("mp4".equals(mode)) {
            // 유튜브는 1080p 까지만 H.264(MP4)를 주고, 1440p·4K 는 VP9(WebM)·AV1 로만 준다.
            // 갤럭시 S22(스냅드래곤 8 1세대)는 AV1 을 하드웨어로 못 풀어 4K 가 끊긴다 → 1080p 넘으면 VP9 를 고른다.
            VideoStream avc = null, vp9 = null;
            for (VideoStream v : p.info.getVideoOnlyStreams()) {
                if (!v.isUrl() || v.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP || v.getHeight() > maxHeight) continue;
                String codec = v.getCodec() == null ? "" : v.getCodec();
                if (v.getFormat() == MediaFormat.MPEG_4 && codec.startsWith("avc1")) avc = better(avc, v);
                else if (v.getFormat() == MediaFormat.WEBM && (codec.startsWith("vp9") || codec.startsWith("vp09"))) vp9 = better(vp9, v);
            }
            AudioStream opus = bestOpus(p.info.getAudioStreams());
            if (vp9 != null && opus != null && (avc == null || vp9.getHeight() > avc.getHeight())) {
                p.video = vp9; p.audio = opus; p.webm = true;
            } else if (avc != null && p.audio != null && p.audio.getFormat() == MediaFormat.M4A) p.video = avc;
            else {   // 합쳐진 MP4(보통 360p)
                for (VideoStream v : p.info.getVideoStreams())
                    if (v.getFormat() == MediaFormat.MPEG_4 && v.isUrl() && (p.video == null || v.getHeight() > p.video.getHeight())) p.video = v;
                p.muxed = true;
            }
            if (p.video == null) throw new IOException("받을 수 있는 MP4 영상이 없습니다");
        } else if (p.audio == null) throw new IOException("받을 수 있는 소리가 없습니다");
        return p;
    }

    private static VideoStream better(VideoStream a, VideoStream b) {
        if (a == null || b.getHeight() > a.getHeight() || (b.getHeight() == a.getHeight() && b.getFps() > a.getFps())) return b;
        return a;
    }

    /** WebM 에 넣을 Opus 소리(가장 높은 비트레이트) */
    static AudioStream bestOpus(List<AudioStream> list) {
        AudioStream best = null;
        for (AudioStream a : list) {
            if (!a.isUrl() || a.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
            if (a.getFormat() != MediaFormat.WEBMA && a.getFormat() != MediaFormat.WEBMA_OPUS) continue;
            if (a.getAudioTrackType() != null && a.getAudioTrackType().name().equals("DUBBED")) continue;
            if (best == null || a.getAverageBitrate() > best.getAverageBitrate()) best = a;
        }
        return best;
    }

    /** M4A(AAC) > MP3 > 나머지, 같은 종류면 높은 비트레이트. 바로 받을 수 있는 것(진행형)을 먼저 */
    static AudioStream bestAudio(List<AudioStream> list) {
        AudioStream best = null;
        for (AudioStream a : list) {
            if (!a.isUrl()) continue;
            if (a.getAudioTrackType() != null && a.getAudioTrackType().name().equals("DUBBED")) continue;   // 더빙 말고 원래 소리
            if (best == null || score(a) > score(best)) best = a;
        }
        return best;
    }

    private static long score(AudioStream a) {
        long s = a.getDeliveryMethod() == DeliveryMethod.PROGRESSIVE_HTTP ? 1_000_000_000L : 0;
        s += a.getFormat() == MediaFormat.M4A ? 100_000_000L : a.getFormat() == MediaFormat.MP3 ? 50_000_000L : 0;
        return s + Math.max(a.getAverageBitrate(), a.getBitrate() / 1000);
    }

    // ── 내려받기 ──
    /** 서버가 받기 주소를 거절함(HTTP 403). 같은 주소로는 안 되고 주소를 새로 받아야 한다 */
    static final class Refused extends IOException {
        Refused() { super("서버가 받기를 거절했습니다(HTTP 403). 잠시 뒤 다시 해 주세요"); }
    }

    static IOException httpError(int code) {
        return code == 403 ? new Refused() : new IOException("받기 실패 HTTP " + code);
    }

    interface Attempt { void run(int n) throws Exception; }

    /** 거절당했을 때만 waits(밀리초)만큼 쉬고 처음부터 다시 한다. 다른 오류와 멈춤은 바로 넘긴다 */
    static void retryRefused(AtomicBoolean stop, long[] waits, Attempt a) throws Exception {
        for (int n = 0; ; n++) {
            try { a.run(n); return; }
            catch (Refused e) {
                if (n >= waits.length) throw e;
                for (long left = waits[n]; left > 0 && !stop.get(); left -= 200) Thread.sleep(Math.min(200, left));
                if (stop.get()) throw new IOException("멈춤");
            }
        }
    }

    interface Progress { void at(long done, long total); }

    static String uaFor(String url) {
        if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) return YoutubeParsingHelper.getVisionOsUserAgent(KO);
        return Net.UA;
    }

    /** 4MB 조각으로 나눠 4개 연결로 동시에 받는다(한 연결로 크게 받으면 유튜브가 속도를 낮춘다). HLS 면 조각을 이어 붙인다. */
    static void fetch(String url, DeliveryMethod how, File out, AtomicBoolean stop, Progress cb) throws IOException {
        if (how == DeliveryMethod.HLS) { fetchHls(url, out, stop, cb); return; }
        final long PIECE = 4L << 20;
        // 첫 조각으로 전체 크기를 알아낸다
        long total = -1;
        final java.io.ByteArrayOutputStream first = new java.io.ByteArrayOutputStream((int) PIECE);
        HttpURLConnection c = open(url);
        c.setRequestProperty("Range", "bytes=0-" + (PIECE - 1));
        int code = c.getResponseCode();
        if (code != 206 && code != 200) { c.disconnect(); throw httpError(code); }
        String cr = c.getHeaderField("Content-Range");
        if (code == 200) total = c.getContentLengthLong();
        else if (cr != null && cr.contains("/") && !cr.endsWith("*")) total = Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1));
        if (code == 200 || total < 0) {
            // 나눠 받기를 못 하는 서버: 한 번에 끝까지
            try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(out), 1 << 16); InputStream in = c.getInputStream()) {
                byte[] buf = new byte[65536];
                long done = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    if (stop.get()) throw new IOException("멈춤");
                    o.write(buf, 0, n);
                    done += n;
                    cb.at(done, total);
                }
                if (done == 0) throw new IOException("받은 내용이 없습니다");
            } finally { c.disconnect(); }
            return;
        }
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) { if (stop.get()) throw new IOException("멈춤"); first.write(buf, 0, n); }
        } finally { c.disconnect(); }
        final long size = total;
        final java.util.concurrent.atomic.AtomicLong done = new java.util.concurrent.atomic.AtomicLong(first.size());
        final java.util.concurrent.atomic.AtomicLong next = new java.util.concurrent.atomic.AtomicLong(first.size());
        final IOException[] err = new IOException[1];
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(out, "rw")) {
            raf.setLength(size);
            raf.write(first.toByteArray());
            cb.at(done.get(), size);
            int workers = (int) Math.min(4, Math.max(1, (size - first.size() + PIECE - 1) / PIECE));
            Thread[] ts = new Thread[workers];
            for (int w = 0; w < workers; w++) {
                ts[w] = new Thread(() -> {
                    byte[] buf = new byte[65536];
                    while (true) {
                        synchronized (err) { if (err[0] != null) return; }
                        long from = next.getAndAdd(PIECE);
                        if (from >= size) return;
                        long to = Math.min(size, from + PIECE) - 1;
                        IOException last = null;
                        for (int attempt = 0; attempt < 3; attempt++) {
                            long pos = from;
                            try {
                                if (stop.get()) throw new IOException("멈춤");
                                HttpURLConnection p = open(url);
                                p.setRequestProperty("Range", "bytes=" + from + "-" + to);
                                int pc = p.getResponseCode();
                                if (pc != 206) { p.disconnect(); throw httpError(pc); }
                                try (InputStream in = p.getInputStream()) {
                                    for (int n; (n = in.read(buf)) > 0 && pos <= to; ) {
                                        if (stop.get()) throw new IOException("멈춤");
                                        int k = (int) Math.min(n, to - pos + 1);
                                        synchronized (raf) { raf.seek(pos); raf.write(buf, 0, k); }
                                        pos += k;
                                        cb.at(done.addAndGet(k), size);
                                    }
                                } finally { p.disconnect(); }
                                if (pos <= to) throw new IOException("조각이 덜 왔습니다");
                                last = null;
                                break;
                            } catch (IOException e) {
                                done.addAndGet(-(pos - from));   // 다시 받으니 진행률에서 뺀다
                                last = e;
                                if (stop.get()) break;
                            }
                        }
                        if (last != null) { synchronized (err) { if (err[0] == null) err[0] = last; } return; }
                    }
                }, "dl-piece-" + w);
                ts[w].start();
            }
            for (Thread t : ts) {
                try { t.join(); } catch (InterruptedException e) { stop.set(true); throw new IOException("멈춤"); }
            }
        }
        if (stop.get()) throw new IOException("멈춤");
        if (err[0] != null) throw err[0];
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", uaFor(url));
        return c;
    }

    private static void fetchHls(String url, File out, AtomicBoolean stop, Progress cb) throws IOException {
        List<String> segs = new ArrayList<>();
        HttpURLConnection c = open(url);
        String text;
        try (InputStream in = c.getInputStream()) { text = new String(Net.readAll(in), "UTF-8"); }
        URL base = new URL(url);
        boolean master = text.contains("#EXT-X-STREAM-INF");
        for (String line : text.split("\n")) {
            line = line.trim();
            // fMP4 HLS(사운드클라우드 AAC 등)는 머리 조각(EXT-X-MAP)을 맨 앞에 붙여야 풀 수 있다
            if (line.startsWith("#EXT-X-MAP:")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("URI=\"([^\"]+)\"").matcher(line);
                if (m.find() && segs.isEmpty()) segs.add(new URL(base, m.group(1)).toString());
            } else if (!line.isEmpty() && !line.startsWith("#")) segs.add(new URL(base, line).toString());
        }
        // 여러 화질 목록이면 첫 목록으로 들어간다
        if (master && !segs.isEmpty()) { fetchHls(segs.get(0), out, stop, cb); return; }
        if (segs.isEmpty()) throw new IOException("HLS 조각이 없습니다");
        long done = 0;
        try (OutputStream o = new FileOutputStream(out)) {
            for (int i = 0; i < segs.size(); i++) {
                if (stop.get()) throw new IOException("멈춤");
                HttpURLConnection s = open(segs.get(i));
                try (InputStream in = s.getInputStream()) {
                    byte[] b = Net.readAll(in);
                    o.write(b);
                    done += b.length;
                }
                cb.at(i + 1, segs.size());   // 조각 수로 진행을 보인다
            }
        }
        if (done == 0) throw new IOException("받은 내용이 없습니다");
    }

    /** 파일 이름에 못 쓰는 글자를 바꾼다 */
    static String safeName(String s) {
        String t = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (t.length() > 120) t = t.substring(0, 120);
        return t.isEmpty() ? "audio" : t;
    }
}
