package app.instastyle;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** 받는 동안만 앞쪽 서비스로 떠 있어 화면을 꺼도 끊기지 않게 한다. 다 받으면 스스로 내린다. */
public class DlService extends Service {
    private static final String CH = "dl";
    private static final int ID = 1;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, note());
            h.postDelayed(this, 1500);
        }
    };

    static void update(Context c) {
        Intent i = new Intent(c, DlService.class);
        try {
            if (Jobs.ACTIVE.get() > 0) c.startForegroundService(i);
            else c.stopService(i);
        } catch (RuntimeException e) { /* 앱이 뒤에 있을 때는 새로 띄울 수 없다 — 이미 떠 있으면 그대로 돈다 */ }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH, "받기 진행", NotificationManager.IMPORTANCE_LOW));
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        h.removeCallbacks(tick);
        h.postDelayed(tick, 1500);
        if (Jobs.ACTIVE.get() == 0) stopSelf();
        return START_NOT_STICKY;
    }

    private Notification note() {
        Intent li = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent pi = PendingIntent.getActivity(this, 0, li == null ? new Intent() : li.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("헤라 · 받는 중 " + Jobs.ACTIVE.get() + "개")
                .setContentText(Jobs.lastLine)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    @Override public void onDestroy() { h.removeCallbacks(tick); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
