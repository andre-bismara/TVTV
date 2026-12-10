package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;
import android.view.View;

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
        if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        // The attribute points to a color resource or color state list (e.g. textColorPrimary).
        if (tv.resourceId != 0) {
            try {
                return c.getResources().getColorStateList(tv.resourceId, c.getTheme()).getDefaultColor();
            } catch (Exception ignored) {
                // fall through
            }
        }
        return tv.data;
    }

    /** Black or white, whichever reads better on the given background. */
    public static int contrastOn(int bg) {
        double r = (bg >> 16) & 0xFF;
        double g = (bg >> 8) & 0xFF;
        double b = bg & 0xFF;
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 > 0.6 ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Selector built in code from the theme colors (views tagged "sel"). */
    public static void styleTree(Context c, android.view.View v) {
        if ("sel".equals(v.getTag())) {
            int foc = color(c, R.attr.selFocused), pre = color(c, R.attr.selPressed);
            android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
            d.addState(new int[]{android.R.attr.state_pressed}, new android.graphics.drawable.ColorDrawable(pre));
            d.addState(new int[]{android.R.attr.state_focused}, new android.graphics.drawable.ColorDrawable(foc));
            d.addState(new int[]{android.R.attr.state_selected}, new android.graphics.drawable.ColorDrawable(foc));
            if (v instanceof android.widget.AbsListView) {
                ((android.widget.AbsListView) v).setSelector(d);
            } else {
                d.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
                v.setBackground(d);
            }
            if (v instanceof android.widget.ImageView) {
                TypedValue tv = new TypedValue();
                c.getTheme().resolveAttribute(android.R.attr.textColorPrimary, tv, true);
                int col = tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT
                        ? tv.data : c.getResources().getColor(tv.resourceId, c.getTheme());
                ((android.widget.ImageView) v).setColorFilter(col);
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleTree(c, g.getChildAt(i));
        }
    }

    /** Gives every view without a background an opaque one, so stale frames can never show through. */
    public static void paintOpaque(Context c, View v) {
        int bg = color(c, android.R.attr.colorBackground) | 0xFF000000;
        paintOpaque(v, bg);
    }

    private static void paintOpaque(View v, int bg) {
        if (v.getBackground() == null && !(v instanceof android.widget.ImageView)
                && !(v instanceof android.view.SurfaceView)) {
            v.setBackgroundColor(bg);
        }
        if (v instanceof android.view.ViewGroup && !(v instanceof androidx.recyclerview.widget.RecyclerView)) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) paintOpaque(g.getChildAt(i), bg);
        }
    }
}
