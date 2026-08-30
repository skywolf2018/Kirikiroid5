package org.tvp.kirikiri2;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

final class AppFiles {

    private AppFiles() {
    }

    static boolean writeAtomic(File dest, byte[] data) {
        if (dest == null || data == null) {
            return false;
        }
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        File tmp = new File(dest.getAbsolutePath() + ".tmp");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.flush();
                fos.getFD().sync();
            }
            if (dest.exists() && !dest.delete()) {
                try (FileOutputStream fos = new FileOutputStream(dest)) {
                    fos.write(data);
                    fos.flush();
                    fos.getFD().sync();
                }
                tmp.delete();
                return true;
            }
            if (!tmp.renameTo(dest)) {
                try (FileOutputStream fos = new FileOutputStream(dest)) {
                    fos.write(data);
                    fos.flush();
                    fos.getFD().sync();
                }
                tmp.delete();
            }
            return dest.isFile();
        } catch (Throwable ignored) {
            try {
                tmp.delete();
            } catch (Throwable ignored2) {
            }
            return false;
        }
    }

    static boolean writeUtf8(File dest, String text) {
        if (text == null) {
            text = "";
        }
        return writeAtomic(dest, text.getBytes(StandardCharsets.UTF_8));
    }
}
