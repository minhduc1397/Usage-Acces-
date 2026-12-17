package com.minhduc.giochoi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Màn hình khóa toàn màn hình, hiện đè lên app khi hết giờ. */
public class LockActivity extends Activity {
    private Store store;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        store.trace("màn khoá: TẠO");
        getWindow().setStatusBarColor(Color.WHITE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.WHITE);
        int p = Ui.dp(this, 32);
        root.setPadding(p, p, p, p);

        TextView icon = Ui.text(this, "⏰", 64, Ui.TEXT, false);
        icon.setGravity(Gravity.CENTER);
        root.addView(icon);

        TextView title = Ui.text(this, "Hết giờ chơi hôm nay", 26, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        String label = store.targetLabel() == null ? "app này" : store.targetLabel();
        TextView sub = Ui.text(this, "Con đã dùng hết thời gian cho " + label
                + ". Ngày mai con lại được chơi tiếp nhé!", 16, Ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 24));
        root.addView(sub);

        Button home = Ui.button(this, "Về màn hình chính", true);
        home.setOnClickListener(v -> goHome());
        root.addView(home);

        Button parent = Ui.button(this, "Phụ huynh: cho thêm giờ", false);
        parent.setOnClickListener(v -> Ui.askPin(this, "Nhập mã PIN phụ huynh", store,
                this::chooseBonus, null));
        root.addView(parent);

        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        store.trace("màn khoá: ĐANG HIỆN");
    }

    @Override protected void onPause() {
        super.onPause();
        store.trace("màn khoá: bị che/ẩn");
    }

    private void chooseBonus() {
        String[] items = {"Thêm 15 phút", "Thêm 30 phút", "Mở hẳn hôm nay"};
        new AlertDialog.Builder(this)
                .setTitle("Cho thêm giờ")
                .setItems(items, (d, w) -> {
                    String day = Store.today();
                    long add;
                    String what;
                    if (w == 0) { add = 15 * 60_000L; what = "+15 phút"; }
                    else if (w == 1) { add = 30 * 60_000L; what = "+30 phút"; }
                    else { add = 24 * 60 * 60_000L; what = "mở hẳn hôm nay"; }
                    store.addBonusMs(day, add);
                    store.addLog("Phụ huynh cho thêm giờ: " + what);
                    finish(); // quay lại app đang chơi
                })
                .show();
    }

    private void goHome() {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        finish();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        goHome(); // nút Quay lại không được trả về app đang bị khóa
    }
}
