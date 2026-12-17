package com.minhduc.giochoi;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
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

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Dịch vụ chạy nền (có thông báo cố định).
 *
 * Thời gian dùng được tính từ sự kiện của hệ thống (UsageCalc), nên dù ColorOS cho app
 * "ngủ" khi đang chơi game thì lúc tỉnh vẫn tính đủ. Để tỉnh dậy kịp khoá màn hình,
 * ngoài vòng kiểm tra 5 giây còn đặt báo thức hệ thống ~20 giây một lần khi màn hình bật.
 */
public class LimitService extends Service {
    static final String ACTION_RESET = "com.minhduc.giochoi.RESET_TODAY";
    static final String ACTION_ALARM = "com.minhduc.giochoi.ALARM_TICK";

    private static final String CHANNEL = "theo_doi";
    private static final int NOTIF_ID = 1;
    private static final long TICK_ON_MS = 5_000;
    private static final long TICK_OFF_MS = 60_000;
    private static final long ALARM_MS = 20_000;
    private static final long GAP_LOG_MS = 3 * 60_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private UsageStatsManager usm;
    private AlarmManager alarms;

    private boolean screenOn = true;
    private UsageCalc calc;
    private long lastTick;
    private long lastLockLaunch;
    private long lastShownKey = -1;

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
            screenOn = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            store.trace(screenOn ? "màn hình BẬT" : "màn hình TẮT");
            tick();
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
        alarms = getSystemService(AlarmManager.class);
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
        store.trace("dịch vụ khởi động");

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm.isInteractive();
        lastTick = now;

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenReceiver, f);
        handler.post(loop);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (ACTION_ALARM.equals(a)) {
            Diag.alarmWakes++;
            Diag.lastAlarmWake = System.currentTimeMillis();
            store.trace("báo thức đánh thức");
            tick();
            reschedule();
        } else if (ACTION_RESET.equals(a)) {
            // Phụ huynh bấm "Đặt lại hôm nay" (dùng khi thử): tính lại từ bây giờ.
            store.trace("phụ huynh bấm ĐẶT LẠI");
            store.setResetAt(Store.today(), System.currentTimeMillis());
            store.resetDay(Store.today());
            calc = null;
            lastShownKey = -1;
            tick();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(loop);
        cancelAlarm();
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) { }
        store.setHeartbeat(System.currentTimeMillis());
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void reschedule() {
        handler.removeCallbacks(loop);
        handler.postDelayed(loop, screenOn ? TICK_ON_MS : TICK_OFF_MS);
        if (screenOn && store.targetPkg() != null) scheduleAlarm();
        else cancelAlarm();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        long gap = now - lastTick;
        if (screenOn && gap > Diag.maxGapMs) Diag.maxGapMs = gap;
        if (screenOn && gap > 15_000) store.trace("tỉnh lại sau " + gap / 1000 + " giây");
        lastTick = now;
        Diag.ticks++;
        store.setHeartbeat(now);

        String target = store.targetPkg();
        if (target == null || usm == null) return;

        String day = Store.today();
        long dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        // "Đặt lại hôm nay" chỉ tính từ lúc bấm đặt lại.
        long from = Math.max(dayStart, store.resetAt(day));
        if (calc == null || !calc.pkg().equals(target) || calc.dayStart() != from) {
            calc = new UsageCalc(target, from);
        }
        calc.update(usm, now);
        store.setUsedMs(day, calc.usedMs);
        Diag.lastForeground = calc.inForeground ? target : "-";

        if (calc.inForeground && calc.usedMs >= store.allowedMs(day)
                && now - lastLockLaunch > 1_500) {
            lastLockLaunch = now;
            Diag.lockLaunches++;
            store.trace("RA LỆNH KHOÁ: đã dùng " + calc.usedMs / 1000 + "s / cho phép "
                    + store.allowedMs(day) / 1000 + "s");
            Intent i = new Intent(this, LockActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            try { startActivity(i); } catch (Exception ex) { store.trace("lỗi mở khoá: " + ex); }
        }
        updateNotification(day);
    }

    // --- Báo thức đánh thức app khi ColorOS cho nó ngủ ---

    private PendingIntent alarmIntent() {
        Intent i = new Intent(this, LimitService.class).setAction(ACTION_ALARM);
        return Build.VERSION.SDK_INT >= 26
                ? PendingIntent.getForegroundService(this, 1, i,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)
                : PendingIntent.getService(this, 1, i,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void scheduleAlarm() {
        long at = System.currentTimeMillis() + ALARM_MS;
        PendingIntent pi = alarmIntent();
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private void cancelAlarm() {
        alarms.cancel(alarmIntent());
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

    private void updateNotification(String day) {
        long minute = calc == null ? 0 : calc.usedMs / 60_000;
        long allowed = store.allowedMs(day) / 60_000;
        long key = minute * 100_000 + allowed;
        if (key == lastShownKey) return;
        lastShownKey = key;
        String label = store.targetLabel() == null ? "Chưa chọn app" : store.targetLabel();
        getSystemService(NotificationManager.class)
                .notify(NOTIF_ID, build(label + ": " + minute + "/" + allowed + " phút hôm nay"));
    }
}
