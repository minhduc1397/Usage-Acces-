package com.minhduc.giochoi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Dịch vụ chạy nền (có thông báo cố định). Khi màn hình bật, cứ 2 giây hỏi
 * UsageStatsManager xem app nào đang ở trên cùng; nếu là app bị giới hạn thì cộng giờ.
 * Hết giờ thì mở LockActivity. Khi màn hình tắt chỉ ghi nhịp tim mỗi phút.
 */
public class LimitService extends Service {
    private static final String CHANNEL = "theo_doi";
    private static final int NOTIF_ID = 1;
    private static final long TICK_ON_MS = 2_000;
    private static final long TICK_OFF_MS = 60_000;
    private static final long SAVE_EVERY_MS = 15_000;
    private static final long GAP_LOG_MS = 3 * 60_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private UsageStatsManager usm;

    private boolean screenOn = true;
    private String foreground;      // gói đang ở trên cùng (theo sự kiện gần nhất)
    private long lastQuery;         // mốc thời gian đã đọc sự kiện tới
    private long lastTick;
    private long lastSave;
    private long lastLockLaunch;
    private String day;
    private long usedMs;
    private int lastShownMinute = -1;

    static final String ACTION_RESET = "com.minhduc.giochoi.RESET_TODAY";

    static void start(Context c) {
        start(c, null);
    }

    static void start(Context c, String action) {
        Intent i = new Intent(c, LimitService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            if (on == screenOn) return;
            tick(); // chốt phần thời gian trước khi đổi trạng thái
            screenOn = on;
            if (!on) foreground = null;
            lastTick = System.currentTimeMillis();
            reschedule();
        }
    };

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            tick();
            reschedule();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        store = new Store(this);
        usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        createChannel();
        goForeground("Đang khởi động…");

        long now = System.currentTimeMillis();
        long hb = store.heartbeat();
        if (hb > 0 && now - hb > GAP_LOG_MS) {
            store.addLog("Không theo dõi được từ " + Store.fmtTime(hb)
                    + " đến " + Store.fmtTime(now) + " (app bị tắt hoặc máy tắt)");
        }
        store.setHeartbeat(now);

        Diag.serviceStartedAt = now;
        day = Store.today();
        usedMs = store.usedMs(day);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm.isInteractive();
        lastQuery = now - 60_000;
        lastTick = now;
        lastSave = now;

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenReceiver, f);
        handler.post(loop);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_RESET.equals(intent.getAction())) {
            // Phụ huynh bấm "Đặt lại hôm nay" (dùng khi thử).
            day = Store.today();
            usedMs = 0;
            store.resetDay(day);
            lastShownMinute = -1;
            updateNotification();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(loop);
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) { }
        save(System.currentTimeMillis());
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void reschedule() {
        handler.removeCallbacks(loop);
        handler.postDelayed(loop, screenOn ? TICK_ON_MS : TICK_OFF_MS);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        String target = store.targetPkg();

        String d = Store.today();
        if (!d.equals(day)) {            // sang ngày mới: bắt đầu đếm lại
            save(lastTick);
            day = d;
            usedMs = store.usedMs(day);
        }

        if (screenOn) {
            readEvents(now);
            Diag.ticks++;
            Diag.lastForeground = foreground;
            long gap = now - lastTick;
            if (gap > Diag.maxGapMs) Diag.maxGapMs = gap;
            if (target != null && target.equals(foreground)) {
                long delta = now - lastTick;
                Diag.targetTicks++;
                if (delta >= 10_000) { Diag.droppedTicks++; Diag.droppedMs += delta; }
                if (delta > 0 && delta < 10_000) usedMs += delta; // bỏ qua khoảng ngắt dài
                if (usedMs >= store.allowedMs(day) && now - lastLockLaunch > 1_500) {
                    lastLockLaunch = now;
                    save(now);
                    Intent i = new Intent(this, LockActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    try { startActivity(i); } catch (Exception ignored) { }
                }
            }
        }
        lastTick = now;
        if (now - lastSave >= SAVE_EVERY_MS || !screenOn) save(now);
        updateNotification();
    }

    private void readEvents(long now) {
        if (usm == null) return;
        UsageEvents ev = usm.queryEvents(lastQuery, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            int t = e.getEventType();
            Diag.eventsSeen++;
            if (e.getPackageName().equals(store.targetPkg())) {
                Diag.targetEventsSeen++;
                Diag.lastTargetEventLagMs = now - e.getTimeStamp();
            }
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                foreground = e.getPackageName();
            } else if (t == UsageEvents.Event.ACTIVITY_PAUSED
                    && e.getPackageName().equals(foreground)) {
                foreground = null;
            }
        }
        lastQuery = now;
    }

    private void save(long now) {
        store.setUsedMs(day, usedMs);
        store.setHeartbeat(now);
        lastSave = now;
    }

    // --- Thông báo cố định ---

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Theo dõi giờ chơi",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    private Notification build(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Giờ Chơi đang theo dõi")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    private void goForeground(String text) {
        Notification n = build(text);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void updateNotification() {
        int minute = (int) (usedMs / 60_000);
        int allowed = (int) (store.allowedMs(day) / 60_000);
        int key = minute * 10_000 + allowed;
        if (key == lastShownMinute) return;
        lastShownMinute = key;
        String label = store.targetLabel() == null ? "Chưa chọn app" : store.targetLabel();
        getSystemService(NotificationManager.class)
                .notify(NOTIF_ID, build(label + ": " + minute + "/" + allowed + " phút hôm nay"));
    }
}
