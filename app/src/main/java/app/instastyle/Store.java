package app.instastyle;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import org.json.JSONObject;

/** 받은 파일 저장·관리. 기본은 공용 Download 폴더(권한 필요 없음), 사용자가 폴더를 고르면 그 폴더(SAF 트리 권한)에. */
final class Store {
    private Store() {}

    static final String PREF = "store", TREE = "tree";
    private static final String VOL = MediaStore.VOLUME_EXTERNAL_PRIMARY;

    static String tree(Context c) {
        return c.getSharedPreferences(PREF, 0).getString(TREE, null);
    }

    /** 화면에 보일 폴더 이름: 기본이면 "Download", 고른 폴더면 "Music/아무개" 같은 경로 */
    static String label(Context c) {
        String t = tree(c);
        return t == null ? "Download" : treeLabel(Uri.parse(t));
    }

    private static String treeLabel(Uri tree) {
        return idPath(DocumentsContract.getTreeDocumentId(tree), false);
    }

    /** 문서 ID("primary:Music/곡.mp3") → "Music/곡.mp3"(parent면 "Music") */
    private static String idPath(String id, boolean parent) {
        int k = id.indexOf(':');
        String path = k >= 0 ? id.substring(k + 1) : id;
        if (parent) { int s = path.lastIndexOf('/'); path = s >= 0 ? path.substring(0, s) : ""; }
        String vol = k >= 0 ? id.substring(0, k) : "";
        return (vol.equals("primary") || vol.isEmpty() ? "" : "SD카드 ") + (path.isEmpty() ? "내장 저장소" : path);
    }

    static Uri save(Context c, File f, String name, String mime, boolean video, String title, String artist) throws IOException {
        String t = tree(c);
        Uri u = create(c, t != null ? t : "Download", name, mime);
        try (InputStream in = new FileInputStream(f)) { fill(c.getContentResolver(), in, u); }
        return u;
    }

    /** 새 파일 자리. dest = "Download" | "Music" | "Movies"(공용 폴더) 또는 고른 폴더(content://…tree) */
    private static Uri create(Context c, String dest, String name, String mime) throws IOException {
        ContentResolver cr = c.getContentResolver();
        Uri u;
        if (dest.startsWith("content:")) {
            Uri tree = Uri.parse(dest);
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            try {
                u = DocumentsContract.createDocument(cr, parent, mime, name);
            } catch (Exception e) {
                throw new IOException("고른 폴더에 쓸 수 없습니다. 폴더를 다시 골라 주세요");
            }
            if (u == null) throw new IOException("고른 폴더에 파일을 만들지 못했습니다");
            return u;
        }
        Uri col = dest.equals("Music") ? MediaStore.Audio.Media.getContentUri(VOL)
                : dest.equals("Movies") ? MediaStore.Video.Media.getContentUri(VOL)
                : MediaStore.Downloads.getContentUri(VOL);
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, dest);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        u = cr.insert(col, v);
        if (u == null) throw new IOException("저장 자리를 만들지 못했습니다");
        return u;
    }

    /** 내용을 쓰고(실패하면 만든 자리를 지움) 공용 폴더면 다 썼다고 표시 */
    private static void fill(ContentResolver cr, InputStream in, Uri u) throws IOException {
        try (OutputStream o = cr.openOutputStream(u)) {
            if (o == null) throw new IOException("저장 파일을 열지 못했습니다");
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        } catch (IOException e) {
            try { cr.delete(u, null, null); } catch (Exception ignore) { /* 지우지 못해도 원래 오류를 알린다 */ }
            throw e;
        }
        if (MediaStore.AUTHORITY.equals(u.getAuthority())) {
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(u, done, null, null);
        }
    }

    // ── 받은 파일 관리(열기 시트의 이름 바꾸기·복사·이동·삭제) ──

    /** {"uri","name","dir","size"}, 파일이 없으면 {"gone":true} */
    static String info(Context c, Uri u) throws Exception {
        JSONObject o = new JSONObject().put("uri", u.toString());
        boolean media = MediaStore.AUTHORITY.equals(u.getAuthority());
        String[] cols = media ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, MediaStore.MediaColumns.RELATIVE_PATH}
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        try (Cursor k = c.getContentResolver().query(u, cols, null, null, null)) {
            if (k == null || !k.moveToFirst()) return o.put("gone", true).toString();
            o.put("name", k.getString(0)).put("size", k.getLong(1));
            String dir = media ? k.getString(2) : idPath(DocumentsContract.getDocumentId(u), true);
            o.put("dir", dir == null ? "" : dir.replaceAll("/+$", ""));
        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            return o.put("gone", true).toString();   // 다른 앱에서 지웠거나 폴더 권한이 풀림
        }
        return o.toString();
    }

    static Uri copy(Context c, Uri src, String dest, String name, String mime) throws IOException {
        ContentResolver cr = c.getContentResolver();
        Uri u = create(c, dest, name, mime);
        try (InputStream in = cr.openInputStream(src)) {
            if (in == null) throw new IOException("원래 파일을 열지 못했습니다");
            fill(cr, in, u);
        } catch (IOException e) {
            try { cr.delete(u, null, null); } catch (Exception ignore) { }
            throw e;
        }
        return u;
    }

    static Uri rename(Context c, Uri u, String name) throws IOException {
        ContentResolver cr = c.getContentResolver();
        if (DocumentsContract.isDocumentUri(c, u)) {
            Uri n = DocumentsContract.renameDocument(cr, u, name);
            if (n == null) throw new IOException("이름을 바꾸지 못했습니다");
            return n;
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        if (cr.update(u, v, null, null) == 0) throw new IOException("이름을 바꾸지 못했습니다(파일이 없을 수 있습니다)");
        return u;
    }

    /** 이미 없는 파일이면 그냥 넘어간다 */
    static void delete(Context c, Uri u) throws IOException {
        ContentResolver cr = c.getContentResolver();
        if (DocumentsContract.isDocumentUri(c, u)) {
            try { DocumentsContract.deleteDocument(cr, u); } catch (java.io.FileNotFoundException gone) { /* 이미 없음 */ }
            return;
        }
        cr.delete(u, null, null);
    }
}
