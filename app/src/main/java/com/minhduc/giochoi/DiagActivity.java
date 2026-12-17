package com.minhduc.giochoi;

import android.app.Activity;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Màn chẩn đoán: so cách app đếm với số liệu của hệ thống, để tìm vì sao không đếm giờ. */
public class DiagActivity extends Activity {
    private TextView out;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.WHITE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        root.setPadding(p, p, p, p);
        scroll.addView(root);

        root.addView(Ui.text(this, "Chẩn đoán đếm giờ", 22, Ui.TEXT, true));
        root.addView(Ui.text(this,
                "Mở app bị giới hạn khoảng 2–3 phút, quay lại đây, bấm Làm mới rồi Sao chép và gửi cho người làm app.",
                14, Ui.MUTED, false));

        Button refresh = Ui.button(this, "Làm mới", true);
        refresh.setOnClickListener(v -> render());
        root.addView(refresh);
        Button copy = Ui.button(this, "Sao chép kết quả", false);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            cm.setPrimaryClip(ClipData.newPlainText("chan doan", out.getText()));
            Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show();
        });
        root.addView(copy);

        out = Ui.text(this, "", 13, Ui.TEXT, false);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextIsSelectable(true);
        out.setPadding(0, Ui.dp(this, 16), 0, 0);
        root.addView(out);
        setContentView(scroll);
        render();
    }

    private void render() {
        Store store = new Store(this);
        String pkg = store.targetPkg();
        long now = System.currentTimeMillis();
        long dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm:ss", Locale.US);
        StringBuilder s = new StringBuilder();

        s.append("Giờ Chơi ").append(appVersion()).append(" | Android ")
                .append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append(") | ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append('\n');
        s.append("Lúc: ").append(hm.format(new Date(now))).append('\n');
        s.append("App giới hạn: ").append(store.targetLabel()).append(" (").append(pkg).append(")\n");
        PowerManager pm = getSystemService(PowerManager.class);
        s.append("Bỏ tối ưu pin: ").append(pm.isIgnoringBatteryOptimizations(getPackageName()))
                .append('\n');

        s.append("\n[A] App đếm được hôm nay: ")
                .append(store.usedMs(Store.today()) / 1000).append(" giây\n");

        if (pkg != null) {
            UsageStatsManager usm = getSystemService(UsageStatsManager.class);
            Map<String, UsageStats> agg = usm.queryAndAggregateUsageStats(dayStart, now);
            UsageStats us = agg.get(pkg);
            s.append("[B] Hệ thống ghi nhận hôm nay: ")
                    .append(us == null ? "không có" : (us.getTotalTimeInForeground() / 1000) + " giây")
                    .append('\n');

            // Tự cộng từ sự kiện của hệ thống: mở (RESUMED) đến khi rời (PAUSED/STOPPED).
            UsageEvents ev = usm.queryEvents(dayStart, now);
            UsageEvents.Event e = new UsageEvents.Event();
            TreeMap<Integer, Integer> typeCount = new TreeMap<>();
            ArrayDeque<String> last = new ArrayDeque<>();
            long openAt = -1, sum = 0;
            int total = 0;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                total++;
                if (!pkg.equals(e.getPackageName())) continue;
                int t = e.getEventType();
                Integer c = typeCount.get(t);
                typeCount.put(t, c == null ? 1 : c + 1);
                last.addLast(hm.format(new Date(e.getTimeStamp())) + "  " + typeName(t)
                        + "  " + shortClass(e.getClassName()));
                if (last.size() > 15) last.removeFirst();
                if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                    if (openAt < 0) openAt = e.getTimeStamp();
                } else if ((t == UsageEvents.Event.ACTIVITY_PAUSED
                        || t == UsageEvents.Event.ACTIVITY_STOPPED) && openAt >= 0) {
                    sum += e.getTimeStamp() - openAt;
                    openAt = -1;
                }
            }
            if (openAt >= 0) sum += now - openAt;
            s.append("[C] Cộng từ sự kiện hôm nay: ").append(sum / 1000).append(" giây\n");
            s.append("Tổng sự kiện hôm nay (mọi app): ").append(total).append('\n');
            s.append("Loại sự kiện của app giới hạn: ");
            for (Map.Entry<Integer, Integer> x : typeCount.entrySet()) {
                s.append(typeName(x.getKey())).append('=').append(x.getValue()).append(' ');
            }
            s.append("\n\n15 sự kiện gần nhất của app giới hạn:\n");
            for (String line : last) s.append(line).append('\n');
        }

        s.append("\nDịch vụ (từ lúc chạy gần nhất):\n");
        if (Diag.serviceStartedAt == 0) {
            s.append("  CHƯA CHẠY trong tiến trình này (app vừa bị tắt hoặc chưa bấm Lưu)\n");
        } else {
            s.append("  chạy từ: ").append(hm.format(new Date(Diag.serviceStartedAt))).append('\n');
            s.append("  số lần kiểm tra: ").append(Diag.ticks).append('\n');
            s.append("  khoảng cách lớn nhất: ").append(Diag.maxGapMs / 1000).append(" giây\n");
            s.append("  lần báo thức đánh thức: ").append(Diag.alarmWakes);
            if (Diag.lastAlarmWake > 0) {
                s.append(" (gần nhất ").append(hm.format(new Date(Diag.lastAlarmWake))).append(')');
            }
            s.append('\n');
            s.append("  báo thức chính xác: ").append(exactAlarmsAllowed()).append('\n');
            s.append("  lần mở màn khoá: ").append(Diag.lockLaunches).append('\n');
            s.append("  app giới hạn đang mở (theo dịch vụ): ").append(Diag.lastForeground).append('\n');
        }
        String tr = store.trace();
        s.append("\nNhật ký chi tiết (mới nhất ở trên):\n").append(tr.isEmpty() ? "(trống)\n" : tr);
        out.setText(s.toString());
    }

    private boolean exactAlarmsAllowed() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms();
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private static String shortClass(String c) {
        if (c == null) return "";
        int i = c.lastIndexOf('.');
        return i >= 0 ? c.substring(i + 1) : c;
    }

    private static String typeName(int t) {
        switch (t) {
            case 1: return "RESUMED";
            case 2: return "PAUSED";
            case 5: return "CONFIG";
            case 7: return "INTERACT";
            case 10: return "NOTI_SEEN";
            case 12: return "NOTI";
            case 15: return "SCR_ON";
            case 16: return "SCR_OFF";
            case 17: return "KG_SHOWN";
            case 18: return "KG_HIDDEN";
            case 19: return "FGS_START";
            case 20: return "FGS_STOP";
            case 23: return "STOPPED";
            case 24: return "DESTROYED";
            default: return "T" + t;
        }
    }
}
