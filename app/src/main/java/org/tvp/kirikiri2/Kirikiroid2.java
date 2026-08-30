package org.tvp.kirikiri2;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.util.Log;

import java.io.File;

public class Kirikiroid2 extends KR2Activity {
    private static final String TAG = "Kirikiroid2";
    static Kirikiroid2 KR2Instance;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        String bootPath = EngineBoot.resolveLaunchPath(getIntent());
        boolean settingsOnly = EngineBoot.isSettingsOnly(getIntent());
        boolean valid = EngineBoot.isValidKrkrPath(bootPath);
        this.skipNativeEngine = !valid && !settingsOnly;
        if (valid) {
            if (!settingsOnly) {
                GameSaves.prepareKrkr(this, new File(bootPath));
            }
            EngineBoot.prepare(this, bootPath);
        }
        if (valid && !settingsOnly) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        super.onCreate(savedInstanceState);
        KR2Instance = this;

        Log.d(TAG, "onCreate called valid=" + valid + " settings=" + settingsOnly + " path=" + bootPath);

        if (settingsOnly) {
            return;
        }
        if (!valid) {
            EngineBoot.returnToLauncher(this, "missing_or_invalid_path");
            return;
        }
        File bootFile = new File(bootPath);
        showLaunchCover(bootFile.getName());
    }

    @Override
    void updateLicense() {
        /* Sideload build: no Play / remote activation. */
    }
}
