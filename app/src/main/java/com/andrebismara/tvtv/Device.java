package com.andrebismara.tvtv;

import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;

public final class Device {
    private Device() {}

    private static Boolean tv;

    /** True on Fire TV / Android TV (lists use smaller text so more items fit). */
    public static boolean isTv(Context c) {
        if (tv == null) {
            UiModeManager m = (UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            PackageManager pm = c.getPackageManager();
            tv = (m != null && m.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION)
                    || pm.hasSystemFeature("amazon.hardware.fire_tv")
                    || pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        }
        return tv;
    }
}
