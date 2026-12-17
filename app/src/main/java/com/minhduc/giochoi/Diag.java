package com.minhduc.giochoi;

/** Số liệu chẩn đoán của dịch vụ (chỉ trong bộ nhớ, mất khi app bị tắt). */
final class Diag {
    static long serviceStartedAt;
    static long ticks;          // số lần tính lại
    static long maxGapMs;       // khoảng cách lớn nhất giữa 2 lần tính (khi màn hình bật)
    static long alarmWakes;     // số lần được báo thức đánh thức
    static long lastAlarmWake;
    static long lockLaunches;   // số lần mở màn khoá
    static String lastForeground;

    private Diag() { }
}
