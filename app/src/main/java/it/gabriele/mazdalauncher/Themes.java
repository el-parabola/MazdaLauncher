package it.gabriele.mazdalauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;

/** Temi del launcher: Mazda Connect (predefinito) e tre stili ispirati a GTA. */
final class Themes {
    static final String PREF = "theme";
    static final String[] IDS = {"mazda", "gta6", "gta4", "gtasa"};
    static final String[] NAMES = {"Mazda Connect", "GTA VI (neon al tramonto)",
            "GTA IV (grigio urbano)", "GTA San Andreas (Grove Street)"};
    private static final int[] STYLES = {R.style.LauncherTheme, R.style.ThemeGtaVI,
            R.style.ThemeGtaIV, R.style.ThemeGtaSA};

    private Themes() {}

    static int index(SharedPreferences prefs) {
        String id = prefs.getString(PREF, IDS[0]);
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return 0;
    }

    static int style(SharedPreferences prefs) {
        return STYLES[index(prefs)];
    }

    /** Colore del tema corrente (attributo R.attr.tXxx). */
    static int color(Context c, int attr) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    /** Risorsa (drawable) del tema corrente (attributo R.attr.dXxx). */
    static int res(Context c, int attr) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(attr, tv, true);
        return tv.resourceId;
    }
}
