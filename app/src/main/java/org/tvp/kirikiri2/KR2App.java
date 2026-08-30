package org.tvp.kirikiri2;

import android.app.Application;
import android.os.Process;
import android.util.Log;

public class KR2App extends Application {
    static KR2App instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        EngineBoot.pruneStalePidFiles(this);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                EngineBoot.onUncaught(KR2App.this, error);
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
                return;
            }
            Log.e("AYC3DBG", "uncaught", error);
            if (EngineBoot.isEngineProcess(KR2App.this)) {
                EngineBoot.exitThisEngineProcess(KR2App.this);
            } else {
                Process.killProcess(Process.myPid());
            }
        });
    }
}
