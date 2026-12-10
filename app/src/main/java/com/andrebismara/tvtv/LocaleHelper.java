package com.andrebismara.tvtv;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

public final class LocaleHelper {
    private LocaleHelper() {}

    public static final String[] CODES = {"en", "es", "pt-BR", "ko", "zh", "ja"};
    public static final String[] NAMES = {
            "English", "Español", "Português (Brasil)", "한국어", "中文", "日本語"
    };

    private static String saved(Context c) {
        return c.getSharedPreferences("tvtv", Context.MODE_PRIVATE).getString("lang", null);
    }

    public static void save(Context c, String code) {
        c.getSharedPreferences("tvtv", Context.MODE_PRIVATE).edit().putString("lang", code).apply();
    }

    private static Locale toLocale(String code) {
        int dash = code.indexOf('-');
        if (dash > 0) return new Locale(code.substring(0, dash), code.substring(dash + 1));
        return new Locale(code);
    }

    /** Applies the language chosen in Settings (the system language is used until one is chosen). */
    public static Context wrap(Context base) {
        String code = saved(base);
        if (code == null) return base;
        Locale l = toLocale(code);
        Locale.setDefault(l);
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocale(l);
        return base.createConfigurationContext(conf);
    }

    public static int currentIndex(Context c) {
        String code = saved(c);
        if (code != null) {
            for (int i = 0; i < CODES.length; i++) {
                if (CODES[i].equals(code)) return i;
            }
        }
        String lang = Locale.getDefault().getLanguage();
        if ("es".equals(lang)) return 1;
        if ("pt".equals(lang)) return 2;
        if ("ko".equals(lang)) return 3;
        if ("zh".equals(lang)) return 4;
        if ("ja".equals(lang)) return 5;
        return 0;
    }
}
