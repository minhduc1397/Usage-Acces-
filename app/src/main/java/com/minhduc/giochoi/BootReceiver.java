package com.minhduc.giochoi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Bật lại dịch vụ theo dõi khi khởi động máy hoặc sau khi cập nhật app. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (new Store(c).isConfigured()) {
            try { LimitService.start(c); } catch (Exception ignored) { }
        }
    }
}
