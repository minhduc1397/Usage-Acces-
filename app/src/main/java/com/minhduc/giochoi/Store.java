package com.minhduc.giochoi;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Date;
import java.util.Locale;

/** Toàn bộ dữ liệu của app, lưu ngay trên máy (SharedPreferences). */
final class Store {
    private static final String NAME = "giochoi";
    private static final int MAX_LOG_LINES = 50;

    private final SharedPreferences p;

    Store(Context c) {
        p = c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static String today() {
        return LocalDate.now().toString();
    }

    // --- Cấu hình ---
    String targetPkg() { return p.getString("target_pkg", null); }
    String targetLabel() { return p.getString("target_label", null); }
    void setTarget(String pkg, String label) {
        p.edit().putString("target_pkg", pkg).putString("target_label", label).apply();
    }
    int limitMinutes() { return p.getInt("limit_min", 60); }
    void setLimitMinutes(int m) { p.edit().putInt("limit_min", m).apply(); }
    boolean isConfigured() { return targetPkg() != null && hasPin(); }

    // --- Thời gian đã dùng hôm nay (đếm theo ngày, sang ngày mới tự về 0) ---
    long usedMs(String day) { return p.getLong("used_" + day, 0); }
    void setUsedMs(String day, long ms) { p.edit().putLong("used_" + day, ms).apply(); }
    long bonusMs(String day) { return p.getLong("bonus_" + day, 0); }
    void addBonusMs(String day, long ms) {
        p.edit().putLong("bonus_" + day, bonusMs(day) + ms).apply();
    }
    /** Mốc "Đặt lại hôm nay": chỉ tính giờ dùng sau mốc này. */
    long resetAt(String day) { return p.getLong("reset_" + day, 0); }
    void setResetAt(String day, long t) { p.edit().putLong("reset_" + day, t).apply(); }
    void resetDay(String day) {
        p.edit().remove("used_" + day).remove("bonus_" + day).apply();
    }
    long allowedMs(String day) {
        return limitMinutes() * 60_000L + bonusMs(day);
    }

    // --- PIN (chỉ lưu mã băm có muối) ---
    boolean hasPin() { return p.contains("pin_hash"); }
    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String s = hex(salt);
        p.edit().putString("pin_salt", s).putString("pin_hash", hash(s, pin)).apply();
    }
    boolean checkPin(String pin) {
        String s = p.getString("pin_salt", null);
        String h = p.getString("pin_hash", null);
        return s != null && h != null && MessageDigest.isEqual(
                h.getBytes(), hash(s, pin).getBytes());
    }

    // --- Nhịp tim của dịch vụ: để phát hiện lúc app bị tắt ---
    long heartbeat() { return p.getLong("heartbeat", 0); }
    void setHeartbeat(long t) { p.edit().putLong("heartbeat", t).apply(); }

    // --- Nhật ký cho phụ huynh ---
    String log() { return p.getString("log", ""); }
    void addLog(String line) {
        String stamp = new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date());
        String all = stamp + "  " + line + "\n" + log();
        String[] lines = all.split("\n");
        if (lines.length > MAX_LOG_LINES) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < MAX_LOG_LINES; i++) sb.append(lines[i]).append('\n');
            all = sb.toString();
        }
        p.edit().putString("log", all).apply();
    }

    // --- Nhật ký chi tiết cho chẩn đoán (80 dòng gần nhất) ---
    String trace() { return p.getString("trace", ""); }
    void trace(String line) {
        String stamp = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        String all = stamp + " " + line + "\n" + trace();
        int cut = 0, n = 0;
        for (int i = 0; i < all.length() && n < 80; i++) {
            if (all.charAt(i) == '\n') { n++; cut = i + 1; }
        }
        if (n >= 80) all = all.substring(0, cut);
        p.edit().putString("trace", all).apply();
    }

    static String fmtTime(long t) {
        return new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date(t));
    }

    private static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest((salt + ":" + pin).getBytes("UTF-8")));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }
}
