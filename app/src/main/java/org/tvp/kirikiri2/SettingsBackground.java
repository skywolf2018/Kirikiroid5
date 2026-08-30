package org.tvp.kirikiri2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

final class SettingsBackground {
    private static final int MAX_EDGE = 1920;
    private static final String FILE_NAME = "settings_bg.jpg";

    private SettingsBackground() {}

    static File customFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    static boolean hasCustom(Context context) {
        File file = customFile(context);
        return file.isFile() && file.length() > 0;
    }

    static void apply(ImageView view) {
        apply(view, R.drawable.bg_home);
    }

    static void apply(ImageView view, int fallbackRes) {
        if (view == null) {
            return;
        }
        Context context = view.getContext();
        if (hasCustom(context)) {
            Bitmap bitmap = BitmapFactory.decodeFile(customFile(context).getAbsolutePath());
            if (bitmap != null) {
                view.setImageBitmap(bitmap);
                return;
            }
        }
        view.setImageResource(fallbackRes);
    }

    static void clearCustom(Context context) {
        File file = customFile(context);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    static boolean saveFromUri(Context context, Uri uri) {
        if (context == null || uri == null) {
            return false;
        }
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) {
                return false;
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) {
                return false;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE);
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, opts);
            if (bitmap == null) {
                return false;
            }
            File tmp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
            out = new FileOutputStream(tmp);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.flush();
            out.close();
            out = null;
            File dest = customFile(context);
            if (dest.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
            return tmp.renameTo(dest);
        } catch (Exception ignored) {
            return false;
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Exception ignored) {
            }
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static int sampleSize(int width, int height, int maxEdge) {
        int sample = 1;
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        while (w / sample > maxEdge || h / sample > maxEdge) {
            sample *= 2;
        }
        return sample;
    }
}
