package org.tvp.kirikiri2;

import android.content.Context;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

final class GlobalPreferenceStore {
    private static final String FILE_NAME = "GlobalPreference.xml";

    final LinkedHashMap<String, String> items = new LinkedHashMap<>();
    final ArrayList<String[]> customs = new ArrayList<>();
    final ArrayList<int[]> keyMaps = new ArrayList<>();

    static File file(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    static GlobalPreferenceStore load(Context context) {
        GlobalPreferenceStore store = new GlobalPreferenceStore();
        File file = file(context);
        if (!file.isFile()) {
            return store;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
            parser.setInput(in, "UTF-8");
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    String key = parser.getAttributeValue(null, "key");
                    String value = parser.getAttributeValue(null, "value");
                    if ("Item".equals(name) && key != null && value != null) {
                        store.items.put(key, value);
                    } else if ("Custom".equals(name) && key != null && value != null) {
                        store.customs.add(new String[]{key, value});
                    } else if ("KeyMap".equals(name) && key != null && value != null) {
                        try {
                            store.keyMaps.add(new int[]{Integer.parseInt(key), Integer.parseInt(value)});
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                event = parser.next();
            }
        } catch (Exception ignored) {
        }
        return store;
    }

    String get(String key, String def) {
        String v = items.get(key);
        return v == null ? def : v;
    }

    boolean getBool(String key, boolean def) {
        String v = items.get(key);
        if (v == null || v.isEmpty()) {
            return def;
        }
        if ("1".equals(v) || "true".equalsIgnoreCase(v) || "yes".equalsIgnoreCase(v)) {
            return true;
        }
        if ("0".equals(v) || "false".equalsIgnoreCase(v) || "no".equalsIgnoreCase(v)) {
            return false;
        }
        return def;
    }

    float getFloat(String key, float def) {
        String v = items.get(key);
        if (v == null) {
            return def;
        }
        try {
            return Float.parseFloat(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    void put(String key, String value) {
        items.put(key, value);
    }

    void putBool(String key, boolean value) {
        items.put(key, value ? "1" : "0");
    }

    void putFloat(String key, float value) {
        if (value == (int) value) {
            items.put(key, String.valueOf((int) value));
        } else {
            items.put(key, String.valueOf(value));
        }
    }

    void save(Context context) throws Exception {
        File file = file(context);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<GlobalPreference>\n");
        for (Map.Entry<String, String> e : items.entrySet()) {
            sb.append("  <Item key=\"").append(esc(e.getKey()))
                    .append("\" value=\"").append(esc(e.getValue())).append("\"/>\n");
        }
        for (String[] c : customs) {
            sb.append("  <Custom key=\"").append(esc(c[0]))
                    .append("\" value=\"").append(esc(c[1])).append("\"/>\n");
        }
        for (int[] km : keyMaps) {
            sb.append("  <KeyMap key=\"").append(km[0])
                    .append("\" value=\"").append(km[1]).append("\"/>\n");
        }
        sb.append("</GlobalPreference>\n");
        byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
        if (!AppFiles.writeAtomic(file, data)) {
            throw new Exception("preference write failed");
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
