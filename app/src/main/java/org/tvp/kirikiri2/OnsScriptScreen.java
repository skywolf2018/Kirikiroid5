package org.tvp.kirikiri2;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * Reads the ONScripter {@code ;mode}/{@code ;s} header so the activity can lock
 * orientation before the GL surface is created.
 */
final class OnsScriptScreen {
    final int width;
    final int height;

    private OnsScriptScreen(int width, int height) {
        this.width = width;
        this.height = height;
    }

    static OnsScriptScreen peek(File gameDir) {
        if (gameDir == null) {
            return new OnsScriptScreen(800, 600);
        }
        OnsScriptScreen fromTxt = fromDecoded(readBytes(new File(gameDir, "0.txt"), 512), 0);
        if (fromTxt == null) {
            fromTxt = fromDecoded(readBytes(new File(gameDir, "00.txt"), 512), 0);
        }
        if (fromTxt != null) {
            return fromTxt;
        }
        OnsScriptScreen fromDat = fromDecoded(readBytes(new File(gameDir, "nscript.dat"), 512), 1);
        if (fromDat == null) {
            fromDat = fromDecoded(readBytes(new File(gameDir, "pscript.dat"), 512), 1);
        }
        if (fromDat == null) {
            fromDat = fromDecoded(readBytes(new File(gameDir, "nscr_sec.dat"), 512), 2);
        }
        return fromDat != null ? fromDat : new OnsScriptScreen(800, 600);
    }

    private static byte[] readBytes(File file, int max) {
        if (file == null || !file.isFile() || file.length() <= 0) {
            return null;
        }
        byte[] buf = new byte[max];
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            int n = in.read(buf);
            if (n <= 0) {
                return null;
            }
            if (n < buf.length) {
                byte[] cut = new byte[n];
                System.arraycopy(buf, 0, cut, 0, n);
                return cut;
            }
            return buf;
        } catch (IOException e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static OnsScriptScreen fromDecoded(byte[] raw, int encryptMode) {
        if (raw == null || raw.length == 0) {
            return null;
        }
        byte[] buf = raw;
        if (encryptMode == 1) {
            buf = new byte[raw.length];
            for (int i = 0; i < raw.length; i++) {
                buf[i] = (byte) (raw[i] ^ 0x84);
            }
        } else if (encryptMode == 2) {
            byte[] magic = new byte[] { 0x79, 0x57, 0x0d, (byte) 0x80, 0x04 };
            buf = new byte[raw.length];
            for (int i = 0; i < raw.length; i++) {
                buf[i] = (byte) ((raw[i] ^ magic[i % 5]) & 0xff);
            }
        }
        int start = 0;
        while (start < buf.length && buf[start] != ';') {
            start++;
        }
        if (start >= buf.length) {
            return null;
        }
        start++;
        String header = new String(buf, start, buf.length - start, java.nio.charset.StandardCharsets.ISO_8859_1);
        int end = header.indexOf('\n');
        if (end >= 0) {
            header = header.substring(0, end);
        }
        header = header.trim();
        if (header.startsWith("$")) {
            header = header.substring(1).trim();
        }
        int[] size = parseConfig(header);
        if (size == null) {
            return null;
        }
        return new OnsScriptScreen(size[0], size[1]);
    }

    private static int[] parseConfig(String header) {
        String h = header;
        int[] size = null;
        while (h.length() > 0) {
            if (h.regionMatches(true, 0, "mode", 0, 4)) {
                int[] mode = parseModeToken(h.substring(4));
                if (mode != null) {
                    size = mode;
                }
            } else if ((h.charAt(0) == 's' || h.charAt(0) == 'S')
                    && h.length() > 1 && h.charAt(1) >= '0' && h.charAt(1) <= '9') {
                int[] wh = parseSToken(h.substring(1));
                if (wh != null) {
                    size = wh;
                }
            }
            int comma = h.indexOf(',');
            if (comma < 0) {
                break;
            }
            h = h.substring(comma + 1).trim();
        }
        return size;
    }

    private static int[] parseModeToken(String m) {
        if (m.startsWith("1920")) {
            return new int[] { 1920, 1080 };
        }
        if (m.startsWith("w720")) {
            return new int[] { 1280, 720 };
        }
        if (m.startsWith("1280")) {
            return new int[] { 1280, 960 };
        }
        if (m.startsWith("1024")) {
            return new int[] { 1024, 768 };
        }
        if (m.startsWith("800")) {
            return new int[] { 800, 600 };
        }
        if (m.startsWith("400")) {
            return new int[] { 400, 300 };
        }
        if (m.startsWith("320")) {
            return new int[] { 320, 240 };
        }
        if (m.length() > 0 && m.charAt(0) >= '0' && m.charAt(0) <= '9') {
            int w = readInt(m);
            if (w > 0) {
                return new int[] { w, w * 3 / 4 };
            }
        }
        return null;
    }

    private static int[] parseSToken(String rest) {
        int w = readInt(rest);
        int i = 0;
        while (i < rest.length() && rest.charAt(i) >= '0' && rest.charAt(i) <= '9') {
            i++;
        }
        while (i < rest.length() && (rest.charAt(i) == ',' || rest.charAt(i) == ' ' || rest.charAt(i) == '\t')) {
            i++;
        }
        if (i >= rest.length() || rest.charAt(i) < '0' || rest.charAt(i) > '9') {
            return null;
        }
        int h = readInt(rest.substring(i));
        if (w > 0 && h > 0) {
            return new int[] { w, h };
        }
        return null;
    }

    private static int readInt(String s) {
        int v = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                break;
            }
            v = v * 10 + (c - '0');
        }
        return v;
    }
}
