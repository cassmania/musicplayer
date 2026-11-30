package app.instastyle;

import android.content.Context;

/** 헤라가 쓰는 받기 입구. 나머지 클래스는 패키지 안에서만 보이게 둔다. */
public final class Dl {
    private Dl() {}

    public interface Listener { void on(String json); }

    /** src: yt(영상)·ytm(음원)·sc(사운드클라우드). 주소를 붙이면 그 영상(재생목록이면 전부)을 푼다. */
    public static String search(String src, String q) throws Exception {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\S*(youtu|soundcloud)\\S*", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(q);
        return m.find() ? Core.resolve(m.group()) : Core.search(src, q);
    }

    public static String more(String token) throws Exception { return Core.more(token); }
    public static void enqueue(Context c, String json) { Jobs.add(c, json); }
    public static void cancel(String id) { Jobs.cancel(id); }
    public static void setListener(Listener l) { Jobs.listener = l == null ? null : l::on; }
    public static int active() { return Jobs.ACTIVE.get(); }

    /** 저장 폴더(SAF 트리 주소). null 이면 공용 Download. */
    public static void setTree(Context c, String tree) {
        android.content.SharedPreferences.Editor e = c.getSharedPreferences(Store.PREF, 0).edit();
        if (tree == null) e.remove(Store.TREE); else e.putString(Store.TREE, tree);
        e.apply();
    }
    public static String label(Context c) { return Store.label(c); }
}
