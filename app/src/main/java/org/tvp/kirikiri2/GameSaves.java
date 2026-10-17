package org.tvp.kirikiri2;

import android.content.Context;
import android.os.Environment;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * Phone-local save folders (not the game tree on shared storage).
 * Public: {@code /storage/emulated/0/Youming/saves/<ons|krkr>/<name>/}
 * Fallback: {@code Android/data/.../files/saves/...}
 */
public final class GameSaves {
    private static final String TAG = "GameSaves";
    private static final String PUBLIC_DIR = "Youming";
    private static final String SAVES = "saves";
    private static final String STAMP = ".ym_prepared";
    private static volatile String krkrWritableOverride;

    private GameSaves() {}

    public static String krkrWritableOverride() {
        return krkrWritableOverride;
    }

    static File publicRoot() {
        return new File(Environment.getExternalStorageDirectory(), PUBLIC_DIR + "/" + SAVES);
    }

    public static String hintPath() {
        return publicRoot().getAbsolutePath();
    }

    public static File prepareOns(Context context, File gameDir) {
        File dir = dirFor(context, "ons", gameDir);
        if (!hasStamp(dir)) {
            migrateOns(gameDir, dir);
            writeStamp(dir);
        }
        return dir;
    }

    public static File prepareKrkr(Context context, File gameOrFile) {
        File gameDir = gameOrFile;
        if (gameDir != null && gameDir.isFile()) {
            gameDir = gameDir.getParentFile();
        }
        File dir = dirFor(context, "krkr", gameDir);
        File from = gameDir == null ? null : new File(gameDir, "savedata");
        File to = new File(dir, "savedata");
        if (!hasStamp(dir)) {
            if (from != null && from.isDirectory() && !isSymlink(from)) {
                copyTreeIfAbsent(from, to);
            } else {
                to.mkdirs();
            }
            writeStamp(dir);
        } else if (!to.isDirectory()) {
            to.mkdirs();
        }
        redirectSavedata(gameDir, to);
        linkSidecars(gameDir, dir);
        krkrWritableOverride = dir.getAbsolutePath();
        return dir;
    }

    private static boolean hasStamp(File dir) {
        return dir != null && new File(dir, STAMP).isFile();
    }

    private static void writeStamp(File dir) {
        if (dir == null) {
            return;
        }
        AppFiles.writeUtf8(new File(dir, STAMP), "1");
    }

    static File dirFor(Context context, String engine, File gameDir) {
        String name = safeName(gameDir);
        File pub = new File(publicRoot(), engine + "/" + name);
        if (ensureDir(pub)) {
            return pub;
        }
        File fallback = context.getExternalFilesDir(null);
        if (fallback == null) {
            fallback = context.getFilesDir();
        }
        File priv = new File(fallback, SAVES + "/" + engine + "/" + name);
        ensureDir(priv);
        return priv;
    }

    private static boolean ensureDir(File dir) {
        if (dir == null) {
            return false;
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return false;
        }
        if (!dir.isDirectory()) {
            return false;
        }
        File probe = new File(dir, ".ym_write");
        try (FileOutputStream out = new FileOutputStream(probe, false)) {
            out.write(0);
            out.flush();
        } catch (IOException e) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            probe.delete();
        }
        return true;
    }

    static String safeName(File gameDir) {
        String n = gameDir == null ? "game" : gameDir.getName();
        if (n == null || n.isEmpty() || ".".equals(n) || "..".equals(n)) {
            n = "game";
        }
        n = n.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        if (n.length() > 64) {
            n = n.substring(0, 64);
        }
        String path = gameDir == null ? n : gameDir.getAbsolutePath();
        return n + "_" + Integer.toHexString(path.hashCode());
    }

    private static void migrateOns(File gameDir, File saveDir) {
        if (gameDir == null || !gameDir.isDirectory() || saveDir == null) {
            return;
        }
        File[] files = gameDir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (!f.isFile()) {
                continue;
            }
            String name = f.getName();
            String lower = name.toLowerCase(Locale.US);
            if (lower.matches("save\\d+\\.dat")
                    || lower.matches("nsave\\d+\\.dat")
                    || "envdata".equals(lower)
                    || "kidoku.dat".equals(lower)
                    || "gloval.sav".equals(lower)
                    || "global.sav".equals(lower)
                    || "nscrlog.dat".equals(lower)) {
                File dest = new File(saveDir, name);
                if (!dest.exists()) {
                    copyFile(f, dest);
                }
            }
        }
    }

    private static void copyTreeIfAbsent(File from, File to) {
        if (from == null || !from.exists()) {
            return;
        }
        if (from.isFile()) {
            if (!to.exists()) {
                copyFile(from, to);
            }
            return;
        }
        if (!to.exists() && !to.mkdirs()) {
            return;
        }
        File[] kids = from.listFiles();
        if (kids == null) {
            return;
        }
        for (File k : kids) {
            copyTreeIfAbsent(k, new File(to, k.getName()));
        }
    }

    private static void copyFile(File from, File to) {
        File parent = to.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return;
        }
        try (FileInputStream in = new FileInputStream(from);
             FileOutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (IOException e) {
            Log.w(TAG, "copy " + from + " -> " + to, e);
        }
    }

    private static boolean isSymlink(File file) {
        if (file == null || !file.exists()) {
            return false;
        }
        try {
            Os.readlink(file.getAbsolutePath());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Point gameDir/savedata at the phone-local folder so the KRKR binary
     * still writes next to the game path.
     */
    private static void redirectSavedata(File gameDir, File localSavedata) {
        if (gameDir == null || !gameDir.isDirectory() || localSavedata == null) {
            return;
        }
        if (!localSavedata.isDirectory() && !localSavedata.mkdirs()) {
            return;
        }
        File gameSavedata = new File(gameDir, "savedata");
        try {
            if (isSymlink(gameSavedata)) {
                return;
            }
            if (gameSavedata.exists()) {
                File bak = new File(gameDir, "savedata.bak_ym");
                if (!bak.exists() && !gameSavedata.renameTo(bak)) {
                    return;
                }
                if (gameSavedata.exists()) {
                    return;
                }
            }
            Os.symlink(localSavedata.getAbsolutePath(), gameSavedata.getAbsolutePath());
        } catch (Throwable e) {
            Log.w(TAG, "savedata symlink", e);
        }
    }

    /** Best-effort links so KRKR CWD in the save folder can still see plugins. */
    static void linkSidecars(File gameDir, File saveDir) {
        if (gameDir == null || saveDir == null || !gameDir.isDirectory()) {
            return;
        }
        String[] names = {
                "plugin", "plugins", "video", "sound", "bgimage", "fgimage",
                "image", "sys", "system", "data", "patch"
        };
        for (String name : names) {
            File src = new File(gameDir, name);
            File dst = new File(saveDir, name);
            if (!src.exists() || dst.exists()) {
                continue;
            }
            try {
                Os.symlink(src.getAbsolutePath(), dst.getAbsolutePath());
            } catch (Throwable ignored) {
            }
        }
    }
}
