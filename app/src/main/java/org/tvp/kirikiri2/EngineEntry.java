package org.tvp.kirikiri2;

import org.json.JSONObject;

public final class EngineEntry {
    private static volatile String pendingPath;
    private static volatile String pendingSaveDir;
    private static volatile int frames;
    private static volatile int tries;
    private static volatile boolean loaded;
    private static volatile boolean booted;
    private static volatile boolean startedOk;
    private static volatile boolean settled;

    static {
        try {
            System.loadLibrary("engine_entry");
            loaded = true;
            android.util.Log.i("AYC3DBG", "engine_entry loaded");
        } catch (Throwable t) {
            loaded = false;
            android.util.Log.e("AYC3DBG", "engine_entry load failed", t);
        }
    }

    private EngineEntry() {}

    static synchronized void arm(String path, String saveDir) {
        if (path == null || path.isEmpty()) {
            return;
        }
        pendingPath = path;
        pendingSaveDir = saveDir;
        frames = 0;
        tries = 0;
        booted = false;
        startedOk = false;
        settled = false;
    }

    static boolean isStartedOk() {
        return startedOk;
    }

    static boolean isSettled() {
        return settled;
    }

    static int frameCount() {
        return frames;
    }

    public static void onGlFrame() {
        synchronized (EngineEntry.class) {
            onGlFrameLocked();
        }
    }

    private static void onGlFrameLocked() {
        if (booted || pendingPath == null) {
            return;
        }
        if (!loaded) {
            abort("engine_entry_not_loaded");
            return;
        }
        frames++;
        if (frames < 8) {
            return;
        }
        String path = pendingPath;
        tries++;
        boolean ok = false;
        try {
            ok = nativeStartupFrom(path, pendingSaveDir);
        } catch (Throwable t) {
            // #region agent log
            try {
                DebugAgentLog.send("H8", "EngineEntry.java:onGlFrame", "startup_throw",
                        new JSONObject().put("err", String.valueOf(t)).put("try", tries));
            } catch (Throwable ignored) {
            }
            // #endregion
            if (tries < 90) {
                return;
            }
            abort("startup_throw");
            return;
        }
        if (ok) {
            booted = true;
            startedOk = true;
            settled = true;
            pendingPath = null;
            final KR2Activity activity = KR2Activity.sInstance;
            if (activity != null) {
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.isFinishing() || activity.getWindow() == null) {
                            return;
                        }
                        activity.getWindow().getDecorView().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (!activity.isFinishing()) {
                                    activity.hideLaunchCover();
                                }
                            }
                        }, 200);
                    }
                });
            }
            try {
                DebugAgentLog.send("H8", "EngineEntry.java:onGlFrame", "startup_try",
                        new JSONObject()
                                .put("path", path)
                                .put("ok", true)
                                .put("frame", frames)
                                .put("try", tries)
                                .put("loaded", loaded));
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            DebugAgentLog.send("H8", "EngineEntry.java:onGlFrame", "startup_try",
                    new JSONObject()
                            .put("path", path)
                            .put("ok", false)
                            .put("frame", frames)
                            .put("try", tries)
                            .put("loaded", loaded));
        } catch (Throwable ignored) {
        }
        if (tries >= 180) {
            abort("startupFrom_failed");
        }
    }

    private static void abort(String reason) {
        String path = pendingPath;
        pendingPath = null;
        pendingSaveDir = null;
        booted = true;
        startedOk = false;
        settled = true;
        KR2Activity activity = KR2Activity.sInstance;
        if (activity != null) {
            EngineBoot.returnToLauncher(activity, reason + " path=" + path);
        }
    }

    private static native boolean nativeStartupFrom(String path, String saveDir);
}
