package org.tvp.kirikiri2;

import android.content.Context;
import android.content.SharedPreferences;

import com.onscripter.ONScripterView;

public final class OnsHudPrefs {

    public static final String PREFS = "ons_hud";
    public static final String KEY_OUTLINE = "outline";
    public static final String KEY_HQ_AUDIO = "hq_audio";
    public static final String KEY_ALWAYS_RAILS = "always_rails";
    public static final String KEY_SCALE_MODE = "scale_mode";
    public static final String KEY_FONT_SCALE = "font_scale";
    public static final String KEY_FONT_AUTO = "font_auto";

    private OnsHudPrefs() {
    }

    public static SharedPreferences get(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean outline(Context context) {
        return get(context).getBoolean(KEY_OUTLINE, true);
    }

    public static boolean hqAudio(Context context) {
        return get(context).getBoolean(KEY_HQ_AUDIO, true);
    }

    public static boolean alwaysRails(Context context) {
        return get(context).getBoolean(KEY_ALWAYS_RAILS, true);
    }

    public static boolean fontAuto(Context context) {
        return get(context).getBoolean(KEY_FONT_AUTO, true);
    }

    public static int scaleMode(Context context) {
        int mode = get(context).getInt(KEY_SCALE_MODE, ONScripterView.SCALE_FIT);
        if (mode != ONScripterView.SCALE_FIT
                && mode != ONScripterView.SCALE_CROP
                && mode != ONScripterView.SCALE_STRETCH) {
            return ONScripterView.SCALE_FIT;
        }
        return mode;
    }

    public static float fontScale(Context context) {
        return fontScale(context, 0, 0);
    }

    public static float fontScale(Context context, int gameWidth, int gameHeight) {
        if (fontAuto(context)) {
            return clampScale(adaptiveScale(context, gameWidth, gameHeight));
        }
        float scale = get(context).getFloat(KEY_FONT_SCALE, adaptiveScale(context, gameWidth, gameHeight));
        return clampScale(scale);
    }

    public static float adaptiveScale(Context context, int gameWidth, int gameHeight) {
        return clampScale(ScreenFit.adaptiveFontScale(context, gameWidth, gameHeight));
    }

    public static void setFontAuto(Context context, boolean auto) {
        SharedPreferences.Editor editor = get(context).edit();
        if (!auto) {
            editor.putFloat(KEY_FONT_SCALE, adaptiveScale(context, 0, 0));
        }
        editor.putBoolean(KEY_FONT_AUTO, auto);
        editor.apply();
    }

    private static float clampScale(float scale) {
        if (scale < 0.5f) {
            return 0.5f;
        }
        if (scale > 3.5f) {
            return 3.5f;
        }
        return scale;
    }
}
