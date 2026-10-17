package org.tvp.kirikiri2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;

public class GamePathSettingsActivity extends Activity {

    private TextView selectedView;
    private TextView pathView;
    private TextView emptyView;
    private ListView listView;
    private Button parentBtn;
    private ImageView backgroundView;
    private File currentDir;
    private static final int REQ_PICK_BG = 4101;
    private final ArrayList<Row> rows = new ArrayList<>();
    private RowAdapter adapter;
    private boolean scanning;
    private boolean showingScanResults;

    static final class Row {
        File file;
        String name;
        String meta;
        String path;
        boolean game;
        boolean storageRoot;
        boolean pickFile;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_path_settings);
        ScreenFit.padLauncher(this);
        bindGamePathViews();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ScreenFit.requestInsets(this);
    }

    private void bindGamePathViews() {
        selectedView = findViewById(R.id.game_path_selected);
        pathView = findViewById(R.id.game_path_dir_value);
        emptyView = findViewById(R.id.game_path_empty);
        listView = findViewById(R.id.game_path_file_list);
        parentBtn = findViewById(R.id.game_path_parent);
        backgroundView = findViewById(R.id.game_path_bg);
        SettingsBackground.apply(backgroundView);

        adapter = new RowAdapter();
        listView.setAdapter(adapter);
        GestureNav.preferVerticalScroll(listView);

        File remembered = EngineBoot.rememberedBrowserDir(this);
        currentDir = remembered != null ? remembered : Environment.getExternalStorageDirectory();
        if (currentDir == null || !currentDir.exists()) {
            currentDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        }
        File extra = extraDir();
        if (extra != null) {
            currentDir = extra;
        }

        findViewById(R.id.game_path_back).setOnClickListener(v -> finish());
        findViewById(R.id.game_path_change_bg).setOnClickListener(v -> pickBackground());
        findViewById(R.id.game_path_reset_bg).setOnClickListener(v -> resetBackground());
        parentBtn.setOnClickListener(v -> goParent());
        findViewById(R.id.game_path_scan).setOnClickListener(v -> scanGames());
        findViewById(R.id.game_path_use_current).setOnClickListener(v -> useCurrentDir());
        findViewById(R.id.game_path_engine).setOnClickListener(v -> {
            Intent intent = new Intent(this, EngineSettingsActivity.class);
            File dir = EngineBoot.pinnedGameDir(this);
            if (dir == null) {
                dir = currentDir;
            }
            if (dir != null) {
                intent.putExtra(EngineBoot.EXTRA_DIR, dir.getAbsolutePath());
            }
            startActivity(intent);
        });
        View.OnClickListener clearPinned = v -> {
            EngineBoot.clearPinnedGame(this);
            Toast.makeText(this, R.string.game_path_cleared, Toast.LENGTH_SHORT).show();
            refreshSelected();
        };
        findViewById(R.id.game_path_clear).setOnClickListener(clearPinned);
        selectedView.setOnLongClickListener(v -> {
            clearPinned.onClick(v);
            return true;
        });

        loadDir(currentDir);
        refreshSelected();
    }

    private void pickBackground() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_BG);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("image/*");
            startActivityForResult(Intent.createChooser(fallback, getString(R.string.game_path_change_bg)), REQ_PICK_BG);
        }
    }

    private void resetBackground() {
        SettingsBackground.clearCustom(this);
        SettingsBackground.apply(backgroundView);
        Toast.makeText(this, R.string.game_path_bg_reset, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_BG || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            Toast.makeText(this, R.string.game_path_bg_fail, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        if (SettingsBackground.saveFromUri(this, uri)) {
            SettingsBackground.apply(backgroundView);
            Toast.makeText(this, R.string.game_path_bg_saved, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.game_path_bg_fail, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSelected();
        SettingsBackground.apply(backgroundView);
    }

    private File extraDir() {
        String extra = getIntent() == null ? null : getIntent().getStringExtra(EngineBoot.EXTRA_DIR);
        if (extra == null || extra.isEmpty()) {
            return null;
        }
        File dir = new File(extra);
        return dir.isDirectory() ? dir : null;
    }

    private void refreshSelected() {
        File dir = EngineBoot.pinnedGameDir(this);
        if (dir == null) {
            selectedView.setText(R.string.game_path_none);
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
            return;
        }
        String file = EngineBoot.pinnedStartupName(this);
        if (file == null || file.isEmpty()) {
            file = EngineBoot.autoStartupLabel(this, dir);
        }
        selectedView.setText(getString(R.string.game_path_selected, dir.getName() + " · " + file));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void goParent() {
        if (showingScanResults) {
            if (currentDir != null) {
                enterDir(currentDir);
            } else {
                showStorageRoots();
            }
            return;
        }
        if (currentDir == null) {
            return;
        }
        File parent = currentDir.getParentFile();
        if (parent == null || !parent.canRead()) {
            showStorageRoots();
            return;
        }
        enterDir(parent);
    }

    private void enterDir(File dir) {
        currentDir = dir;
        showingScanResults = false;
        EngineBoot.rememberBrowserDir(this, dir);
        loadDir(dir);
    }

    private void showStorageRoots() {
        rows.clear();
        for (File root : storageRoots()) {
            Row row = new Row();
            row.file = root;
            row.name = root.getAbsolutePath();
            row.meta = getString(R.string.file_browser_storage);
            row.storageRoot = true;
            row.game = GameScanner.isGameDirectory(root);
            rows.add(row);
        }
        currentDir = null;
        showingScanResults = false;
        pathView.setText("/");
        applyRows("storage-roots");
        parentBtn.setEnabled(false);
    }

    private ArrayList<File> storageRoots() {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        File primary = Environment.getExternalStorageDirectory();
        if (primary != null) {
            unique.add(primary.getAbsolutePath());
        }
        File[] dirs = getExternalFilesDirs(null);
        if (dirs != null) {
            for (File f : dirs) {
                if (f == null) {
                    continue;
                }
                String path = f.getAbsolutePath();
                int idx = path.indexOf("/Android/data");
                if (idx > 0) {
                    unique.add(path.substring(0, idx));
                }
            }
        }
        ArrayList<File> out = new ArrayList<>();
        for (String p : unique) {
            File f = new File(p);
            if (f.exists()) {
                out.add(f);
            }
        }
        return out;
    }

    private void loadDir(File dir) {
        showingScanResults = false;
        if (dir != null && dir.isDirectory()) {
            EngineBoot.rememberBrowserDir(this, dir);
        }
        rows.clear();
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            Arrays.sort(files, (a, b) -> {
                boolean ag = GameScanner.isGameDirectory(a);
                boolean bg = GameScanner.isGameDirectory(b);
                if (ag != bg) {
                    return ag ? -1 : 1;
                }
                boolean ad = a.isDirectory();
                boolean bd = b.isDirectory();
                if (ad != bd) {
                    return ad ? -1 : 1;
                }
                return a.getName().compareToIgnoreCase(b.getName());
            });
            for (File f : files) {
                if (f.getName().startsWith(".")) {
                    continue;
                }
                if (!f.isDirectory()) {
                    String n = f.getName().toLowerCase();
                    if (!(n.endsWith(".xp3")
                            || n.equals("startup.tjs") || n.equals("system.tjs")
                            || n.equals("nscript.dat") || n.equals("nscript.___")
                            || n.equals("0.txt") || n.equals("00.txt"))) {
                        continue;
                    }
                }
                if (f.isDirectory() && GameScanner.isGameDirectory(f)) {
                    rows.add(gameRow(f));
                    continue;
                }
                Row row = new Row();
                row.file = f;
                row.name = f.getName();
                if (f.isDirectory()) {
                    row.meta = getString(R.string.file_browser_folder);
                } else {
                    row.meta = getString(R.string.game_path_file);
                    row.pickFile = true;
                }
                rows.add(row);
            }
        }
        pathView.setText(dir == null ? "/" : dir.getAbsolutePath());
        applyRows("dir");
    }

    private void applyRows(String mode) {
        boolean empty = rows.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty && "scan".equals(mode)) {
            emptyView.setText(R.string.file_browser_no_games);
        } else if (empty) {
            emptyView.setText(R.string.file_browser_empty);
        }
        adapter.notifyDataSetChanged();
        parentBtn.setEnabled(currentDir != null || showingScanResults);
    }

    private void onRowClick(Row row) {
        if (row.file == null) {
            return;
        }
        if (row.pickFile) {
            File folder = currentDir != null ? currentDir : row.file.getParentFile();
            EngineBoot.setPinnedGame(this, folder, row.file.getName());
            Toast.makeText(this, R.string.game_path_saved, Toast.LENGTH_SHORT).show();
            refreshSelected();
            return;
        }
        if (row.game && row.file.isDirectory()) {
            confirmPin(row.file);
            return;
        }
        if (row.file.isDirectory()) {
            enterDir(row.file);
        }
    }

    private void useCurrentDir() {
        if (showingScanResults) {
            if (currentDir != null && GameScanner.isGameDirectory(currentDir)) {
                confirmPin(currentDir);
                return;
            }
            Toast.makeText(this, R.string.game_path_tap_listed, Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentDir == null) {
            Toast.makeText(this, R.string.game_path_need_browse, Toast.LENGTH_SHORT).show();
            return;
        }
        if (GameScanner.isBroadStorageRoot(currentDir)) {
            Toast.makeText(this, R.string.game_path_not_game, Toast.LENGTH_SHORT).show();
            return;
        }
        confirmPin(currentDir);
    }

    private void confirmPin(File dir) {
        if (dir == null || !dir.isDirectory()) {
            Toast.makeText(this, R.string.game_path_need_browse, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!EngineLaunch.inspect(dir).playable()) {
            if (GameScanner.looksLikeKrkrz(dir)) {
                Toast.makeText(this, R.string.game_path_krkrz, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, R.string.game_path_not_game, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        File startup = EngineBoot.pickStartupFile(this, dir);
        // #region agent log
        try {
            DebugAgentLog.send("F", "GamePathSettingsActivity.java:confirmPin", "confirm_pin",
                    new JSONObject()
                            .put("dir", dir.getAbsolutePath())
                            .put("isGame", GameScanner.isGameDirectory(dir))
                            .put("startup", startup == null ? JSONObject.NULL : startup.getAbsolutePath()));
        } catch (Throwable ignored) {
        }
        // #endregion
        if (startup == null) {
            Toast.makeText(this, R.string.game_path_not_game, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.game_path_confirm_title)
                .setMessage(getString(R.string.game_path_confirm_msg, dir.getName()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.msgbox_btn_ok, (d, w) -> pickStartupThenPin(dir))
                .show();
    }

    private void pickStartupThenPin(File dir) {
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<String> values = new ArrayList<>();
        labels.add(EngineBoot.autoStartupLabel(this, dir));
        values.add("");
        File[] files = dir.listFiles();
        if (files != null) {
            Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : files) {
                if (GameScanner.isPlayableGameFile(f)) {
                    labels.add(f.getName());
                    values.add(f.getName());
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.game_path_pick_file)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    EngineBoot.setPinnedGame(this, dir, values.get(which));
                    Toast.makeText(this, R.string.game_path_saved, Toast.LENGTH_SHORT).show();
                    refreshSelected();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void scanGames() {
        if (scanning) {
            return;
        }
        scanning = true;
        emptyView.setVisibility(View.VISIBLE);
        listView.setVisibility(View.GONE);
        emptyView.setText(R.string.file_browser_scanning);
        final File root = currentDir != null ? currentDir : Environment.getExternalStorageDirectory();
        if (root == null) {
            scanning = false;
            rows.clear();
            applyRows("scan");
            Toast.makeText(this, R.string.file_browser_no_games, Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            final ArrayList<File> games = GameScanner.scan(root);
            GameScanner.saveCache(GamePathSettingsActivity.this, games);
            runOnUiThread(() -> {
                scanning = false;
                if (isFinishing()) {
                    return;
                }
                showingScanResults = true;
                rows.clear();
                for (File g : games) {
                    rows.add(gameRow(g));
                }
                pathView.setText(getString(R.string.game_path_scan_found, games.size())
                        + " · " + root.getAbsolutePath());
                applyRows("scan");
                if (games.isEmpty()) {
                    Toast.makeText(this, R.string.file_browser_no_games, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this,
                            getString(R.string.game_path_scan_found, games.size()),
                            Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private Row gameRow(File dir) {
        Row row = new Row();
        row.file = dir;
        row.name = dir.getName();
        row.game = true;
        row.path = dir.getAbsolutePath();
        boolean ons = GameScanner.onscripterGameDir(dir) != null;
        row.meta = getString(ons ? R.string.file_browser_ons : R.string.file_browser_game)
                + " · " + getString(R.string.game_path_card_tap);
        return row;
    }

    private boolean isPinned(File dir) {
        File pinned = EngineBoot.pinnedGameDir(this);
        return dir != null && pinned != null
                && pinned.getAbsolutePath().equals(dir.getAbsolutePath());
    }

    private class RowAdapter extends BaseAdapter {
        private static final int TYPE_ROW = 0;
        private static final int TYPE_CARD = 1;
        private final LayoutInflater inflater = LayoutInflater.from(GamePathSettingsActivity.this);

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Row getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return getItem(position).game ? TYPE_CARD : TYPE_ROW;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = getItem(position);
            if (row.game) {
                if (convertView == null) {
                    convertView = inflater.inflate(R.layout.item_game_card, parent, false);
                }
                TextView name = convertView.findViewById(R.id.game_card_name);
                TextView meta = convertView.findViewById(R.id.game_card_meta);
                TextView path = convertView.findViewById(R.id.game_card_path);
                name.setText(row.name);
                meta.setText(row.meta);
                path.setText(row.path == null ? "" : row.path);
                boolean selected = isPinned(row.file);
                convertView.setBackgroundResource(
                        selected ? R.drawable.bg_game_card_selected : R.drawable.bg_game_card);
                name.setTextColor(selected ? 0xFFFFFFFF : 0xFF111111);
                meta.setTextColor(selected ? 0xFFFFFFFF : 0xFF222222);
                path.setTextColor(selected ? 0xFFFFFFFF : 0xFF333333);
                bindRowClick(convertView, row);
                return convertView;
            }
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_file_row, parent, false);
            }
            TextView name = convertView.findViewById(R.id.file_row_name);
            TextView meta = convertView.findViewById(R.id.file_row_meta);
            name.setText(row.name);
            meta.setText(row.meta);
            bindRowClick(convertView, row);
            return convertView;
        }

        private void bindRowClick(View view, Row row) {
            view.setClickable(true);
            view.setFocusable(true);
            view.setOnClickListener(v -> onRowClick(row));
        }
    }
}
