package org.tvp.kirikiri2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;

public class FileBrowserActivity extends Activity {

    private TextView subtitleView;
    private TextView emptyView;
    private ListView listView;
    private Button startBtn;
    private boolean launching;
    private boolean waitingPlayOrientation;
    private boolean engineChooserOpen;
    private boolean engineStartArmed;
    private int launchSeq;
    private int launchOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    private File launchOnsDir;
    private File launchStartup;
    private long launchOrientAt;
    private View launchCover;
    private final Runnable startWhenOriented = new Runnable() {
        @Override
        public void run() {
            continueLaunchIfOriented();
        }
    };
    private long ignoreClicksUntil;
    private final ArrayList<File> allGames = new ArrayList<>();
    private final ArrayList<File> games = new ArrayList<>();
    private EditText searchView;
    private HomeAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT;
            getWindow().setAttributes(lp);
        }
        setContentView(R.layout.activity_file_browser);
        ScreenFit.padLauncher(this);

        subtitleView = findViewById(R.id.home_subtitle);
        emptyView = findViewById(R.id.home_empty);
        listView = findViewById(R.id.home_game_list);
        searchView = findViewById(R.id.home_search);
        startBtn = findViewById(R.id.home_start);
        ImageView homeBg = findViewById(R.id.home_background);
        SettingsBackground.apply(homeBg);
        launchCover = findViewById(R.id.file_browser_launch_cover);
        if (launchCover != null) {
            launchCover.setVisibility(View.GONE);
        }

        adapter = new HomeAdapter();
        listView.setAdapter(adapter);
        GestureNav.preferVerticalScroll(listView);
        if (searchView != null) {
            searchView.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    applyFilter();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
        }
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (clicksBlocked() || position < 0 || position >= games.size()) {
                return;
            }
            selectGameDir(games.get(position));
        });

        startBtn.setOnClickListener(v -> {
            if (clicksBlocked()) {
                return;
            }
            startPinnedGame();
        });
        findViewById(R.id.home_game_settings).setOnClickListener(v ->
                startActivity(new Intent(this, GamePathSettingsActivity.class)));
        findViewById(R.id.home_about).setOnClickListener(v -> AboutApp.open(this));
        refreshHome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (launching && (waitingPlayOrientation || engineStartArmed)) {
            return;
        }
        launching = false;
        waitingPlayOrientation = false;
        getWindow().getDecorView().removeCallbacks(startWhenOriented);
        EngineBoot.onLauncherResumed();
        EngineBoot.pruneStalePidFiles(this);
        ignoreClicksUntil = SystemClock.uptimeMillis() + 500;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        hideLaunchCover();
        ImageView homeBg = findViewById(R.id.home_background);
        SettingsBackground.apply(homeBg);
        refreshHome();
        consumeBootFail(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        consumeBootFail(intent);
    }

    @Override
    protected void onDestroy() {
        getWindow().getDecorView().removeCallbacks(startWhenOriented);
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ScreenFit.requestInsets(this);
        if (launching && waitingPlayOrientation) {
            getWindow().getDecorView().post(startWhenOriented);
        }
    }

    private void refreshHome() {
        allGames.clear();
        File pinned = EngineBoot.pinnedGameDir(this);
        ArrayList<File> cached = GameScanner.loadCachedGames(this);
        if (pinned != null) {
            allGames.add(pinned);
        }
        for (File g : cached) {
            if (pinned == null || !pinned.getAbsolutePath().equals(g.getAbsolutePath())) {
                allGames.add(g);
            }
        }
        applyFilter();
        if (allGames.isEmpty()) {
            subtitleView.setText(R.string.home_no_game);
            startBtn.setText(R.string.home_go_setup);
        } else {
            subtitleView.setText(getString(R.string.home_scan_count, allGames.size()));
            startBtn.setText(R.string.home_start);
        }
        try {
            DebugAgentLog.send("C", "FileBrowserActivity.java:refreshHome", "home_display",
                    new JSONObject()
                            .put("count", allGames.size())
                            .put("shown", games.size())
                            .put("pinned", pinned == null ? JSONObject.NULL : pinned.getName()));
        } catch (Throwable ignored) {
        }
    }

    private void applyFilter() {
        String query = searchView == null ? "" : searchView.getText().toString().trim().toLowerCase();
        games.clear();
        for (File g : allGames) {
            if (query.isEmpty() || g.getName().toLowerCase().contains(query)) {
                games.add(g);
            }
        }
        boolean empty = games.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            emptyView.setText(allGames.isEmpty() ? R.string.home_no_game_hint : R.string.home_search_empty);
        }
        if (searchView != null) {
            searchView.setVisibility(allGames.isEmpty() ? View.GONE : View.VISIBLE);
        }
        adapter.notifyDataSetChanged();
    }

    private void startPinnedGame() {
        File dir = EngineBoot.pinnedGameDir(this);
        if (dir == null && !games.isEmpty()) {
            startGameDir(games.get(0));
            return;
        }
        if (dir == null) {
            Toast.makeText(this, R.string.home_need_game, Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, GamePathSettingsActivity.class));
            return;
        }
        launchGame(dir);
    }

    private boolean clicksBlocked() {
        return launching || engineChooserOpen
                || SystemClock.uptimeMillis() < ignoreClicksUntil;
    }

    private void selectGameDir(File dir) {
        if (dir == null) {
            return;
        }
        EngineBoot.setPinnedGame(this, dir, EngineBoot.getStartupFileName(this, dir));
        adapter.notifyDataSetChanged();
        startBtn.setText(R.string.home_start);
    }

    private void startGameDir(File dir) {
        if (dir == null) {
            return;
        }
        EngineBoot.setPinnedGame(this, dir, EngineBoot.getStartupFileName(this, dir));
        launchGame(dir);
    }

    private void showLaunchCover(String name) {
        showLaunchCover(name, true);
    }

    private void showLaunchCover(String name, boolean showPanel) {
        if (launchCover == null) {
            return;
        }
        TextView coverName = launchCover.findViewById(R.id.launch_cover_name);
        if (coverName != null) {
            coverName.setText(name == null ? "" : name);
        }
        View panel = launchCover.findViewById(R.id.launch_cover_panel);
        if (panel != null) {
            panel.setVisibility(showPanel ? View.VISIBLE : View.GONE);
        }
        launchCover.setAlpha(1f);
        launchCover.setVisibility(View.VISIBLE);
    }

    private void hideLaunchCover() {
        if (launchCover == null) {
            return;
        }
        launchCover.animate().cancel();
        View panel = launchCover.findViewById(R.id.launch_cover_panel);
        if (panel != null) {
            panel.setVisibility(View.VISIBLE);
        }
        launchCover.setVisibility(View.GONE);
        launchCover.setAlpha(1f);
    }

    private void launchGame(File target) {
        if (launching) {
            return;
        }
        EngineLaunch plan = EngineLaunch.inspect(target);
        if (!plan.playable()) {
            File folder = target;
            if (target != null && target.isFile()) {
                folder = target.getParentFile();
            }
            if (GameScanner.looksLikeKrkrz(folder)) {
                Toast.makeText(this, R.string.game_path_krkrz, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, R.string.game_path_not_game, Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (plan.kind == EngineLaunch.Kind.BOTH) {
            if (engineChooserOpen) {
                return;
            }
            engineChooserOpen = true;
            final File onsDir = plan.onsDir;
            final File krkrTarget = plan.krkrTarget;
            new AlertDialog.Builder(this)
                    .setMessage(R.string.file_browser_pick_engine)
                    .setPositiveButton(R.string.file_browser_engine_ons, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            beginLaunch(onsDir, onsDir);
                        }
                    })
                    .setNegativeButton(R.string.file_browser_engine_krkr, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            beginLaunch(null, krkrTarget);
                        }
                    })
                    .setOnDismissListener(dialog -> engineChooserOpen = false)
                    .show();
            return;
        }
        if (plan.kind == EngineLaunch.Kind.ONS) {
            beginLaunch(plan.onsDir, plan.onsDir);
            return;
        }
        beginLaunch(null, plan.krkrTarget);
    }

    private void beginLaunch(File onsDir, File startup) {
        if (launching) {
            return;
        }
        launching = true;
        waitingPlayOrientation = true;
        launchSeq++;
        launchOnsDir = onsDir;
        launchStartup = startup;
        launchOrientation = playOrientation(onsDir);
        showLaunchCover(onsDir != null ? onsDir.getName()
                : (startup != null ? startup.getName() : ""), false);
        setRequestedOrientation(launchOrientation);
        launchOrientAt = SystemClock.uptimeMillis();
        getWindow().getDecorView().removeCallbacks(startWhenOriented);
        getWindow().getDecorView().post(startWhenOriented);
    }

    private int playOrientation(File onsDir) {
        if (onsDir != null) {
            OnsScriptScreen screen = OnsScriptScreen.peek(onsDir);
            if (screen.height > screen.width) {
                return ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
            }
        }
        return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    }

    private boolean displayMatchesLaunch() {
        if (launchOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT) {
            return !ScreenFit.isLandscape(this);
        }
        return ScreenFit.isLandscape(this);
    }

    private void continueLaunchIfOriented() {
        if (!launching || isFinishing() || !waitingPlayOrientation) {
            return;
        }
        boolean timedOut = SystemClock.uptimeMillis() - launchOrientAt >= 450;
        if (!displayMatchesLaunch() && !timedOut) {
            getWindow().getDecorView().postDelayed(startWhenOriented, 40);
            return;
        }
        waitingPlayOrientation = false;
        engineStartArmed = true;
        getWindow().getDecorView().removeCallbacks(startWhenOriented);
        showLaunchCover(launchOnsDir != null ? launchOnsDir.getName()
                : (launchStartup != null ? launchStartup.getName() : ""), true);
        final File onsDir = launchOnsDir;
        final File startup = launchStartup;
        final int seq = launchSeq;
        new Thread(new Runnable() {
            @Override
            public void run() {
                EngineBoot.stopEnginesForRelaunch(FileBrowserActivity.this);
                String prepError = null;
                try {
                    if (onsDir != null) {
                        GameSaves.prepareOns(FileBrowserActivity.this, onsDir);
                        if (OnscripterActivity.ensureFont(FileBrowserActivity.this, onsDir) == null) {
                            prepError = "need_font";
                        }
                    } else if (startup != null) {
                        GameSaves.prepareKrkr(FileBrowserActivity.this, startup);
                    }
                } catch (Throwable t) {
                    prepError = "prepare";
                }
                final String error = prepError;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (seq != launchSeq || isFinishing() || !launching) {
                            engineStartArmed = false;
                            return;
                        }
                        if (error != null) {
                            failLaunch(error);
                            return;
                        }
                        startEngineActivity(onsDir, startup);
                    }
                });
            }
        }, "ayc3-engine-relaunch").start();
    }

    private void startEngineActivity(File onsDir, File startup) {
        engineStartArmed = false;
        if (isFinishing()) {
            resetLaunchState();
            return;
        }
        if (EngineBoot.anyEngineStillRunning(this)) {
            failLaunch("busy");
            return;
        }
        if (onsDir != null) {
            if (!EngineBoot.isValidOnsPath(onsDir.getAbsolutePath())) {
                failLaunch("invalid_ons");
                return;
            }
            EngineBoot.clearPersistedGamePath(this);
            try {
                DebugAgentLog.send("G", "FileBrowserActivity.java:launchGame", "launch_ons",
                        new JSONObject().put("dir", onsDir.getAbsolutePath()));
            } catch (Throwable ignored) {
            }
            Intent ons = new Intent(this, OnscripterActivity.class);
            ons.putExtra(EngineBoot.EXTRA_PATH, onsDir.getAbsolutePath());
            try {
                startActivity(ons);
                overridePendingTransition(0, 0);
            } catch (Throwable t) {
                failLaunch("start_activity");
            }
            return;
        }
        if (startup == null || !EngineBoot.isValidKrkrPath(startup.getAbsolutePath())) {
            resetLaunchState();
            Toast.makeText(this, R.string.file_browser_need_startup, Toast.LENGTH_SHORT).show();
            return;
        }
        String path = startup.getAbsolutePath();
        try {
            DebugAgentLog.send("H3", "FileBrowserActivity.java:launchGame", "launch_game",
                    new JSONObject().put("path", path).put("isDir", startup.isDirectory()));
        } catch (Throwable ignored) {
        }
        Intent intent = new Intent(this, Kirikiroid2.class);
        intent.putExtra(EngineBoot.EXTRA_PATH, path);
        intent.setData(Uri.fromFile(startup));
        try {
            startActivity(intent);
            overridePendingTransition(0, 0);
        } catch (Throwable t) {
            failLaunch("start_activity");
        }
    }

    private void failLaunch(String reason) {
        resetLaunchState();
        showBootFail(mapBootReason(reason), null);
    }

    private void consumeBootFail(Intent intent) {
        if (isFinishing()) {
            return;
        }
        String reason = intent == null ? null : intent.getStringExtra(EngineBoot.EXTRA_BOOT_FAIL);
        String detail = intent == null ? null : intent.getStringExtra(EngineBoot.EXTRA_BOOT_DETAIL);
        if (intent != null) {
            intent.removeExtra(EngineBoot.EXTRA_BOOT_FAIL);
            intent.removeExtra(EngineBoot.EXTRA_BOOT_DETAIL);
        }
        if (reason == null || reason.isEmpty()) {
            detail = EngineBoot.consumeLastCrash(this);
            if (detail == null) {
                return;
            }
            reason = "crash";
        } else {
            EngineBoot.consumeLastCrash(this);
        }
        showBootFail(mapBootReason(reason), detail);
    }

    private String mapBootReason(String reason) {
        if (reason == null) {
            return getString(R.string.file_browser_boot_failed);
        }
        if ("need_font".equals(reason)) {
            return getString(R.string.ons_need_font);
        }
        if ("invalid_ons".equals(reason)) {
            return getString(R.string.ons_need_script);
        }
        if ("busy".equals(reason)) {
            return getString(R.string.file_browser_switch_wait);
        }
        if ("missing_or_invalid_path".equals(reason) || reason.contains("invalid")) {
            return getString(R.string.file_browser_boot_invalid);
        }
        if (reason.contains("gl_dead")) {
            return getString(R.string.file_browser_boot_gl);
        }
        if (reason.contains("boot_timeout") || reason.contains("startup")
                || "engine_entry_not_loaded".equals(reason)) {
            return getString(R.string.file_browser_boot_timeout);
        }
        if ("crash".equals(reason)) {
            return getString(R.string.file_browser_boot_crash);
        }
        if ("prepare".equals(reason) || "start_activity".equals(reason)) {
            return getString(R.string.file_browser_boot_engine);
        }
        return getString(R.string.file_browser_boot_failed) + "\n" + reason;
    }

    private void showBootFail(String message, String detail) {
        if (isFinishing()) {
            return;
        }
        String body = message == null ? getString(R.string.file_browser_boot_failed) : message;
        if (detail != null && !detail.isEmpty()) {
            body = body + "\n\n" + detail;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.file_browser_boot_failed)
                .setMessage(body)
                .setPositiveButton(R.string.msgbox_btn_ok, null)
                .show();
    }

    private void resetLaunchState() {
        launching = false;
        waitingPlayOrientation = false;
        engineStartArmed = false;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        hideLaunchCover();
    }

    private boolean isPinned(File dir) {
        File pinned = EngineBoot.pinnedGameDir(this);
        return dir != null && pinned != null
                && pinned.getAbsolutePath().equals(dir.getAbsolutePath());
    }

    private class HomeAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(FileBrowserActivity.this);

        @Override
        public int getCount() {
            return games.size();
        }

        @Override
        public File getItem(int position) {
            return games.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_game_card, parent, false);
            }
            File dir = getItem(position);
            TextView name = convertView.findViewById(R.id.game_card_name);
            TextView meta = convertView.findViewById(R.id.game_card_meta);
            TextView path = convertView.findViewById(R.id.game_card_path);
            name.setText(dir.getName());
            EngineLaunch kind = EngineLaunch.inspect(dir);
            int engineLabel = R.string.file_browser_game;
            if (kind.kind == EngineLaunch.Kind.ONS) {
                engineLabel = R.string.file_browser_ons;
            } else if (kind.kind == EngineLaunch.Kind.BOTH) {
                engineLabel = R.string.file_browser_both;
            } else if (kind.kind == EngineLaunch.Kind.KRKR) {
                engineLabel = R.string.file_browser_engine_krkr;
            }
            String startup = EngineBoot.startupDisplayName(FileBrowserActivity.this, dir);
            meta.setText(getString(engineLabel)
                    + " · " + getString(R.string.home_startup_file, startup));
            path.setText(dir.getAbsolutePath());
            boolean selected = isPinned(dir);
            convertView.setBackgroundResource(
                    selected ? R.drawable.bg_game_card_selected : R.drawable.bg_game_card);
            name.setTextColor(selected ? 0xFFFFFFFF : 0xFF111111);
            meta.setTextColor(selected ? 0xFFFFFFFF : 0xFF222222);
            path.setTextColor(selected ? 0xFFFFFFFF : 0xFF333333);
            return convertView;
        }
    }
}
