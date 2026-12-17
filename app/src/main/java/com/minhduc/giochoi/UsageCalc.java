package com.minhduc.giochoi;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;

import java.util.HashSet;
import java.util.Set;

/**
 * Tính thời gian một app ở trên cùng trong ngày, trực tiếp từ sự kiện của hệ thống.
 * Không phụ thuộc việc dịch vụ có chạy đều hay không: ColorOS có thể cho app "ngủ"
 * khi đang chơi game, lúc tỉnh dậy vẫn tính đủ.
 *
 * Đọc dần (incremental): phần sự kiện cũ hơn SAFE_MS được "chốt" vào trạng thái gốc,
 * phần mới hơn chỉ tính tạm, vì sự kiện có thể đến trễ vài giây.
 */
final class UsageCalc {
    private static final long SAFE_MS = 60_000;

    private final String pkg;
    private final long dayStart;

    // Trạng thái đã chốt tới mốc 'checkpoint'.
    private long checkpoint;
    private final Set<String> open = new HashSet<>(); // các activity của app đang mở
    private long openAt = -1;
    private long closedMs;

    // Kết quả lần tính gần nhất.
    long usedMs;
    boolean inForeground;

    UsageCalc(String pkg, long dayStart) {
        this.pkg = pkg;
        this.dayStart = dayStart;
        this.checkpoint = dayStart;
    }

    String pkg() { return pkg; }
    long dayStart() { return dayStart; }

    void update(UsageStatsManager usm, long now) {
        long commitBefore = Math.max(checkpoint, now - SAFE_MS);
        Set<String> tOpen = null;   // bản sao tạm cho phần chưa chốt
        long tOpenAt = 0, tClosed = 0;

        UsageEvents ev = usm.queryEvents(checkpoint, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            long ts = e.getTimeStamp();
            if (ts < checkpoint) continue;
            if (ts < commitBefore) {
                apply(e);
            } else {
                if (tOpen == null) {
                    tOpen = new HashSet<>(open);
                    tOpenAt = openAt;
                    tClosed = closedMs;
                }
                // áp dụng vào bản tạm
                long[] st = {tOpenAt, tClosed};
                applyTo(e, tOpen, st);
                tOpenAt = st[0];
                tClosed = st[1];
            }
        }
        checkpoint = commitBefore;

        if (tOpen == null) {
            tOpen = open;
            tOpenAt = openAt;
            tClosed = closedMs;
        }
        inForeground = !tOpen.isEmpty();
        usedMs = tClosed + (inForeground && tOpenAt >= 0 ? now - tOpenAt : 0);
    }

    private void apply(UsageEvents.Event e) {
        long[] st = {openAt, closedMs};
        applyTo(e, open, st);
        openAt = st[0];
        closedMs = st[1];
    }

    /** st[0] = lúc bắt đầu mở (-1 nếu đang đóng), st[1] = tổng đã đóng. */
    private void applyTo(UsageEvents.Event e, Set<String> set, long[] st) {
        int t = e.getEventType();
        long ts = e.getTimeStamp();
        if (pkg.equals(e.getPackageName())) {
            String cls = e.getClassName() == null ? "" : e.getClassName();
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (set.isEmpty()) st[0] = ts;
                set.add(cls);
                return;
            }
            if (t == UsageEvents.Event.ACTIVITY_PAUSED
                    || t == UsageEvents.Event.ACTIVITY_STOPPED
                    || t == 24 /* ACTIVITY_DESTROYED */) {
                if (set.remove(cls) && set.isEmpty()) close(st, ts);
                return;
            }
        }
        // Tắt màn hình hoặc hiện màn hình khoá: coi như không còn dùng app.
        if ((t == 16 /* SCREEN_NON_INTERACTIVE */ || t == 17 /* KEYGUARD_SHOWN */)
                && !set.isEmpty()) {
            set.clear();
            close(st, ts);
        }
    }

    private static void close(long[] st, long ts) {
        if (st[0] >= 0) st[1] += Math.max(0, ts - st[0]);
        st[0] = -1;
    }
}
