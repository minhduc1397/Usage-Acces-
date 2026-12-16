package com.minhduc.giochoi;

/** Số liệu chẩn đoán của dịch vụ (chỉ trong bộ nhớ, mất khi app bị tắt). */
final class Diag {
    static long serviceStartedAt;
    static long ticks;            // số lần kiểm tra khi màn hình bật
    static long maxGapMs;         // khoảng cách lớn nhất giữa 2 lần kiểm tra
    static long targetTicks;      // số lần thấy app bị giới hạn đang mở
    static long droppedTicks;     // số lần bỏ qua vì khoảng cách >= 10 giây
    static long droppedMs;        // tổng thời gian bị bỏ qua
    static long eventsSeen;       // số sự kiện dịch vụ đọc được
    static long targetEventsSeen; // số sự kiện của app bị giới hạn
    static long lastTargetEventLagMs = -1; // sự kiện đến trễ bao lâu so với lúc xảy ra
    static String lastForeground;

    private Diag() { }
}
