package com.termux.plus;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

public final class PlusLocale {

    public static final String PREFS = "termuxplus_ui";
    public static final String KEY_LANGUAGE = "app_language";

    public static final String SYSTEM = "system";
    public static final String THAI = "th";
    public static final String ENGLISH = "en";

    private PlusLocale() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getLanguage(Context context) {
        return prefs(context).getString(KEY_LANGUAGE, SYSTEM);
    }

    public static void setLanguage(Context context, String language) {
        prefs(context).edit().putString(KEY_LANGUAGE, language).apply();
    }

    public static boolean isThai(Context context) {
        String language = getLanguage(context);
        if (THAI.equals(language)) return true;
        if (ENGLISH.equals(language)) return false;
        return Locale.getDefault().getLanguage().equals("th");
    }

    public static Context wrap(Context base) {
        String language = getLanguage(base);
        if (SYSTEM.equals(language)) return base;
        Locale locale = new Locale(language);
        Locale.setDefault(locale);
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(locale);
        return base.createConfigurationContext(configuration);
    }
}
