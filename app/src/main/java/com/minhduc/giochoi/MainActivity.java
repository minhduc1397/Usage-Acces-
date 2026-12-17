package com.minhduc.giochoi;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Màn hình phụ huynh: đặt PIN, cấp quyền, chọn app và giới hạn. */
public class MainActivity extends Activity {
    private Store store;
    private boolean unlocked;
    private boolean leavingForSettings;

    private TextView usageStatus, overlayStatus, notifStatus, batteryStatus;
    private TextView appText, todayText, logText;
    private EditText limitField;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(Color.WHITE);
        buildUi();
    }

    @Override protected void onResume() {
        super.onResume();
        leavingForSettings = false;
        // Nếu OPPO đã tắt dịch vụ (vd. vuốt app khỏi đa nhiệm), mở app là bật lại ngay.
        if (store.isConfigured() && hasUsageAccess()) {
            try { LimitService.start(this); } catch (Exception ignored) { }
        }
        if (!store.hasPin()) {
            createPin();
        } else if (!unlocked) {
            Ui.askPin(this, "Nhập mã PIN phụ huynh", store, () -> {
                unlocked = true;
                refresh();
            }, this::finish);
        } else {
            refresh();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        // Rời app (không phải để mở Cài đặt) thì lần sau phải nhập PIN lại.
        if (!leavingForSettings) unlocked = false;
    }

    // --- Giao diện ---

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        root.setPadding(p, p, p, p);
        scroll.addView(root);

        root.addView(Ui.text(this, "Giờ Chơi", 26, Ui.TEXT, true));
        root.addView(Ui.text(this, "Bản thử: giới hạn 1 app", 14, Ui.MUTED, false));

        // 1. Quyền
        LinearLayout perms = Ui.card(this);
        perms.addView(Ui.text(this, "1. Cấp quyền", 17, Ui.TEXT, true));
        usageStatus = permRow(perms, "Truy cập dữ liệu sử dụng", () ->
                openSettings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        overlayStatus = permRow(perms, "Hiển thị trên ứng dụng khác", () ->
                openSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));
        if (Build.VERSION.SDK_INT >= 33) {
            notifStatus = permRow(perms, "Thông báo", () -> {
                leavingForSettings = true;
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            });
        }
        batteryStatus = permRow(perms, "Không tối ưu pin", this::askBattery);
        Button details = Ui.button(this, "Mở thông tin app (bật Tự khởi động / Chạy nền)", false);
        details.setOnClickListener(v -> openSettings(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        perms.addView(details);
        root.addView(perms);

        // 2. App và giới hạn
        LinearLayout cfg = Ui.card(this);
        cfg.addView(Ui.text(this, "2. App bị giới hạn", 17, Ui.TEXT, true));
        appText = Ui.text(this, "", 15, Ui.TEXT, false);
        appText.setPadding(0, Ui.dp(this, 8), 0, 0);
        cfg.addView(appText);
        Button pick = Ui.button(this, "Chọn app", false);
        pick.setOnClickListener(v -> pickApp());
        cfg.addView(pick);

        cfg.addView(Ui.space(this, 12));
        cfg.addView(Ui.text(this, "Giới hạn mỗi ngày (phút)", 15, Ui.TEXT, false));
        limitField = new EditText(this);
        limitField.setInputType(InputType.TYPE_CLASS_NUMBER);
        limitField.setHint("vd: 60");
        cfg.addView(limitField);
        Button save = Ui.button(this, "Lưu và bắt đầu theo dõi", true);
        save.setOnClickListener(v -> saveAndStart());
        cfg.addView(save);
        root.addView(cfg);

        // 3. Hôm nay
        LinearLayout today = Ui.card(this);
        today.addView(Ui.text(this, "3. Hôm nay", 17, Ui.TEXT, true));
        todayText = Ui.text(this, "", 15, Ui.TEXT, false);
        todayText.setPadding(0, Ui.dp(this, 8), 0, 0);
        today.addView(todayText);
        Button reset = Ui.button(this, "Đặt lại giờ hôm nay (để thử)", false);
        reset.setOnClickListener(v -> {
            LimitService.start(this, LimitService.ACTION_RESET);
            store.resetDay(Store.today());
            refresh();
        });
        today.addView(reset);
        Button diag = Ui.button(this, "Chẩn đoán đếm giờ", false);
        diag.setOnClickListener(v -> {
            leavingForSettings = true; // không hỏi lại PIN khi quay về
            startActivity(new Intent(this, DiagActivity.class));
        });
        today.addView(diag);
        Button changePin = Ui.button(this, "Đổi mã PIN", false);
        changePin.setOnClickListener(v -> createPin());
        today.addView(changePin);
        root.addView(today);

        // 4. Nhật ký
        LinearLayout log = Ui.card(this);
        log.addView(Ui.text(this, "Nhật ký", 17, Ui.TEXT, true));
        logText = Ui.text(this, "", 13, Ui.MUTED, false);
        logText.setPadding(0, Ui.dp(this, 8), 0, 0);
        log.addView(logText);
        root.addView(log);

        setContentView(scroll);
    }

    private TextView permRow(LinearLayout parent, String name, Runnable action) {
        TextView status = Ui.text(this, "", 15, Ui.TEXT, false);
        status.setPadding(0, Ui.dp(this, 10), 0, 0);
        parent.addView(status);
        Button b = Ui.button(this, "Bật: " + name, false);
        b.setTag(name);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
        status.setTag(name);
        return status;
    }

    private void refresh() {
        setStatus(usageStatus, hasUsageAccess());
        setStatus(overlayStatus, Settings.canDrawOverlays(this));
        if (notifStatus != null) {
            setStatus(notifStatus, checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED);
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        setStatus(batteryStatus, pm.isIgnoringBatteryOptimizations(getPackageName()));

        String label = store.targetLabel();
        appText.setText(label == null ? "Chưa chọn app" : "Đang giới hạn: " + label);
        if (limitField.getText().length() == 0) {
            limitField.setText(String.valueOf(store.limitMinutes()));
        }

        String day = Store.today();
        long used = store.usedMs(day) / 60_000;
        long bonus = store.bonusMs(day) / 60_000;
        todayText.setText("Đã dùng: " + used + " phút / giới hạn " + store.limitMinutes()
                + " phút" + (bonus > 0 ? " (thêm " + bonus + " phút)" : ""));
        String log = store.log();
        logText.setText(log.isEmpty() ? "Chưa có gì." : log.trim());
    }

    private void setStatus(TextView t, boolean ok) {
        t.setText((ok ? "✅ " : "❌ ") + t.getTag());
        t.setTextColor(ok ? Ui.GREEN : Color.parseColor("#B3261E"));
    }

    // --- Hành động ---

    private void openSettings(Intent i) {
        leavingForSettings = true;
        try {
            startActivity(i);
        } catch (Exception e) {
            leavingForSettings = false;
            Toast.makeText(this, "Không mở được trang cài đặt này", Toast.LENGTH_LONG).show();
        }
    }

    private void askBattery() {
        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName()));
        openSettings(i);
    }

    private boolean hasUsageAccess() {
        AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        int mode = Build.VERSION.SDK_INT >= 29
                ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), getPackageName())
                : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void pickApp() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
        List<String[]> apps = new ArrayList<>();
        for (ResolveInfo r : list) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean dup = false;
            for (String[] a : apps) if (a[0].equals(pkg)) { dup = true; break; }
            if (!dup) apps.add(new String[]{pkg, r.loadLabel(pm).toString()});
        }
        Collections.sort(apps, (x, y) -> x[1].compareToIgnoreCase(y[1]));
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i)[1];
        new AlertDialog.Builder(this)
                .setTitle("Chọn app cần giới hạn")
                .setItems(names, (d, w) -> {
                    String[] a = apps.get(w);
                    store.setTarget(a[0], a[1]);
                    store.addLog("Chọn app: " + a[1]);
                    refresh();
                })
                .show();
    }

    private void saveAndStart() {
        int min;
        try {
            min = Integer.parseInt(limitField.getText().toString().trim());
        } catch (NumberFormatException e) {
            min = 0;
        }
        if (min < 1 || min > 24 * 60) {
            Toast.makeText(this, "Nhập số phút từ 1 đến 1440", Toast.LENGTH_SHORT).show();
            return;
        }
        if (store.targetPkg() == null) {
            Toast.makeText(this, "Chọn app trước đã", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasUsageAccess() || !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Cần bật 2 quyền đầu tiên ở mục 1", Toast.LENGTH_LONG).show();
            return;
        }
        store.setLimitMinutes(min);
        store.addLog("Đặt giới hạn: " + min + " phút/ngày");
        LimitService.start(this);
        Toast.makeText(this, "Đã lưu, đang theo dõi", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void createPin() {
        EditText a = Ui.pinField(this, "PIN mới (4–8 số)");
        EditText b = Ui.pinField(this, "Nhập lại PIN");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(a);
        box.addView(b);
        boolean first = !store.hasPin();
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(first ? "Đặt mã PIN phụ huynh" : "Đổi mã PIN")
                .setMessage(first ? "PIN dùng để cho thêm giờ và đổi cài đặt. Đừng cho bé biết nhé." : null)
                .setView(box)
                .setPositiveButton("Lưu", null)
                .setNegativeButton("Huỷ", (di, w) -> { if (first) finish(); })
                .setCancelable(false)
                .create();
        d.setOnShowListener(di -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String x = a.getText().toString();
            if (x.length() < 4 || x.length() > 8) {
                Toast.makeText(this, "PIN phải có 4–8 số", Toast.LENGTH_SHORT).show();
            } else if (!x.equals(b.getText().toString())) {
                Toast.makeText(this, "Hai lần nhập không khớp", Toast.LENGTH_SHORT).show();
            } else {
                store.setPin(x);
                unlocked = true;
                d.dismiss();
                Toast.makeText(this, "Đã lưu PIN", Toast.LENGTH_SHORT).show();
                refresh();
            }
        }));
        d.show();
    }
}
