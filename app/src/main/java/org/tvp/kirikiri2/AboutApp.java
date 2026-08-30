package org.tvp.kirikiri2;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;

final class AboutApp {
    private AboutApp() {}

    static String versionName(Activity a) {
        try {
            PackageInfo info = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            if (info.versionName != null && !info.versionName.isEmpty()) {
                return info.versionName;
            }
        } catch (Exception ignored) {
        }
        return "?";
    }

    static int versionCode(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
        } catch (Exception ignored) {
            return 0;
        }
    }

    static void open(Activity a) {
        a.startActivity(new Intent(a, AboutActivity.class));
    }
}
