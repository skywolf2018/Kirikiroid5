package org.tvp.kirikiri2;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class EngineBoot {
    static final String EXTRA_PATH = "org.tvp.kirikiri2.STARTUP_PATH";
    static final String EXTRA_SETTINGS = "org.tvp.kirikiri2.SETTINGS_ONLY";
    static final String EXTRA_DIR = "org.tvp.kirikiri2.SETTINGS_DIR";
    static final String EXTRA_BOOT_FAIL = "org.tvp.kirikiri2.BOOT_FAIL";
    static final String EXTRA_BOOT_DETAIL = "org.tvp.kirikiri2.BOOT_DETAIL";
    private static final String CRASH_FILE = "last_crash.txt";
    private static final String PREFS = "KR2";
    private static final String KEY_STARTUP_PREFIX = "startup_file:";
    private static final String KEY_STARTUP_GLOBAL_NAME = "startup_file_name";
    private static final String KEY_BROWSER_DIR = "BROWSER_DIR";
    private static final String KEY_PINNED_DIR = "PINNED_GAME_DIR";
    private static final String KEY_PINNED_FILE = "PINNED_STARTUP_FILE";
    private static final String TAG = "AYC3DBG";
    static final String PROC_ONS = ":onscripter";
    static final String PROC_KRKR = ":kirikiri";
    static final String PID_ONS = "engine_ons.pid";
    static final String PID_KRKR = "engine_krkr.pid";
    private static volatile boolean keepProcessOnDestroy;
    private static volatile boolean returningToLauncher;

    private EngineBoot() {}

    static boolean shouldKeepProcess() {
        return keepProcessOnDestroy;
    }

    static void writeEnginePid(Context context, String pidFile) {
        if (context == null || pidFile == null) {
            return;
        }
        String suffix = PID_ONS.equals(pidFile) ? PROC_ONS : (PID_KRKR.equals(pidFile) ? PROC_KRKR : "");
        String body = Process.myPid() + "\n" + context.getPackageName() + suffix + "\n";
        AppFiles.writeUtf8(new File(context.getFilesDir(), pidFile), body);
    }

    static String myProcessName(Context context) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                String name = Application.getProcessName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            } catch (Throwable ignored) {
            }
        }
        String cmd = readCmdline(Process.myPid());
        if (cmd != null && !cmd.isEmpty()) {
            return cmd;
        }
        if (context != null) {
            return context.getPackageName();
        }
        return "";
    }

    static boolean isOnsProcess(Context context) {
        String name = myProcessName(context);
        return name.endsWith(PROC_ONS);
    }

    static boolean isKirikiriProcess(Context context) {
        String name = myProcessName(context);
        return name.endsWith(PROC_KRKR);
    }

    static boolean isEngineProcess(Context context) {
        return isOnsProcess(context) || isKirikiriProcess(context);
    }

    static boolean isMainProcess(Context context) {
        if (context == null) {
            return false;
        }
        String name = myProcessName(context);
        return name.equals(context.getPackageName());
    }

    static void onUncaught(Context context, Throwable error) {
        try {
            recordCrash(context, error);
        } catch (Throwable ignored) {
        }
        if (isOnsProcess(context)) {
            clearEnginePid(context, PID_ONS);
        } else if (isKirikiriProcess(context)) {
            clearEnginePid(context, PID_KRKR);
        }
        Log.e(TAG, "uncaught in " + myProcessName(context), error);
    }

    /** Kill only this engine process. Never suicide the home/UI process. */
    static void exitThisEngineProcess(Context context) {
        Context app = context;
        if (app == null && KR2App.instance != null) {
            app = KR2App.instance;
        }
        if (app != null && isMainProcess(app)) {
            return;
        }
        if (app != null && isOnsProcess(app)) {
            clearEnginePid(app, PID_ONS);
        } else if (app != null && isKirikiriProcess(app)) {
            clearEnginePid(app, PID_KRKR);
        } else if (app != null && !isEngineProcess(app)) {
            return;
        }
        Process.killProcess(Process.myPid());
    }

    static void stopEnginesForRelaunch(Context context) {
        killOnscripterProcess(context);
        killKirikiriProcess(context);
        waitUntilEnginesGone(context, 450);
        if (anyEngineStillRunning(context)) {
            killOnscripterProcess(context);
            killKirikiriProcess(context);
            waitUntilEnginesGone(context, 700);
        }
        pruneStalePidFiles(context);
    }

    static void pruneStalePidFiles(Context context) {
        if (context == null) {
            return;
        }
        if (!engineProcessRunning(context, PROC_ONS, PID_ONS)) {
            clearEnginePid(context, PID_ONS);
        }
        if (!engineProcessRunning(context, PROC_KRKR, PID_KRKR)) {
            clearEnginePid(context, PID_KRKR);
        }
    }

    static void recordCrash(Context context, Throwable error) {
        if (context == null || error == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(System.currentTimeMillis()).append('\n');
        sb.append(myProcessName(context)).append('\n');
        sb.append(error.getClass().getName()).append(": ").append(error.getMessage()).append('\n');
        StackTraceElement[] frames = error.getStackTrace();
        int n = frames == null ? 0 : Math.min(frames.length, 24);
        for (int i = 0; i < n; i++) {
            sb.append("  at ").append(frames[i]).append('\n');
        }
        AppFiles.writeUtf8(new File(context.getFilesDir(), CRASH_FILE), sb.toString());
    }

    static String consumeLastCrash(Context context) {
        if (context == null) {
            return null;
        }
        File file = new File(context.getFilesDir(), CRASH_FILE);
        if (!file.isFile() || file.length() <= 0) {
            return null;
        }
        if (System.currentTimeMillis() - file.lastModified() > 5 * 60 * 1000L) {
            file.delete();
            return null;
        }
        String text = readUtf8Limited(file, 1800);
        file.delete();
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        return text.trim();
    }

    private static String readUtf8Limited(File file, int maxChars) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[Math.min((int) Math.min(file.length(), maxChars * 4L), 8192)];
            int n = in.read(buf);
            if (n <= 0) {
                return null;
            }
            String text = new String(buf, 0, n, StandardCharsets.UTF_8);
            if (text.length() > maxChars) {
                return text.substring(0, maxChars);
            }
            return text;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void waitUntilEnginesGone(Context context, int timeoutMs) {
        if (context == null) {
            return;
        }
        long until = SystemClock.uptimeMillis() + Math.max(0, timeoutMs);
        while (anyEngineStillRunning(context) && SystemClock.uptimeMillis() < until) {
            try {
                Thread.sleep(40);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    static void clearEnginePid(Context context, String pidFile) {
        if (context == null || pidFile == null) {
            return;
        }
        try {
            new File(context.getFilesDir(), pidFile).delete();
        } catch (Throwable ignored) {
        }
    }

    static boolean killOnscripterProcess(Context context) {
        return killEngineProcess(context, PROC_ONS, PID_ONS);
    }

    static boolean killKirikiriProcess(Context context) {
        return killEngineProcess(context, PROC_KRKR, PID_KRKR);
    }

    static boolean onsEngineStillRunning(Context context) {
        return engineProcessRunning(context, PROC_ONS, PID_ONS);
    }

    static boolean krkrEngineStillRunning(Context context) {
        return engineProcessRunning(context, PROC_KRKR, PID_KRKR);
    }

    static boolean anyEngineStillRunning(Context context) {
        return onsEngineStillRunning(context) || krkrEngineStillRunning(context);
    }

    static void onLauncherResumed() {
        returningToLauncher = false;
        keepProcessOnDestroy = false;
    }

    private static boolean killEngineProcess(Context context, String suffix, String pidFile) {
        if (context == null) {
            return false;
        }
        String target = context.getPackageName() + suffix;
        int self = Process.myPid();
        boolean killed = false;
        int fromFile = readPidFile(new File(context.getFilesDir(), pidFile));
        if (fromFile > 0 && fromFile != self && pidBelongsTo(fromFile, target)) {
            Process.killProcess(fromFile);
            killed = true;
        }
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
            if (list != null) {
                for (ActivityManager.RunningAppProcessInfo info : list) {
                    if (info == null || info.pid == self || info.processName == null) {
                        continue;
                    }
                    if (target.equals(info.processName)) {
                        Process.killProcess(info.pid);
                        killed = true;
                    }
                }
            }
        }
        int scanned = killMatchingProc(target, self);
        if (scanned > 0) {
            killed = true;
        }
        if (killed) {
            clearEnginePid(context, pidFile);
        }
        return killed;
    }

    private static int killMatchingProc(String processName, int self) {
        int killed = 0;
        File proc = new File("/proc");
        File[] entries = proc.listFiles();
        if (entries == null) {
            return 0;
        }
        for (File entry : entries) {
            if (entry == null) {
                continue;
            }
            String name = entry.getName();
            if (!isPidName(name)) {
                continue;
            }
            int pid;
            try {
                pid = Integer.parseInt(name);
            } catch (NumberFormatException e) {
                continue;
            }
            if (pid == self || !pidBelongsTo(pid, processName)) {
                continue;
            }
            Process.killProcess(pid);
            killed++;
        }
        return killed;
    }

    private static boolean isPidName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static boolean engineProcessRunning(Context context, String suffix, String pidFile) {
        if (context == null) {
            return false;
        }
        String target = context.getPackageName() + suffix;
        int fromFile = readPidFile(new File(context.getFilesDir(), pidFile));
        if (pidBelongsTo(fromFile, target)) {
            return true;
        }
        if (scanProcRunning(target)) {
            return true;
        }
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return false;
        }
        List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
        if (list == null) {
            return false;
        }
        for (ActivityManager.RunningAppProcessInfo info : list) {
            if (info != null && target.equals(info.processName)) {
                return true;
            }
        }
        return false;
    }

    private static int readPidFile(File file) {
        if (file == null || !file.isFile()) {
            return 0;
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[16];
            int n = in.read(buf);
            if (n <= 0) {
                return 0;
            }
            String text = new String(buf, 0, n, StandardCharsets.UTF_8).trim();
            int cut = text.indexOf('\n');
            if (cut > 0) {
                text = text.substring(0, cut).trim();
            }
            int space = text.indexOf(' ');
            if (space > 0) {
                text = text.substring(0, space);
            }
            return Integer.parseInt(text);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean scanProcRunning(String processName) {
        File proc = new File("/proc");
        File[] entries = proc.listFiles();
        if (entries == null) {
            return false;
        }
        for (File entry : entries) {
            if (entry == null || !isPidName(entry.getName())) {
                continue;
            }
            int pid;
            try {
                pid = Integer.parseInt(entry.getName());
            } catch (NumberFormatException e) {
                continue;
            }
            if (pidBelongsTo(pid, processName)) {
                return true;
            }
        }
        return false;
    }

    private static String readCmdline(int pid) {
        File cmdline = new File("/proc/" + pid + "/cmdline");
        if (!cmdline.isFile()) {
            return null;
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(cmdline)) {
            byte[] buf = new byte[256];
            int n = in.read(buf);
            if (n <= 0) {
                return "";
            }
            int end = 0;
            while (end < n && buf[end] != 0) {
                end++;
            }
            return new String(buf, 0, end, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean pidBelongsTo(int pid, String processName) {
        if (pid <= 0) {
            return false;
        }
        String cmd = readCmdline(pid);
        return cmd != null && processName.equals(cmd);
    }

    /** Intent extras / VIEW data only. Never reuse last GAME_PATH to open an empty engine UI. */
    static String resolveLaunchPath(Intent intent) {
        if (intent == null) {
            return null;
        }
        String extra = intent.getStringExtra(EXTRA_PATH);
        if (extra != null && !extra.isEmpty()) {
            return extra;
        }
        Uri uri = intent.getData();
        if (uri != null && uri.getPath() != null && !uri.getPath().isEmpty()) {
            return uri.getPath();
        }
        return null;
    }

    static boolean isSettingsOnly(Intent intent) {
        return intent != null && intent.getBooleanExtra(EXTRA_SETTINGS, false);
    }

    static boolean isValidStartupPath(String path) {
        return isValidKrkrPath(path);
    }

    static boolean isValidOnsPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        return EngineLaunch.inspect(new File(path)).canOns();
    }

    static boolean isValidKrkrPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        File file = new File(path);
        if (!file.exists()) {
            return false;
        }
        EngineLaunch plan = EngineLaunch.inspect(file);
        if (!plan.canKrkr()) {
            return false;
        }
        if (file.isDirectory() && GameScanner.isBroadStorageRoot(file)) {
            return false;
        }
        return true;
    }

    static void returnToLauncher(final Activity activity, final String reason) {
        if (activity == null) {
            return;
        }
        keepProcessOnDestroy = false;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (returningToLauncher || activity.isFinishing()) {
                    return;
                }
                returningToLauncher = true;
                try {
                    DebugAgentLog.send("NAV", "EngineBoot.java:returnToLauncher", "return_to_browser",
                            new JSONObject().put("reason", reason == null ? JSONObject.NULL : reason));
                } catch (Throwable ignored) {
                }
                Intent intent = new Intent(activity, FileBrowserActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra(EXTRA_BOOT_FAIL, reason == null ? "" : reason);
                String crash = consumeLastCrash(activity);
                if (crash != null) {
                    intent.putExtra(EXTRA_BOOT_DETAIL, crash);
                }
                activity.startActivity(intent);
                activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                activity.finish();
            }
        });
    }

    static String startupPrefKey(File dir) {
        File folder = dir == null ? null : (dir.isFile() ? dir.getParentFile() : dir);
        if (folder == null) {
            return KEY_STARTUP_PREFIX;
        }
        return KEY_STARTUP_PREFIX + folder.getAbsolutePath();
    }

    static String getStartupFileName(Context context, File dir) {
        if (context == null || dir == null) {
            return "";
        }
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = startupPrefKey(dir);
        if (prefs.contains(key)) {
            String named = prefs.getString(key, "");
            return named == null ? "" : named;
        }
        return getGlobalStartupFileName(context);
    }

    static String autoStartupLabel(Context context, File dir) {
        if (context == null) {
            return "";
        }
        if (GameScanner.onscripterGameDir(dir) != null) {
            return context.getString(R.string.pref_startup_auto_ons);
        }
        return context.getString(R.string.pref_startup_auto);
    }

    static String startupDisplayName(Context context, File dir) {
        String name = getStartupFileName(context, dir);
        if (name != null && !name.isEmpty()) {
            return name;
        }
        return autoStartupLabel(context, dir);
    }

    static File rememberedBrowserDir(Context context) {
        if (context == null || !GlobalPreferenceStore.load(context).getBool("remember_last_path", true)) {
            return null;
        }
        String path = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BROWSER_DIR, "");
        if (path == null || path.isEmpty()) {
            return null;
        }
        File dir = new File(path);
        return dir.isDirectory() && dir.canRead() ? dir : null;
    }

    static void rememberBrowserDir(Context context, File dir) {
        if (context == null || dir == null || !dir.isDirectory()) {
            return;
        }
        if (!GlobalPreferenceStore.load(context).getBool("remember_last_path", true)) {
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BROWSER_DIR, dir.getAbsolutePath())
                .apply();
    }

    static File pinnedGameDir(Context context) {
        if (context == null) {
            return null;
        }
        String path = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PINNED_DIR, "");
        if (path == null || path.isEmpty()) {
            return null;
        }
        File dir = new File(path);
        if (!dir.isDirectory()) {
            return null;
        }
        if (!EngineLaunch.inspect(dir).playable()) {
            return null;
        }
        return dir;
    }

    static String pinnedStartupName(Context context) {
        if (context == null) {
            return "";
        }
        String name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PINNED_FILE, "");
        return name == null ? "" : name.trim();
    }

    static void setPinnedGame(Context context, File dir, String startupName) {
        if (context == null) {
            return;
        }
        File folder = dir == null ? null : (dir.isFile() ? dir.getParentFile() : dir);
        if (folder != null && (GameScanner.isBroadStorageRoot(folder)
                || !EngineLaunch.inspect(folder).playable())) {
            return;
        }
        String name = startupName == null ? "" : startupName.trim();
        if (folder != null && !name.isEmpty()) {
            File named = new File(name);
            if (!named.isFile()) {
                File inDir = new File(folder, name);
                if (!inDir.isFile()) {
                    name = "";
                }
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PINNED_DIR, folder == null ? "" : folder.getAbsolutePath())
                .putString(KEY_PINNED_FILE, name)
                .apply();
        if (folder != null) {
            setStartupFileName(context, folder, name);
        }
        // #region agent log
        try {
            DebugAgentLog.send("D", "EngineBoot.java:setPinnedGame", "pin_sync_both",
                    new JSONObject()
                            .put("dir", folder == null ? JSONObject.NULL : folder.getAbsolutePath())
                            .put("name", name));
        } catch (Throwable ignored) {
        }
        // #endregion
    }

    static void clearPinnedGame(Context context) {
        if (context == null) {
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_PINNED_DIR)
                .remove(KEY_PINNED_FILE)
                .apply();
    }

    static File pinnedLaunchTarget(Context context) {
        File dir = pinnedGameDir(context);
        if (dir == null) {
            return null;
        }
        String name = pinnedStartupName(context);
        String configured = getStartupFileName(context, dir);
        File chosen = pickStartupFile(context, dir);
        String branch = "prefer_configured";
        // #region agent log
        try {
            DebugAgentLog.send("A", "EngineBoot.java:pinnedLaunchTarget", "launch_target",
                    new JSONObject()
                            .put("dir", dir.getAbsolutePath())
                            .put("pinnedFile", name)
                            .put("configuredFile", configured == null ? "" : configured)
                            .put("mismatch", !(name == null ? "" : name).equals(configured == null ? "" : configured))
                            .put("branch", branch)
                            .put("chosen", chosen == null ? JSONObject.NULL : chosen.getAbsolutePath()));
        } catch (Throwable ignored) {
        }
        // #endregion
        return chosen;
    }

    static String getGlobalStartupFileName(Context context) {
        if (context == null) {
            return "";
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_STARTUP_GLOBAL_NAME, "");
    }

    static void setGlobalStartupFileName(Context context, String name) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STARTUP_GLOBAL_NAME, name == null ? "" : name.trim())
                .apply();
    }

    static void setStartupFile(Context context, File dir, File file) {
        String name = "";
        if (file != null && !file.isDirectory()) {
            name = file.getName();
        }
        setStartupFileName(context, dir, name);
    }

    static void setStartupFileName(Context context, File dir, String name) {
        if (context == null || dir == null) {
            return;
        }
        String trimmed = name == null ? "" : name.trim();
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        android.content.SharedPreferences.Editor editor = prefs.edit()
                .putString(startupPrefKey(dir), trimmed);
        File folder = dir.isFile() ? dir.getParentFile() : dir;
        File pinned = pinnedGameDir(context);
        if (pinned != null && folder != null
                && pinned.getAbsolutePath().equals(folder.getAbsolutePath())) {
            editor.putString(KEY_PINNED_FILE, trimmed);
        }
        editor.apply();
        // #region agent log
        try {
            DebugAgentLog.send("B", "EngineBoot.java:setStartupFileName", "wrote_configured_only",
                    new JSONObject()
                            .put("dir", dir.getAbsolutePath())
                            .put("wroteConfigured", trimmed)
                            .put("pinnedFileAfter", pinnedStartupName(context))
                            .put("didNotTouchPinned", false));
        } catch (Throwable ignored) {
        }
        // #endregion
    }

    static File configuredStartup(Context context, File dir) {
        if (dir == null) {
            return null;
        }
        File folder = dir.isDirectory() ? dir : dir.getParentFile();
        if (folder == null || !folder.isDirectory()) {
            return null;
        }
        if (GameScanner.isBroadStorageRoot(folder)) {
            return null;
        }
        String name = getStartupFileName(context, folder);
        if (name == null || name.isEmpty()) {
            return null;
        }
        File direct = new File(name);
        if (GameScanner.isPlayableGameFile(direct)) {
            return bootTarget(direct);
        }
        File inDir = new File(folder, name);
        if (GameScanner.isPlayableGameFile(inDir)) {
            return bootTarget(inDir);
        }
        return null;
    }

    static String displayLabel(File file) {
        if (file == null) {
            return "";
        }
        String name = file.getName();
        String lower = name.toLowerCase();
        if (file.isDirectory()
                || lower.equals("data.xp3")
                || lower.equals("startup.tjs")
                || lower.equals("system.tjs")
                || GameScanner.isOnscripterScriptName(lower)) {
            File parent = file.isDirectory() ? file : file.getParentFile();
            return parent != null ? parent.getName() : name;
        }
        return name;
    }

    static File bootTarget(File file) {
        if (file == null) {
            return null;
        }
        if (file.isDirectory()) {
            return file;
        }
        String n = file.getName().toLowerCase();
        File parent = file.getParentFile();
        if (parent != null && (n.equals("startup.tjs") || n.equals("system.tjs")
                || GameScanner.isOnscripterScriptName(n))) {
            return parent;
        }
        return file;
    }

    static File pickStartupFile(File dir) {
        return pickStartupFile(null, dir);
    }

    static File pickStartupFile(Context context, File dir) {
        if (dir == null) {
            return null;
        }
        EngineLaunch plan = EngineLaunch.inspect(dir);
        if (!plan.playable()) {
            return null;
        }
        File configured = configuredStartup(context, dir);
        if (configured != null && EngineLaunch.inspect(configured).playable()) {
            return configured;
        }
        if (plan.kind == EngineLaunch.Kind.ONS) {
            return plan.onsDir;
        }
        return plan.krkrTarget;
    }

    static void prepare(Context context, String path) {
        if (context == null || !isValidKrkrPath(path)) {
            return;
        }
        keepProcessOnDestroy = false;
        returningToLauncher = false;
        context.getSharedPreferences("KR2", Context.MODE_PRIVATE)
                .edit()
                .putString("GAME_PATH", path)
                .apply();
        writeRecentPath(context, path);
        boolean dropOk = false;
        boolean envOk = false;
        String err = null;
        try {
            System.loadLibrary("SDL2");
            try {
                SDLActivity.onNativeDropFile(path);
                dropOk = true;
            } catch (Throwable t) {
                err = String.valueOf(t);
            }
        } catch (Throwable t) {
            err = String.valueOf(t);
        }
        // #region agent log
        try {
            DebugAgentLog.send("H5", "EngineBoot.java:prepare", "engine_boot_prepare",
                    new JSONObject()
                            .put("path", path)
                            .put("dropOk", dropOk)
                            .put("envOk", envOk)
                            .put("err", err == null ? JSONObject.NULL : err));
        } catch (Throwable ignored) {
        }
        // #endregion
        Log.i(TAG, "prepare startup path=" + path + " drop=" + dropOk + " env=" + envOk);
        EngineEntry.arm(path, GameSaves.krkrWritableOverride());
    }

    static void clearPersistedGamePath(Context context) {
        if (context == null) {
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("GAME_PATH")
                .apply();
    }

    private static void writeRecentPath(Context context, String path) {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<RecentPathList>\n"
                + "  <Item Path=\"" + escapeXml(path) + "\"/>\n"
                + "</RecentPathList>\n";
        File[] targets = new File[] {
                new File(context.getFilesDir(), "recentpath.xml"),
                new File(context.getFilesDir(), "boot_game_path.txt")
        };
        byte[] xmlBytes = xml.getBytes(StandardCharsets.UTF_8);
        byte[] pathBytes = path.getBytes(StandardCharsets.UTF_8);
        AppFiles.writeAtomic(targets[0], xmlBytes);
        AppFiles.writeAtomic(targets[1], pathBytes);
        // #region agent log
        try {
            DebugAgentLog.send("H6", "EngineBoot.java:writeRecentPath", "wrote_recentpath",
                    new JSONObject()
                            .put("xml", targets[0].getAbsolutePath())
                            .put("exists", targets[0].exists())
                            .put("path", path));
        } catch (Throwable ignored) {
        }
        // #endregion
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }
}
