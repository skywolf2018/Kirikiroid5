package org.tvp.kirikiri2;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.TextView;

public class AboutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        ScreenFit.padLauncher(this);
        SettingsBackground.apply(findViewById(R.id.about_bg));
        findViewById(R.id.about_back).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.about_app_name)).setText(getString(R.string.app_name));
        ((TextView) findViewById(R.id.about_version)).setText(AboutApp.versionName(this));
        TextView engines = findViewById(R.id.about_engines);
        if (engines != null) {
            engines.setText(getString(R.string.about_engines,
                    EngineVersions.KRKR, EngineVersions.KRKR_YEAR,
                    EngineVersions.ONS, EngineVersions.ONS_NS));
        }
        TextView saves = findViewById(R.id.about_saves);
        if (saves != null) {
            saves.setText(getString(R.string.about_saves, GameSaves.hintPath()));
        }
        int code = AboutApp.versionCode(this);
        TextView build = findViewById(R.id.about_build);
        if (code > 0) {
            build.setText(getString(R.string.about_build, code));
            build.setVisibility(android.view.View.VISIBLE);
        } else {
            build.setVisibility(android.view.View.GONE);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ScreenFit.requestInsets(this);
    }
}
