package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;

/** The six color schemes selectable in Settings. Dark is the default. */
public final class ThemeHelper {
    private ThemeHelper() {}

    public static final String[] CODES = {"dark", "light", "amoled", "ocean", "forest", "sunset"};
    private static final int[] STYLES = {
            R.style.Theme_TVTV_Dark, R.style.Theme_TVTV_Light, R.style.Theme_TVTV_Amoled,
            R.style.Theme_TVTV_Ocean, R.style.Theme_TVTV_Forest, R.style.Theme_TVTV_Sunset
    };
    public static final int[] NAMES = {
            R.string.theme_dark, R.string.theme_light, R.string.theme_amoled,
            R.string.theme_ocean, R.string.theme_forest, R.string.theme_sunset
    };

    public static int currentIndex(Context c) {
        String code = c.getSharedPreferences("tvtv", Context.MODE_PRIVATE).getString("theme", "dark");
        for (int i = 0; i < CODES.length; i++) {
            if (CODES[i].equals(code)) return i;
        }
        return 0;
    }

    public static void save(Context c, int index) {
        c.getSharedPreferences("tvtv", Context.MODE_PRIVATE).edit().putString("theme", CODES[index]).apply();
    }

    /** Must be called before setContentView. */
    public static void apply(Activity a) {
        a.setTheme(STYLES[currentIndex(a)]);
    }

    public static int color(Context c, int attr) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    /** Black or white, whichever reads better on the given background. */
    public static int contrastOn(int bg) {
        double r = (bg >> 16) & 0xFF;
        double g = (bg >> 8) & 0xFF;
        double b = bg & 0xFF;
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 > 0.6 ? 0xFF000000 : 0xFFFFFFFF;
    }
}
