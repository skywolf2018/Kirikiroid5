package org.tvp.kirikiri2;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;

public class GameScanner {

    private static final String CACHE = "gamecache_v3.dat";
    private static final int MAX_SCAN_DEPTH = 8;
    private static final String[] IGNORE_DIR = {
            "android",
            "dcim",
            "pictures",
            "movies",
            "music",
            "alarms",
            "notifications",
            "ringtones",
            "podcasts",
            "audiobooks",
            "recordings",
            "bluetooth",
            "lost.dir"
    };

    public static ArrayList<File> scan(File root) {
        ArrayList<File> result = new ArrayList<>();
        if (root == null || !root.exists()) {
            return result;
        }
        HashSet<String> cache = new HashSet<>();
        scanFolder(root, result, cache, 0);
        try {
            org.json.JSONObject data = new org.json.JSONObject()
                    .put("root", root.getAbsolutePath())
                    .put("count", result.size());
            DebugAgentLog.send("E", "GameScanner.java:scan", "scan_done", data);
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static void scanFolder(
            File folder,
            ArrayList<File> list,
            HashSet<String> cache,
            int depth) {
        if (folder == null || !folder.isDirectory() || depth > MAX_SCAN_DEPTH) {
            return;
        }
        if (isIgnoreFolder(folder)) {
            return;
        }
        File[] files = folder.listFiles();
        if (files == null) {
            return;
        }
        if (!isBroadStorageRoot(folder) && EngineLaunch.inspect(folder).playable()) {
            String path = folder.getAbsolutePath();
            if (cache.add(path)) {
                list.add(folder);
            }
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                scanFolder(file, list, cache, depth + 1);
            }
        }
    }

    public static boolean isGameDirectory(File folder) {
        return EngineLaunch.inspect(folder).playable();
    }

    static boolean isGameFile(String name) {
        if (name == null) {
            return false;
        }
        name = name.toLowerCase();
        return name.equals("data.xp3")
                || name.equals("startup.tjs")
                || name.equals("system.tjs")
                || name.equals("nscript.dat")
                || name.equals("nscript.___")
                || name.equals("0.txt")
                || name.equals("00.txt")
                || name.endsWith(".xp3");
    }

    static boolean isOnscripterScriptName(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase();
        return "nscript.dat".equals(n)
                || "nscript.___".equals(n)
                || "0.txt".equals(n)
                || "00.txt".equals(n);
    }

    static File firstOnscripterScript(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return null;
        }
        String[] names = new String[] { "nscript.dat", "nscript.___", "0.txt", "00.txt" };
        for (String n : names) {
            File f = new File(dir, n);
            if (isPlayableGameFile(f)) {
                return f;
            }
        }
        return null;
    }

    static File onscripterGameDir(File file) {
        if (file == null) {
            return null;
        }
        if (file.isFile() && isOnscripterScriptName(file.getName().toLowerCase())
                && isPlayableGameFile(file)) {
            return file.getParentFile();
        }
        if (!file.isDirectory()) {
            return null;
        }
        String[] names = new String[] { "nscript.dat", "nscript.___", "0.txt", "00.txt" };
        for (String n : names) {
            File script = new File(file, n);
            if (isPlayableGameFile(script)) {
                return file;
            }
        }
        return null;
    }

    static boolean isPlayableGameFile(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        String name = file.getName().toLowerCase();
        if (!isGameFile(name)) {
            return false;
        }
        long size = file.length();
        if (name.endsWith(".tjs") || isOnscripterScriptName(name)) {
            return size > 0;
        }
        if (size < 1024) {
            return false;
        }
        byte[] magic = new byte[5];
        try (FileInputStream in = new FileInputStream(file)) {
            if (in.read(magic) < 2) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        return magic[0] == 'X' && magic[1] == 'P' && magic[2] == '3';
    }

    static File kirikiriLaunchTarget(File file) {
        if (file == null) {
            return null;
        }
        File folder = file.isDirectory() ? file : file.getParentFile();
        if (folder == null || !folder.isDirectory() || isBroadStorageRoot(folder)) {
            return null;
        }
        if (looksLikeKrkrz(folder)) {
            return null;
        }
        File startupTjs = new File(folder, "startup.tjs");
        if (isPlayableGameFile(startupTjs)) {
            return folder;
        }
        File dataXp3 = new File(folder, "data.xp3");
        if (isPlayableGameFile(dataXp3)) {
            return dataXp3;
        }
        File[] files = folder.listFiles();
        if (files == null) {
            return null;
        }
        for (File f : files) {
            if (f.isFile()) {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".xp3") && isPlayableGameFile(f)) {
                    return f;
                }
            }
        }
        File systemTjs = new File(folder, "system.tjs");
        if (isPlayableGameFile(systemTjs)) {
            return folder;
        }
        return null;
    }

    /** Kirikiri Z / KAG3 ports are not Kirikiroid2. */
    static boolean looksLikeKrkrz(File folder) {
        if (folder == null || !folder.isDirectory()) {
            return false;
        }
        File[] files = folder.listFiles();
        if (files == null) {
            return false;
        }
        for (File f : files) {
            if (f == null) {
                continue;
            }
            String n = f.getName().toLowerCase();
            if (n.contains("krkrz") || n.contains("kirikiriz") || n.contains("kag3")) {
                return true;
            }
            if (n.equals("krkrz.exe") || n.equals("krkrz.dll") || n.endsWith(".pbd")) {
                return true;
            }
            if (f.isDirectory() && (n.equals("plugin") || n.equals("plugins"))) {
                File[] plugs = f.listFiles();
                if (plugs == null) {
                    continue;
                }
                for (File p : plugs) {
                    if (p != null && p.getName().toLowerCase().contains("krkrz")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean isBroadStorageRoot(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        String path = normalizeAbsPath(dir);
        if (path.equals("/")
                || path.equals("/storage")
                || path.equals("/storage/emulated")
                || path.equals("/mnt")
                || path.equals("/mnt/sdcard")
                || path.equals("/sdcard")
                || path.equals("/storage/emulated/0")
                || path.equals("/storage/sdcard0")) {
            return true;
        }
        File ext = android.os.Environment.getExternalStorageDirectory();
        if (ext == null) {
            return false;
        }
        if (path.equals(normalizeAbsPath(ext))) {
            return true;
        }
        File parent = ext.getParentFile();
        int guard = 0;
        while (parent != null && guard++ < 8) {
            String parentPath = normalizeAbsPath(parent);
            if (parentPath.equals("/") || parentPath.isEmpty()) {
                break;
            }
            if (path.equals(parentPath)) {
                return true;
            }
            parent = parent.getParentFile();
        }
        return false;
    }

    private static String normalizeAbsPath(File dir) {
        String path = dir.getAbsolutePath();
        if (path == null || path.isEmpty()) {
            return "";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static boolean isIgnoreFolder(File folder) {
        if (folder == null) {
            return true;
        }
        String name = folder.getName().toLowerCase();
        if (name.startsWith(".")) {
            return true;
        }
        for (String s : IGNORE_DIR) {
            if (name.equals(s)) {
                return true;
            }
        }
        return false;
    }

    public static void saveCache(Context c, ArrayList<File> games) {
        if (c == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (games != null) {
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            for (File f : games) {
                if (f == null) {
                    continue;
                }
                String path = f.getAbsolutePath();
                if (path.isEmpty() || !seen.add(path)) {
                    continue;
                }
                if (f.isDirectory() && EngineLaunch.inspect(f).playable()) {
                    sb.append(path).append('\n');
                }
            }
        }
        AppFiles.writeUtf8(new File(c.getFilesDir(), CACHE), sb.toString());
    }

    public static ArrayList<String> loadCache(Context c) {
        ArrayList<String> list = new ArrayList<>();
        if (c == null) {
            return list;
        }
        File file = new File(c.getFilesDir(), CACHE);
        if (!file.isFile()) {
            return list;
        }
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                File game = new File(line);
                if (EngineLaunch.inspect(game).playable()) {
                    list.add(line);
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static ArrayList<File> loadCachedGames(Context c) {
        ArrayList<File> games = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (String path : loadCache(c)) {
            if (path == null || path.isEmpty() || !seen.add(path)) {
                continue;
            }
            File dir = new File(path);
            if (EngineLaunch.inspect(dir).playable()) {
                games.add(dir);
            }
        }
        if (games.size() != seen.size()) {
            saveCache(c, games);
        }
        return games;
    }

    public static String getGameName(String path) {
        return new File(path).getName();
    }
}
