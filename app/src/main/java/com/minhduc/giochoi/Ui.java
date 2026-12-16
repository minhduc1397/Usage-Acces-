package com.minhduc.giochoi;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Các mẩu giao diện dùng chung (dựng bằng code, không cần thư viện ngoài). */
final class Ui {
    static final int GREEN = Color.parseColor("#2E7D6B");
    static final int TEXT = Color.parseColor("#1F2328");
    static final int MUTED = Color.parseColor("#5F6B73");
    static final int CARD = Color.parseColor("#F4F7F6");

    interface PinOk { void run(); }

    static int dp(Activity a, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                a.getResources().getDisplayMetrics());
    }

    static TextView text(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static Button button(Activity a, String s, boolean primary) {
        Button b = new Button(a);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(a, 10));
        if (primary) {
            bg.setColor(GREEN);
            b.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.WHITE);
            bg.setStroke(dp(a, 1), Color.parseColor("#C9D3D0"));
            b.setTextColor(GREEN);
        }
        b.setBackground(bg);
        b.setPadding(dp(a, 16), 0, dp(a, 16), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(a, 48));
        lp.topMargin = dp(a, 8);
        b.setLayoutParams(lp);
        return b;
    }

    static LinearLayout card(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 16);
        l.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(a, 14));
        bg.setColor(CARD);
        l.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 12);
        l.setLayoutParams(lp);
        return l;
    }

    static EditText pinField(Activity a, String hint) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setGravity(Gravity.CENTER);
        e.setTextSize(22);
        return e;
    }

    /** Hỏi PIN; đúng thì chạy ok, sai thì báo. onCancel có thể null. */
    static void askPin(Activity a, String title, Store store, PinOk ok, Runnable onCancel) {
        EditText e = pinField(a, "Mã PIN");
        LinearLayout box = new LinearLayout(a);
        int p = dp(a, 20);
        box.setPadding(p, dp(a, 8), p, 0);
        box.addView(e, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("OK", null)
                .setNegativeButton("Huỷ", (di, w) -> { if (onCancel != null) onCancel.run(); })
                .setCancelable(false)
                .create();
        d.setOnShowListener(di -> d.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (store.checkPin(e.getText().toString())) {
                        d.dismiss();
                        ok.run();
                    } else {
                        e.setText("");
                        Toast.makeText(a, "Sai mã PIN", Toast.LENGTH_SHORT).show();
                    }
                }));
        d.show();
    }

    static View space(Activity a, int h) {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(a, h)));
        return v;
    }
}
