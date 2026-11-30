package app.instastyle;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Map;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

/** 추출 라이브러리가 쓰는 HTTP. 안드로이드·PC(시험) 양쪽에서 같은 코드로 돈다. */
final class Net extends Downloader {
    static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";

    @Override
    public Response execute(Request req) throws IOException, ReCaptchaException {
        HttpURLConnection c = (HttpURLConnection) new URL(req.url()).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestMethod(req.httpMethod());
        c.setRequestProperty("User-Agent", UA);
        for (Map.Entry<String, List<String>> h : req.headers().entrySet())
            for (String v : h.getValue()) c.addRequestProperty(h.getKey(), v);
        byte[] data = req.dataToSend();
        if (data != null) {
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream o = c.getOutputStream()) { o.write(data); }
        }
        int code = c.getResponseCode();
        if (code == 429) throw new ReCaptchaException("너무 많이 요청해 잠시 막혔습니다", req.url());
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        String body = "";
        if (in != null) try (InputStream i = in) { body = new String(readAll(i), "UTF-8"); }
        Response r = new Response(code, c.getResponseMessage(), c.getHeaderFields(), body, c.getURL().toString());
        c.disconnect();
        return r;
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[32768];
        for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
