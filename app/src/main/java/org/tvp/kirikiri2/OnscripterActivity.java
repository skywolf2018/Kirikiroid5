package org.tvp.kirikiri2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.onscripter.ONScripterView;
import com.onscripter.exception.NativeONSException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

public class OnscripterActivity extends Activity {

    private ONScripterView gameView;
    private FrameLayout root;
    private TextureView videoView;
    private MediaPlayer mediaPlayer;
    private Surface videoSurface;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean videoFinished = new AtomicBoolean(true);
    private View hudStart;
    private View hudEnd;
    private View edgeStart;
    private View edgeEnd;
    private ImageButton autoBtn;
    private ImageButton skipBtn;
    private ImageButton pageBtn;
    private Runnable videoTimeout;
    private CountDownLatch videoLatch;
    private boolean railsForcedHidden;
    private boolean railsExpanded = true;
    private int scriptWidth = 800;
    private int scriptHeight = 600;
    private boolean onsReady;
    private final Runnable onsBootTimeout = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || onsReady) {
                return;
            }
            Toast.makeText(OnscripterActivity.this, R.string.file_browser_boot_failed, Toast.LENGTH_LONG).show();
            finish();
        }
    };
    private final Runnable hideRailsRunnable = new Runnable() {
        @Override
        public void run() {
            if (!alwaysShowRails()) {
                railsExpanded = false;
                applyRailPresentation();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        String path = EngineBoot.resolveLaunchPath(getIntent());
        EngineLaunch plan = EngineLaunch.inspect(path == null ? null : new File(path));
        File gameDir = plan.onsDir;
        if (gameDir != null) {
            OnsScriptScreen screen = OnsScriptScreen.peek(gameDir);
            scriptWidth = screen.width;
            scriptHeight = screen.height;
        }
        applyGameOrientation();
        super.onCreate(savedInstanceState);
        EngineBoot.writeEnginePid(this, EngineBoot.PID_ONS);
        if (gameDir == null || !EngineBoot.isValidOnsPath(gameDir.getAbsolutePath())) {
            Toast.makeText(this, R.string.ons_need_script, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        EngineBoot.clearPersistedGamePath(this);
        File font = ensureFont(this, gameDir);
        if (font == null) {
            Toast.makeText(this, R.string.ons_need_font, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        applyWindowPrefs();
        try {
            File saveDir = GameSaves.prepareOns(this, gameDir);
            ONScripterView.Builder builder = new ONScripterView.Builder(this, Uri.fromFile(gameDir))
                    .setFontPath(font.getAbsolutePath())
                    .setSaveDir(saveDir.getAbsolutePath())
                    .setScreenshotPath(saveDir.getAbsolutePath())
                    .setFallbackGameSize(scriptWidth, scriptHeight)
                    .setScaleMode(savedScaleMode());
            if (OnsHudPrefs.hqAudio(this)) {
                builder.useHQAudio();
            }
            if (OnsHudPrefs.outline(this)) {
                builder.useRenderOutline();
            }
            gameView = builder.create();
        } catch (Throwable t) {
            Toast.makeText(this, R.string.ons_start_fail, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        gameView.setONScripterEventListener(new ONScripterView.ONScripterEventListener() {
            @Override
            public void autoStateChanged(boolean selected) {
                setHudToggle(autoBtn, selected);
            }

            @Override
            public void skipStateChanged(boolean selected) {
                setHudToggle(skipBtn, selected);
            }

            @Override
            public void singlePageStateChanged(boolean selected) {
                setHudToggle(pageBtn, selected);
            }

            @Override
            public void videoRequested(Uri videoUri, boolean clickToSkip, boolean shouldLoop) {
                playBlockingVideo(videoUri, clickToSkip, shouldLoop);
            }

            @Override
            public void onNativeError(NativeONSException e, String line, String backtrace) {
                String msg = e != null && e.getMessage() != null ? e.getMessage() : line;
                if (isIgnorableOnsError(msg)) {
                    return;
                }
                Toast.makeText(OnscripterActivity.this, line == null ? getString(R.string.ons_start_fail) : line,
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onReady() {
                onsReady = true;
                uiHandler.removeCallbacks(onsBootTimeout);
                applyGameOrientation();
                gameView.requestLayout();
                gameView.post(new Runnable() {
                    @Override
                    public void run() {
                        applySavedFontScale();
                        gameView.setDisplayScaleMode(savedScaleMode());
                        gameView.setFocusable(true);
                        gameView.setFocusableInTouchMode(true);
                        gameView.requestFocus();
                        gameView.requestLayout();
                        dockRails();
                    }
                });
                gameView.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (gameView != null) {
                            gameView.requestLayout();
                            dockRails();
                        }
                    }
                }, 250);
            }

            @Override
            public void onUserMessage(ONScripterView.UserMessage messageId) {
            }

            @Override
            public void onGameFinished() {
                finish();
            }
        });
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(true);
        root.setClipToPadding(true);
        FrameLayout.LayoutParams gameParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        root.addView(gameView, gameParams);
        attachOnsHud(root);
        railsExpanded = true;
        setContentView(root);
        uiHandler.removeCallbacks(onsBootTimeout);
        uiHandler.postDelayed(onsBootTimeout, 12000);
        View.OnLayoutChangeListener dock = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
                    dockRails();
                }
            }
        };
        root.addOnLayoutChangeListener(dock);
        gameView.addOnLayoutChangeListener(dock);
        GestureNav.fitPlayContent(root);
        GestureNav.applyPlayWindow(this);
        applyGameOrientation();
    }

    private void attachOnsHud(FrameLayout parent) {
        hudStart = LayoutInflater.from(this).inflate(R.layout.overlay_ons_rail_start, parent, false);
        hudEnd = LayoutInflater.from(this).inflate(R.layout.overlay_ons_rail_end, parent, false);
        parent.addView(hudStart, new FrameLayout.LayoutParams(ScreenFit.railPx(this),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.TOP));
        parent.addView(hudEnd, new FrameLayout.LayoutParams(ScreenFit.railPx(this),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.RIGHT | Gravity.TOP));
        hudStart.setClickable(false);
        hudEnd.setClickable(false);
        edgeStart = makeEdgeCatcher(true);
        edgeEnd = makeEdgeCatcher(false);
        parent.addView(edgeStart, new FrameLayout.LayoutParams(ScreenFit.edgePx(this),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.TOP));
        parent.addView(edgeEnd, new FrameLayout.LayoutParams(ScreenFit.edgePx(this),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.RIGHT | Gravity.TOP));

        hudStart.findViewById(R.id.ons_exit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                confirmExit();
            }
        });
        pageBtn = hudStart.findViewById(R.id.ons_page);
        pageBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_O);
            }
        });
        skipBtn = hudStart.findViewById(R.id.ons_skip);
        skipBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_S);
            }
        });
        autoBtn = hudStart.findViewById(R.id.ons_auto);
        autoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_A);
            }
        });

        hudEnd.findViewById(R.id.ons_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                uiHandler.removeCallbacks(hideRailsRunnable);
                showOnsSettings();
            }
        });
        hudEnd.findViewById(R.id.ons_menu).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_BACK);
            }
        });
        hudEnd.findViewById(R.id.ons_backlog_up).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_DPAD_LEFT);
            }
        });
        hudEnd.findViewById(R.id.ons_backlog_down).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pingRailIdle();
                sendOnsKey(KeyEvent.KEYCODE_DPAD_RIGHT);
            }
        });
        applyRailPresentation();
    }

    private View makeEdgeCatcher(final boolean left) {
        View edge = new View(this);
        edge.setVisibility(View.GONE);
        edge.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            float downY;
            boolean swiping;
            boolean passToGame;
            MotionEvent downCopy;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downX = event.getRawX();
                    downY = event.getRawY();
                    swiping = false;
                    passToGame = false;
                    recycleDown();
                    downCopy = MotionEvent.obtain(event);
                    return true;
                }
                if (action == MotionEvent.ACTION_MOVE) {
                    if (swiping) {
                        return true;
                    }
                    if (passToGame) {
                        forwardToGame(v, event);
                        return true;
                    }
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    int slop = Math.max(dp(16),
                            ViewConfiguration.get(OnscripterActivity.this).getScaledTouchSlop() * 2);
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                        boolean inward = left ? dx > 0 : dx < 0;
                        if (inward) {
                            swiping = true;
                            showRailsTemporarily();
                        } else {
                            passToGame = true;
                            replayDownThen(v, event);
                        }
                    } else if (Math.abs(dy) > slop) {
                        passToGame = true;
                        replayDownThen(v, event);
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (!swiping) {
                        if (!passToGame && downCopy != null) {
                            forwardToGame(v, downCopy);
                        }
                        forwardToGame(v, event);
                    }
                    swiping = false;
                    passToGame = false;
                    recycleDown();
                    return true;
                }
                return true;
            }

            private void replayDownThen(View from, MotionEvent later) {
                if (downCopy != null) {
                    forwardToGame(from, downCopy);
                }
                forwardToGame(from, later);
            }

            private void recycleDown() {
                if (downCopy != null) {
                    downCopy.recycle();
                    downCopy = null;
                }
            }
        });
        return edge;
    }

    private void forwardToGame(View from, MotionEvent event) {
        if (gameView == null || from == null || event == null) {
            return;
        }
        int[] fromLoc = new int[2];
        int[] gameLoc = new int[2];
        from.getLocationOnScreen(fromLoc);
        gameView.getLocationOnScreen(gameLoc);
        MotionEvent copy = MotionEvent.obtain(event);
        copy.offsetLocation(fromLoc[0] - gameLoc[0], fromLoc[1] - gameLoc[1]);
        gameView.dispatchTouchEvent(copy);
        copy.recycle();
    }

    private void dockRails() {
        if (root == null || gameView == null || hudStart == null || hudEnd == null) {
            return;
        }
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) {
            return;
        }
        int minRail = ScreenFit.railPx(this);
        int innerW = Math.max(0, rw - root.getPaddingLeft() - root.getPaddingRight());
        int innerH = Math.max(0, rh - root.getPaddingTop() - root.getPaddingBottom());
        if (innerH < 1) {
            innerH = rh;
        }
        int leftW = minRail;
        int rightW = minRail;
        int top = 0;
        int height = innerH;
        FrameLayout.LayoutParams startLp = (FrameLayout.LayoutParams) hudStart.getLayoutParams();
        startLp.gravity = Gravity.TOP | Gravity.LEFT;
        startLp.width = leftW;
        startLp.height = height;
        startLp.leftMargin = 0;
        startLp.topMargin = top;
        hudStart.setLayoutParams(startLp);

        FrameLayout.LayoutParams endLp = (FrameLayout.LayoutParams) hudEnd.getLayoutParams();
        endLp.gravity = Gravity.TOP | Gravity.LEFT;
        endLp.width = rightW;
        endLp.height = height;
        endLp.leftMargin = Math.max(0, innerW - rightW);
        endLp.topMargin = top;
        hudEnd.setLayoutParams(endLp);
        int edge = ScreenFit.edgePx(this);
        if (edgeStart != null) {
            FrameLayout.LayoutParams elp = (FrameLayout.LayoutParams) edgeStart.getLayoutParams();
            elp.gravity = Gravity.TOP | Gravity.LEFT;
            elp.width = edge;
            elp.height = height;
            elp.leftMargin = 0;
            elp.topMargin = top;
            edgeStart.setLayoutParams(elp);
        }
        if (edgeEnd != null) {
            FrameLayout.LayoutParams elp = (FrameLayout.LayoutParams) edgeEnd.getLayoutParams();
            elp.gravity = Gravity.TOP | Gravity.LEFT;
            elp.width = edge;
            elp.height = height;
            elp.leftMargin = Math.max(0, innerW - edge);
            elp.topMargin = top;
            edgeEnd.setLayoutParams(elp);
        }
        hudStart.bringToFront();
        hudEnd.bringToFront();
        if (edgeStart != null && edgeStart.getVisibility() == View.VISIBLE) {
            edgeStart.bringToFront();
        }
        if (edgeEnd != null && edgeEnd.getVisibility() == View.VISIBLE) {
            edgeEnd.bringToFront();
        }
    }

    private boolean alwaysShowRails() {
        return OnsHudPrefs.alwaysRails(this);
    }

    private void showRailsTemporarily() {
        railsExpanded = true;
        applyRailPresentation();
        pingRailIdle();
    }

    private void pingRailIdle() {
        uiHandler.removeCallbacks(hideRailsRunnable);
        if (!alwaysShowRails() && !railsForcedHidden && railsExpanded) {
            uiHandler.postDelayed(hideRailsRunnable, 4000);
        }
    }

    private void applyRailPresentation() {
        boolean show = !railsForcedHidden && (alwaysShowRails() || railsExpanded);
        int railVis = show ? View.VISIBLE : View.GONE;
        int edgeVis = (!railsForcedHidden && !alwaysShowRails() && !railsExpanded)
                ? View.VISIBLE : View.GONE;
        if (hudStart != null) {
            hudStart.setVisibility(railVis);
        }
        if (hudEnd != null) {
            hudEnd.setVisibility(railVis);
        }
        if (edgeStart != null) {
            edgeStart.setVisibility(edgeVis);
        }
        if (edgeEnd != null) {
            edgeEnd.setVisibility(edgeVis);
        }
        if (show) {
            dockRails();
            pingRailIdle();
        }
    }

    private void setRailsVisible(boolean visible) {
        railsForcedHidden = !visible;
        if (visible && alwaysShowRails()) {
            railsExpanded = true;
        }
        applyRailPresentation();
    }

    private int savedScaleMode() {
        return OnsHudPrefs.scaleMode(this);
    }

    private void applySavedFontScale() {
        if (gameView == null) {
            return;
        }
        gameView.setFontScaling(OnsHudPrefs.fontScale(this, scriptWidth, scriptHeight));
    }

    private void applyWindowPrefs() {
        GlobalPreferenceStore store = GlobalPreferenceStore.load(this);
        if (store.getBool("keep_screen_alive", true)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private int systemUiFlags() {
        return View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
    }

    private void showOnsSettings() {
        View body = LayoutInflater.from(this).inflate(R.layout.overlay_ons_settings, null);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.ons_hud_settings_title)
                .setView(body)
                .setPositiveButton(R.string.msgbox_btn_ok, null)
                .create();
        body.findViewById(R.id.ons_settings_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openSystemUi(ONScripterView.SYSTEM_SAVE);
            }
        });
        body.findViewById(R.id.ons_settings_load).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openSystemUi(ONScripterView.SYSTEM_LOAD);
            }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                pingRailIdle();
            }
        });
        dialog.show();
    }

    private boolean isIgnorableOnsError(String msg) {
        if (msg == null) {
            return false;
        }
        String[] ignore = new String[] {
                "getparam: not in a subroutine",
                "return: not in gosub",
                "can't open gloval.sav for writing",
                "Label \"l_000\" is not found.",
                "can't open font file: default.ttf",
                "Label \"l_\" is not found",
                "cannot load corrupt save file",
                "text cannot be displayed in define section"
        };
        for (String item : ignore) {
            if (msg.contains(item)) {
                return true;
            }
        }
        return false;
    }

    private void setHudToggle(ImageButton button, boolean on) {
        if (button == null) {
            return;
        }
        button.setSelected(on);
        View parent = (View) button.getParent();
        if (parent != null) {
            parent.setSelected(on);
        }
    }

    private void openSystemUi(int mode) {
        if (gameView != null) {
            gameView.openSystemCall(mode);
        }
    }

    private void confirmExit() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.ons_hud_exit_confirm)
                .setPositiveButton(R.string.msgbox_btn_yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .setNegativeButton(R.string.msgbox_btn_no, null)
                .show();
    }

    private void sendOnsKey(int keyCode) {
        if (gameView != null) {
            gameView.sendNativeKeyPress(keyCode);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (!videoFinished.get() && videoLatch != null) {
                finishVideo(videoLatch);
                return true;
            }
            if (gameView != null) {
                sendOnsKey(KeyEvent.KEYCODE_BACK);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void applyGameOrientation() {
        int w = gameView != null ? gameView.getGameWidth() : 0;
        int h = gameView != null ? gameView.getGameHeight() : 0;
        if (w <= 0 || h <= 0) {
            w = scriptWidth;
            h = scriptHeight;
        }
        if (w <= 0 || h <= 0) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            return;
        }
        if (h > w) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
    }

    /**
     * Native mpegplay calls this on the GL thread and expects it to block until the video ends.
     */
    private void playBlockingVideo(final Uri videoUri, final boolean clickToSkip, final boolean shouldLoop) {
        if (videoUri == null) {
            return;
        }
        final CountDownLatch done = new CountDownLatch(1);
        videoLatch = done;
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                startVideoOnUi(videoUri, clickToSkip, shouldLoop, done);
            }
        });
        try {
            done.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void startVideoOnUi(final Uri videoUri, final boolean clickToSkip, final boolean shouldLoop,
            final CountDownLatch done) {
        stopVideoLocked();
        videoFinished.set(false);
        videoView = new TextureView(this);
        videoView.setOpaque(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER);
        setRailsVisible(false);
        root.addView(videoView, lp);
        TextView skipHint = new TextView(this);
        skipHint.setText(R.string.ons_hud_skip_video);
        skipHint.setTextColor(0xFF111111);
        skipHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        skipHint.setPadding(dp(18), dp(8), dp(18), dp(8));
        skipHint.setBackgroundResource(R.drawable.bg_ons_hud_panel);
        skipHint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishVideo(done);
            }
        });
        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        skipLp.setMargins(0, 0, 0, dp(28));
        root.addView(skipHint, skipLp);
        skipHint.bringToFront();
        videoView.setTag(skipHint);
        if (videoTimeout != null) {
            uiHandler.removeCallbacks(videoTimeout);
        }
        videoTimeout = new Runnable() {
            @Override
            public void run() {
                finishVideo(done);
            }
        };
        uiHandler.postDelayed(videoTimeout, 120000);
        videoView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                bindPlayer(videoUri, new Surface(surface), clickToSkip, shouldLoop, done);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                releasePlayer();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {
            }
        });
        if (clickToSkip) {
            videoView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finishVideo(done);
                }
            });
        }
        if (videoView.isAvailable()) {
            bindPlayer(videoUri, new Surface(videoView.getSurfaceTexture()), clickToSkip, shouldLoop, done);
        }
    }

    private void bindPlayer(Uri videoUri, Surface surface, final boolean clickToSkip,
            final boolean shouldLoop, final CountDownLatch done) {
        if (videoFinished.get() || mediaPlayer != null) {
            surface.release();
            return;
        }
        videoSurface = surface;
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mediaPlayer.setSurface(surface);
            if ("file".equals(videoUri.getScheme()) && videoUri.getPath() != null) {
                mediaPlayer.setDataSource(videoUri.getPath());
            } else {
                mediaPlayer.setDataSource(this, videoUri);
            }
            mediaPlayer.setLooping(shouldLoop);
            mediaPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.start();
                }
            });
            mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    finishVideo(done);
                }
            });
            mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    finishVideo(done);
                    return true;
                }
            });
            mediaPlayer.prepareAsync();
        } catch (Throwable t) {
            finishVideo(done);
        }
    }

    private void finishVideo(final CountDownLatch done) {
        if (!videoFinished.compareAndSet(false, true)) {
            return;
        }
        if (videoTimeout != null) {
            uiHandler.removeCallbacks(videoTimeout);
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            restoreGlThenRelease(done);
        } else {
            uiHandler.post(new Runnable() {
                @Override
                public void run() {
                    restoreGlThenRelease(done);
                }
            });
        }
    }

    private void restoreGlThenRelease(final CountDownLatch done) {
        stopVideoLocked();
        setRailsVisible(true);
        if (gameView == null) {
            if (done != null) {
                done.countDown();
            }
            return;
        }
        // Recreate the GL SurfaceView hole punched by the video overlay before unblocking mpegplay.
        gameView.setVisibility(View.INVISIBLE);
        gameView.post(new Runnable() {
            @Override
            public void run() {
                gameView.setVisibility(View.VISIBLE);
                gameView.post(new Runnable() {
                    @Override
                    public void run() {
                        if (done != null) {
                            done.countDown();
                        }
                    }
                });
            }
        });
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.reset();
            } catch (Throwable ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Throwable ignored) {
            }
            mediaPlayer = null;
        }
        if (videoSurface != null) {
            try {
                videoSurface.release();
            } catch (Throwable ignored) {
            }
            videoSurface = null;
        }
    }

    private void stopVideoLocked() {
        releasePlayer();
        if (videoView != null) {
            Object tag = videoView.getTag();
            if (tag instanceof View) {
                try {
                    root.removeView((View) tag);
                } catch (Throwable ignored) {
                }
            }
            try {
                root.removeView(videoView);
            } catch (Throwable ignored) {
            }
            videoView = null;
        }
        if (hudStart != null) {
            hudStart.bringToFront();
        }
        if (hudEnd != null) {
            hudEnd.bringToFront();
        }
    }

    static File ensureFont(Context context, File gameDir) {
        if (gameDir != null) {
            String[] local = new String[] { "default.ttf", "default.ttc", "msgothic.ttc" };
            for (String name : local) {
                File f = new File(gameDir, name);
                if (f.isFile() && f.length() > 1024) {
                    return f;
                }
            }
        }
        if (context == null) {
            return systemFont();
        }
        File out = new File(context.getFilesDir(), "ons_default.ttf");
        if (out.isFile() && out.length() > 1024) {
            return out;
        }
        String[] assets = new String[] { "DroidSansFallback.ttf", "default.ttf" };
        for (String name : assets) {
            File tmp = new File(out.getAbsolutePath() + ".tmp");
            try (InputStream in = context.getAssets().open(name);
                 FileOutputStream fos = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    fos.write(buf, 0, n);
                }
                fos.flush();
            } catch (Throwable ignored) {
                tmp.delete();
                continue;
            }
            if (tmp.isFile() && tmp.length() > 1024 && tmp.renameTo(out) && out.length() > 1024) {
                return out;
            }
            tmp.delete();
        }
        return systemFont();
    }

    private static File systemFont() {
        File sys = new File("/system/fonts/NotoSansCJK-Regular.ttc");
        if (sys.isFile()) {
            return sys;
        }
        sys = new File("/system/fonts/DroidSansFallback.ttf");
        return sys.isFile() ? sys : null;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mediaPlayer != null) {
            try {
                mediaPlayer.pause();
            } catch (Throwable ignored) {
            }
        }
        if (gameView != null && videoFinished.get()) {
            gameView.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mediaPlayer != null) {
            try {
                mediaPlayer.start();
            } catch (Throwable ignored) {
            }
        } else if (gameView != null) {
            gameView.onResume();
        }
        applyWindowPrefs();
        GestureNav.applyPlayWindow(this);
        getWindow().getDecorView().setSystemUiVisibility(systemUiFlags());
        dockRails();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        GestureNav.applyPlayWindow(this);
        if (root != null) {
            root.requestApplyInsets();
        }
        dockRails();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            GestureNav.applyPlayWindow(this);
            dockRails();
        }
    }

    @Override
    protected void onDestroy() {
        videoFinished.set(true);
        uiHandler.removeCallbacksAndMessages(null);
        stopVideoLocked();
        EngineBoot.clearEnginePid(this, EngineBoot.PID_ONS);
        super.onDestroy();
        EngineBoot.exitThisEngineProcess(this);
    }
}
