package org.tvp.kirikiri2;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

final class ScreenFit {

    static final float REF_SCALE = 2.2f;
    private static final float REF_SHORT_PX = 1080f;
    private static final float REF_DPI = 440f;
    private static final float REF_LONG_PX = 2400f;

    static final class Size {
        int width;
        int height;
        float density;
        float xdpi;
        float ydpi;
        int densityDpi;
        int stableDpi;
    }

    private ScreenFit() {
    }

    static Size measure(Context context) {
        Size size = new Size();
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        size.density = metrics.density > 0.4f ? metrics.density : 2f;
        size.densityDpi = metrics.densityDpi > 80 ? metrics.densityDpi : 160;
        size.stableDpi = size.densityDpi;
        if (Build.VERSION.SDK_INT >= 24) {
            int stable = DisplayMetrics.DENSITY_DEVICE_STABLE;
            if (stable > 80) {
                size.stableDpi = stable;
            }
        }
        size.xdpi = metrics.xdpi > 80f ? metrics.xdpi : size.densityDpi;
        size.ydpi = metrics.ydpi > 80f ? metrics.ydpi : size.densityDpi;
        int width = Math.max(1, metrics.widthPixels);
        int height = Math.max(1, metrics.heightPixels);
        try {
            WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (manager != null) {
                if (Build.VERSION.SDK_INT >= 30) {
                    WindowMetrics max = manager.getMaximumWindowMetrics();
                    Rect bounds = max.getBounds();
                    width = Math.max(1, Math.abs(bounds.width()));
                    height = Math.max(1, Math.abs(bounds.height()));
                } else {
                    Display display = manager.getDefaultDisplay();
                    Point real = new Point();
                    display.getRealSize(real);
                    if (real.x > 0 && real.y > 0) {
                        width = real.x;
                        height = real.y;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        size.width = width;
        size.height = height;
        return size;
    }

    static int shortPx(Size size) {
        return Math.min(size.width, size.height);
    }

    static int longPx(Size size) {
        return Math.max(size.width, size.height);
    }

    static boolean isLandscape(Context context) {
        Size size = measure(context);
        if (size.width != size.height) {
            return size.width > size.height;
        }
        return context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    static float adaptiveFontScale(Context context, int gameWidth, int gameHeight) {
        if (context == null) {
            return REF_SCALE;
        }
        Size size = measure(context);
        int gw = gameWidth > 0 ? gameWidth : 800;
        int gh = gameHeight > 0 ? gameHeight : 600;
        if (gw < 1) {
            gw = 800;
        }
        if (gh < 1) {
            gh = 600;
        }
        int longPx = longPx(size);
        int shortPx = shortPx(size);
        boolean gameLandscape = gw >= gh;
        float fit;
        if (gameLandscape) {
            fit = Math.min(longPx / (float) gw, shortPx / (float) gh);
        } else {
            fit = Math.min(shortPx / (float) gw, longPx / (float) gh);
        }
        if (fit < 0.3f) {
            fit = 0.3f;
        }
        if (fit > 8f) {
            fit = 8f;
        }
        float refFit = gameLandscape
                ? Math.min(REF_LONG_PX / gw, REF_SHORT_PX / gh)
                : Math.min(REF_SHORT_PX / gw, REF_LONG_PX / gh);
        if (refFit < 0.3f) {
            refFit = 0.3f;
        }
        float canvas = REF_SCALE * (refFit / fit);
        float dpiTerm = (float) Math.pow(REF_DPI / (float) Math.max(size.stableDpi, 120), 0.32);
        float inch = shortPx / Math.max(size.ydpi, 120f);
        float refInch = REF_SHORT_PX / REF_DPI;
        float inchTerm = (float) Math.pow(refInch / Math.max(inch, 1.15f), 0.18);
        return clamp(canvas * dpiTerm * inchTerm, 0.7f, 3.2f);
    }

    static int railPx(Context context) {
        Size size = measure(context);
        int min = Math.round(48f * size.density);
        int max = Math.round(76f * size.density);
        int fromShort = Math.round(shortPx(size) * 0.065f);
        return Math.max(min, Math.min(max, fromShort));
    }

    static int edgePx(Context context) {
        return Math.max(Math.round(20f * measure(context).density), railPx(context) / 2);
    }

    static int[] playInsets(View view, WindowInsets insets) {
        int[] out = new int[] { 0, 0, 0, 0 };
        if (insets == null && view != null) {
            insets = view.getRootWindowInsets();
        }
        if (insets == null) {
            return out;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                out[0] = Math.max(0, cutout.getSafeInsetLeft());
                out[1] = Math.max(0, cutout.getSafeInsetTop());
                out[2] = Math.max(0, cutout.getSafeInsetRight());
                out[3] = Math.max(0, cutout.getSafeInsetBottom());
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets water = cutout.getWaterfallInsets();
                    out[0] = Math.max(out[0], water.left);
                    out[1] = Math.max(out[1], water.top);
                    out[2] = Math.max(out[2], water.right);
                    out[3] = Math.max(out[3], water.bottom);
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
            out[0] = Math.max(out[0], cut.left);
            out[1] = Math.max(out[1], cut.top);
            out[2] = Math.max(out[2], cut.right);
            out[3] = Math.max(out[3], cut.bottom);
        }
        return out;
    }

    static int[] cutoutHorizontal(View view) {
        int[] all = playInsets(view, null);
        return new int[] { all[0], all[2] };
    }

    static void applyPlayPadding(View view, WindowInsets insets) {
        if (view == null) {
            return;
        }
        int[] pad = playInsets(view, insets);
        view.setPadding(pad[0], pad[1], pad[2], pad[3]);
    }

    static void padLauncher(Activity activity) {
        if (activity == null) {
            return;
        }
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) content;
        if (group.getChildCount() < 1) {
            return;
        }
        padSystemGaps(group.getChildAt(0));
    }

    static void padSystemGaps(final View view) {
        if (view == null || Build.VERSION.SDK_INT < 20) {
            return;
        }
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            int[] base = (int[]) v.getTag(R.id.screen_fit_base_pad);
            if (base == null) {
                base = new int[] {
                        v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), v.getPaddingBottom()
                };
                v.setTag(R.id.screen_fit_base_pad, base);
            }
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
                int[] cut = playInsets(v, insets);
                left = Math.max(left, cut[0]);
                top = Math.max(top, cut[1]);
                right = Math.max(right, cut[2]);
                bottom = Math.max(bottom, cut[3]);
            }
            v.setPadding(base[0] + left, base[1] + top, base[2] + right, base[3] + bottom);
            return insets;
        });
        view.requestApplyInsets();
    }

    static void requestInsets(Activity activity) {
        if (activity == null) {
            return;
        }
        View content = activity.findViewById(android.R.id.content);
        if (content != null) {
            content.requestApplyInsets();
        }
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
