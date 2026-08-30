package org.tvp.kirikiri2;

import android.app.Activity;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

final class GestureNav {
    private GestureNav() {}

    static void applyPlayWindow(Activity activity) {
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = window.getAttributes();
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            window.setAttributes(lp);
        }
        final View decor = window.getDecorView();
        applyImmersive(decor);
        decor.setOnSystemUiVisibilityChangeListener(visibility -> {
            if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                decor.postDelayed(() -> applyImmersive(decor), 600);
            }
        });
    }

    static void applyImmersive(View decor) {
        if (decor == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    static void fitPlayContent(View view) {
        if (view == null) {
            return;
        }
        view.setTag(R.id.screen_fit_play_safe, Boolean.TRUE);
        protectPlayEdges(view);
    }

    static void protectPlayEdges(final View view) {
        if (view == null) {
            return;
        }
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyExclusion(view, view.getRootWindowInsets()));
        if (Build.VERSION.SDK_INT >= 20) {
        view.setOnApplyWindowInsetsListener((v, insets) -> {
                applyExclusion(view, insets);
                v.requestLayout();
                return insets;
            });
        }
        view.post(() -> applyExclusion(view, view.getRootWindowInsets()));
    }

    static void claimTouches(View view, MotionEvent event) {
        if (view == null || event == null) {
            return;
        }
        if (view.getParent() != null) {
            view.getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            view.requestUnbufferedDispatch(event);
        }
    }

    static void preferVerticalScroll(AbsListView list) {
        if (list == null) {
            return;
        }
        list.setNestedScrollingEnabled(true);
        list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        bindVerticalPriority(list);
    }

    static void preferVerticalScroll(ScrollView scroll) {
        if (scroll == null) {
            return;
        }
        scroll.setNestedScrollingEnabled(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        bindVerticalPriority(scroll);
    }

    private static void bindVerticalPriority(final View view) {
        final int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        view.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            float downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = Math.abs(event.getX() - downX);
                        float dy = Math.abs(event.getY() - downY);
                        if (v.getParent() == null) {
                            break;
                        }
                        if (dy > slop && dy > dx) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        } else if (dx > slop && dx > dy * 1.2f) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
    }

    private static void applyExclusion(View view, WindowInsets insets) {
        if (Boolean.TRUE.equals(view.getTag(R.id.screen_fit_play_safe))) {
            ScreenFit.applyPlayPadding(view, insets);
        }
        if (Build.VERSION.SDK_INT < 29 || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return;
        }
        float d = view.getResources().getDisplayMetrics().density;
        int leftInset = 0;
        int rightInset = 0;
        if (insets != null) {
            Insets sg = insets.getSystemGestureInsets();
            leftInset = sg.left;
            rightInset = sg.right;
        }
        int rail = ScreenFit.railPx(view.getContext());
        int band = Math.max(rail, Math.max(leftInset, rightInset) + Math.round(8 * d));
        band = Math.min(band, Math.round(88 * d));
        int h = view.getHeight();
        int w = view.getWidth();
        List<Rect> rects = new ArrayList<>(2);
        rects.add(new Rect(0, 0, Math.min(band, w), h));
        rects.add(new Rect(Math.max(0, w - band), 0, w, h));
        view.setSystemGestureExclusionRects(rects);
    }
}
