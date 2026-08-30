package org.tvp.kirikiri2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.onscripter.ONScripterView;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

public class EngineSettingsActivity extends Activity {

    private GlobalPreferenceStore store;
    private SharedPreferences onsPrefs;
    private LinearLayout list;
    private ScrollView scroll;
    private LayoutInflater inflater;
    private File settingsDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_engine_settings);
        ScreenFit.padLauncher(this);
        SettingsBackground.apply(findViewById(R.id.engine_settings_bg));
        store = GlobalPreferenceStore.load(this);
        onsPrefs = OnsHudPrefs.get(this);
        list = findViewById(R.id.engine_settings_list);
        scroll = findViewById(R.id.engine_settings_scroll);
        inflater = LayoutInflater.from(this);
        String dirPath = getIntent() == null ? null : getIntent().getStringExtra(EngineBoot.EXTRA_DIR);
        if (dirPath != null && !dirPath.isEmpty()) {
            File dir = new File(dirPath);
            if (dir.isDirectory()) {
                settingsDir = dir;
            }
        }
        findViewById(R.id.engine_settings_back).setOnClickListener(v -> finish());
        findViewById(R.id.engine_settings_about).setOnClickListener(v -> AboutApp.open(this));
        GestureNav.preferVerticalScroll(scroll);
        rebuild();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ScreenFit.requestInsets(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        persist();
    }

    private void persist() {
        try {
            store.save(this);
        } catch (Exception e) {
            Toast.makeText(this, R.string.engine_settings_save_fail, Toast.LENGTH_LONG).show();
        }
    }

    private void rebuild() {
        final int keepY = scroll == null ? 0 : scroll.getScrollY();
        list.removeAllViews();
        addInfo(getString(R.string.engine_settings_hint));
        addInfo(getString(R.string.engine_settings_saves_hint, GameSaves.hintPath()));
        addSection(R.string.engine_settings_krkr);
        addStartupFileRow();
        addToggle(R.string.pref_show_fps, "showfps", false);
        addChoice(R.string.pref_fps_limit, "fps_limit", "60",
                new String[]{"60", "45", "30", "15"},
                new String[]{"60", "45", "30", "15"});
        addToggle(R.string.pref_keep_screen, "keep_screen_alive", true);
        addToggle(R.string.pref_remember_path, "remember_last_path", true);
        addToggle(R.string.pref_hide_sys_btn, "hide_android_sys_btn", false);
        addSection(R.string.engine_settings_ons);
        addOnsToggle(R.string.ons_hud_outline, OnsHudPrefs.KEY_OUTLINE, true);
        addOnsToggle(R.string.ons_hud_hq_audio, OnsHudPrefs.KEY_HQ_AUDIO, true);
        addOnsToggle(R.string.ons_hud_always_rails, OnsHudPrefs.KEY_ALWAYS_RAILS, true);
        addOnsWindowMode();
        addOnsFontAuto();
        addOnsFontScale();
        addInfo(getString(R.string.engine_settings_ons_hint));
        addSection(R.string.about_settings);
        View aboutRow = addRow(getString(R.string.about_version_label), AboutApp.versionName(this));
        aboutRow.setOnClickListener(v -> AboutApp.open(this));
        if (scroll != null) {
            scroll.post(() -> scroll.scrollTo(0, keepY));
        }
    }

    private void addSection(int title) {
        TextView header = (TextView) inflater.inflate(R.layout.item_engine_section, list, false);
        header.setText(title);
        list.addView(header);
    }

    private void addOnsToggle(int title, String key, boolean def) {
        boolean on = onsPrefs.getBoolean(key, def);
        View row = addRow(getString(title), on ? getString(R.string.pref_on) : getString(R.string.pref_off));
        row.setOnClickListener(v -> {
            onsPrefs.edit().putBoolean(key, !onsPrefs.getBoolean(key, def)).apply();
            rebuild();
        });
    }

    private void addOnsWindowMode() {
        int mode = OnsHudPrefs.scaleMode(this);
        String shown = getString(R.string.ons_hud_window_fit);
        if (mode == ONScripterView.SCALE_CROP) {
            shown = getString(R.string.ons_hud_window_crop);
        } else if (mode == ONScripterView.SCALE_STRETCH) {
            shown = getString(R.string.ons_hud_window_stretch);
        }
        View row = addRow(getString(R.string.ons_hud_window_mode), shown);
        final String[] labels = {
                getString(R.string.ons_hud_window_fit),
                getString(R.string.ons_hud_window_crop),
                getString(R.string.ons_hud_window_stretch)
        };
        final int[] values = {
                ONScripterView.SCALE_FIT,
                ONScripterView.SCALE_CROP,
                ONScripterView.SCALE_STRETCH
        };
        row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.ons_hud_window_mode)
                .setItems(labels, (d, which) -> {
                    onsPrefs.edit().putInt(OnsHudPrefs.KEY_SCALE_MODE, values[which]).apply();
                    rebuild();
                })
                .show());
    }

    private void addOnsFontAuto() {
        boolean on = OnsHudPrefs.fontAuto(this);
        View row = addRow(getString(R.string.ons_hud_font_auto),
                on ? getString(R.string.pref_on) : getString(R.string.pref_off));
        row.setOnClickListener(v -> {
            OnsHudPrefs.setFontAuto(this, !OnsHudPrefs.fontAuto(this));
            rebuild();
        });
    }

    private void addOnsFontScale() {
        float scale = OnsHudPrefs.fontScale(this);
        String shown;
        if (OnsHudPrefs.fontAuto(this)) {
            shown = getString(R.string.ons_hud_font_auto_value, Math.round(scale * 100));
        } else {
            shown = String.format(Locale.US, "%d%%", Math.round(scale * 100));
        }
        View row = addRow(getString(R.string.ons_hud_font_scale_title), shown);
        row.setOnClickListener(v -> {
            SeekBar bar = new SeekBar(this);
            bar.setMax(300);
            int progress = Math.round((OnsHudPrefs.fontScale(this) - 0.5f) * 100f);
            bar.setProgress(Math.max(0, Math.min(300, progress)));
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            box.setPadding(pad, pad, pad, pad);
            TextView hint = new TextView(this);
            hint.setText(R.string.ons_hud_font_auto_hint);
            hint.setPadding(0, 0, 0, pad);
            box.addView(hint);
            box.addView(bar);
            new AlertDialog.Builder(this)
                    .setTitle(R.string.ons_hud_font_scale_title)
                    .setView(box)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        onsPrefs.edit()
                                .putBoolean(OnsHudPrefs.KEY_FONT_AUTO, false)
                                .putFloat(OnsHudPrefs.KEY_FONT_SCALE,
                                        0.5f + bar.getProgress() / 100f)
                                .apply();
                        rebuild();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private File gameDir() {
        if (settingsDir != null) {
            return settingsDir;
        }
        return EngineBoot.pinnedGameDir(this);
    }

    private void addKeyMapRow() {
        int n = store.keyMaps.size();
        String shown;
        if (n == 0) {
            shown = getString(R.string.pref_keymap_empty);
        } else {
            StringBuilder sb = new StringBuilder(getString(R.string.pref_keymap_count, n));
            sb.append("  ");
            for (int i = 0; i < store.keyMaps.size(); i++) {
                int[] km = store.keyMaps.get(i);
                if (i > 0) {
                    sb.append(" · ");
                }
                sb.append(keyName(km[0])).append("→").append(vkName(km[1]));
            }
            shown = sb.toString();
        }
        View row = addRow(getString(R.string.pref_keymap), shown);
        row.setOnClickListener(v -> showKeyMapMenu());
    }

    private void showKeyMapMenu() {
        ArrayList<String> labels = new ArrayList<>();
        labels.add(getString(R.string.pref_keymap_add));
        for (int[] km : store.keyMaps) {
            labels.add(keyName(km[0]) + "  →  " + vkName(km[1]));
        }
        if (!store.keyMaps.isEmpty()) {
            labels.add(getString(R.string.pref_keymap_clear));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.pref_keymap)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        captureAndroidKey();
                        return;
                    }
                    if (!store.keyMaps.isEmpty() && which == labels.size() - 1) {
                        store.keyMaps.clear();
                        persist();
                        rebuild();
                        return;
                    }
                    int idx = which - 1;
                    if (idx >= 0 && idx < store.keyMaps.size()) {
                        final int removeAt = idx;
                        new AlertDialog.Builder(this)
                                .setTitle(R.string.pref_keymap_delete)
                                .setMessage(keyName(store.keyMaps.get(idx)[0]) + " → "
                                        + vkName(store.keyMaps.get(idx)[1]))
                                .setPositiveButton(android.R.string.ok, (d2, w) -> {
                                    store.keyMaps.remove(removeAt);
                                    persist();
                                    rebuild();
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void captureAndroidKey() {
        TextView hint = new TextView(this);
        hint.setText(R.string.pref_keymap_capture);
        hint.setPadding(48, 48, 48, 48);
        hint.setFocusable(true);
        hint.setFocusableInTouchMode(true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.pref_keymap_add)
                .setView(hint)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) {
                return false;
            }
            dialog.dismiss();
            pickVk(keyCode);
            return true;
        });
        dialog.setOnShowListener(d -> hint.requestFocus());
        dialog.show();
    }

    private void pickVk(int androidKey) {
        final int[] vks = {13, 27, 32, 37, 38, 39, 40, 33, 34};
        final String[] labels = {
                getString(R.string.pref_keymap_vk_enter),
                getString(R.string.pref_keymap_vk_esc),
                getString(R.string.pref_keymap_vk_space),
                getString(R.string.pref_keymap_vk_left),
                getString(R.string.pref_keymap_vk_up),
                getString(R.string.pref_keymap_vk_right),
                getString(R.string.pref_keymap_vk_down),
                getString(R.string.pref_keymap_vk_prior),
                getString(R.string.pref_keymap_vk_next)
        };
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.pref_keymap_action) + "  " + keyName(androidKey))
                .setItems(labels, (d, which) -> {
                    int vk = vks[which];
                    for (int i = store.keyMaps.size() - 1; i >= 0; i--) {
                        if (store.keyMaps.get(i)[0] == androidKey) {
                            store.keyMaps.remove(i);
                        }
                    }
                    store.keyMaps.add(new int[]{androidKey, vk});
                    persist();
                    rebuild();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static String keyName(int code) {
        String raw = KeyEvent.keyCodeToString(code);
        if (raw != null && raw.startsWith("KEYCODE_")) {
            return raw.substring(8);
        }
        return String.valueOf(code);
    }

    private String vkName(int vk) {
        switch (vk) {
            case 13:
                return getString(R.string.pref_keymap_vk_enter);
            case 27:
                return getString(R.string.pref_keymap_vk_esc);
            case 32:
                return getString(R.string.pref_keymap_vk_space);
            case 37:
                return getString(R.string.pref_keymap_vk_left);
            case 38:
                return getString(R.string.pref_keymap_vk_up);
            case 39:
                return getString(R.string.pref_keymap_vk_right);
            case 40:
                return getString(R.string.pref_keymap_vk_down);
            case 33:
                return getString(R.string.pref_keymap_vk_prior);
            case 34:
                return getString(R.string.pref_keymap_vk_next);
            default:
                return "VK " + vk;
        }
    }

    private void addXp3Row() {
        File dir = gameDir();
        ArrayList<File> xp3s = new ArrayList<>();
        File[] listed = dir == null ? null : dir.listFiles();
        if (listed != null) {
            Arrays.sort(listed, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : listed) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".xp3")
                        && GameScanner.isPlayableGameFile(f)) {
                    xp3s.add(f);
                }
            }
        }
        String shown = xp3s.isEmpty()
                ? getString(R.string.pref_xp3_none)
                : getString(R.string.pref_xp3_hint);
        if (!xp3s.isEmpty()) {
            shown = xp3s.size() + "  ·  " + getString(R.string.pref_xp3_hint);
        }
        View row = addRow(getString(R.string.pref_xp3_tools), shown);
        row.setOnClickListener(v -> {
            if (xp3s.isEmpty()) {
                Toast.makeText(this, R.string.pref_xp3_none, Toast.LENGTH_SHORT).show();
                return;
            }
            String[] names = new String[xp3s.size()];
            for (int i = 0; i < xp3s.size(); i++) {
                names[i] = xp3s.get(i).getName();
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.pref_xp3_tools)
                    .setItems(names, (d, which) -> {
                        File chosen = xp3s.get(which);
                        File folder = chosen.getParentFile();
                        EngineBoot.setStartupFile(this, folder, chosen);
                        Toast.makeText(this, getString(R.string.pref_startup_set, chosen.getName()),
                                Toast.LENGTH_SHORT).show();
                        rebuild();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private void addStartupFileRow() {
        String shown;
        if (settingsDir != null) {
            String name = EngineBoot.getStartupFileName(this, settingsDir);
            shown = (name == null || name.isEmpty())
                    ? getString(R.string.pref_startup_auto)
                    : name;
        } else {
            String global = EngineBoot.getGlobalStartupFileName(this);
            shown = global.isEmpty() ? getString(R.string.pref_startup_auto) : global;
        }
        View row = addRow(getString(R.string.pref_startup_file), shown);
        row.setOnClickListener(v -> showStartupPicker());
    }

    private void showStartupPicker() {
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<File> files = new ArrayList<>();
        labels.add(getString(R.string.pref_startup_auto));
        files.add(null);
        if (settingsDir != null) {
            File[] listed = settingsDir.listFiles();
            if (listed != null) {
                Arrays.sort(listed, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File f : listed) {
                    if (f.isFile() && GameScanner.isPlayableGameFile(f)) {
                        labels.add(f.getName());
                        files.add(f);
                    }
                }
            }
        }
        labels.add(getString(R.string.pref_startup_manual));
        files.add(new File(""));
        new AlertDialog.Builder(this)
                .setTitle(R.string.pref_startup_file)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    File chosen = files.get(which);
                    if (which == 0) {
                        if (settingsDir != null) {
                            EngineBoot.setStartupFileName(this, settingsDir, "");
                        } else {
                            EngineBoot.setGlobalStartupFileName(this, "");
                        }
                        rebuild();
                        return;
                    }
                    if (chosen != null && chosen.getPath().isEmpty()) {
                        askStartupName();
                        return;
                    }
                    if (settingsDir != null) {
                        EngineBoot.setStartupFile(this, settingsDir, chosen);
                    } else if (chosen != null) {
                        EngineBoot.setGlobalStartupFileName(this, chosen.getName());
                    }
                    // #region agent log
                    try {
                        DebugAgentLog.send("B", "EngineSettingsActivity.java:showStartupPicker", "engine_settings_pick",
                                new JSONObject()
                                        .put("settingsDir", settingsDir == null ? JSONObject.NULL : settingsDir.getAbsolutePath())
                                        .put("chosen", chosen == null ? JSONObject.NULL : chosen.getName())
                                        .put("pinnedAfter", EngineBoot.pinnedStartupName(this)));
                    } catch (Throwable ignored) {
                    }
                    // #endregion
                    rebuild();
                })
                .show();
    }

    private void askStartupName() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("data.xp3 / startup.tjs / 0.txt");
        String current = settingsDir != null
                ? EngineBoot.getStartupFileName(this, settingsDir)
                : EngineBoot.getGlobalStartupFileName(this);
        input.setText(current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.pref_startup_file)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (settingsDir != null) {
                        EngineBoot.setStartupFileName(this, settingsDir, name);
                    } else {
                        EngineBoot.setGlobalStartupFileName(this, name);
                    }
                    rebuild();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void addToggle(int title, String key, boolean def) {
        boolean on = store.getBool(key, def);
        View row = addRow(getString(title), on ? getString(R.string.pref_on) : getString(R.string.pref_off));
        row.setOnClickListener(v -> {
            boolean next = !store.getBool(key, def);
            store.putBool(key, next);
            persist();
            rebuild();
        });
    }

    private void addChoice(int title, String key, String def, String[] labels, String[] values) {
        String cur = store.get(key, def);
        String shown = cur;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(cur)) {
                shown = labels[i];
                break;
            }
        }
        View row = addRow(getString(title), shown);
        row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (d, which) -> {
                    store.put(key, values[which]);
                    persist();
                    rebuild();
                })
                .show());
    }

    private void addText(int title, String key, String def) {
        String cur = store.get(key, def);
        View row = addRow(getString(title), cur.isEmpty() ? getString(R.string.pref_empty) : cur);
        row.setOnClickListener(v -> {
            EditText input = new EditText(this);
            input.setInputType(InputType.TYPE_CLASS_TEXT);
            input.setText(store.get(key, def));
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setView(input)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        store.put(key, input.getText().toString().trim());
                        persist();
                        rebuild();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private void addSlider(int title, String key, float def) {
        float cur = store.getFloat(key, def);
        View row = addRow(getString(title), String.format(Locale.US, "%d%%", Math.round(cur * 100)));
        row.setOnClickListener(v -> {
            SeekBar bar = new SeekBar(this);
            bar.setMax(100);
            bar.setProgress(Math.max(0, Math.min(100, Math.round(store.getFloat(key, def) * 100))));
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            box.setPadding(pad, pad, pad, pad);
            box.addView(bar);
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setView(box)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        store.putFloat(key, bar.getProgress() / 100f);
                        persist();
                        rebuild();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private void addInfo(String text) {
        View row = addRow(text, "");
        row.setClickable(false);
        row.setFocusable(false);
        row.setBackground(null);
    }

    private View addRow(String title, String value) {
        View row = inflater.inflate(R.layout.item_engine_setting, list, false);
        ((TextView) row.findViewById(R.id.engine_setting_title)).setText(title);
        TextView valueView = row.findViewById(R.id.engine_setting_value);
        valueView.setText(value);
        valueView.setVisibility(value == null || value.isEmpty() ? View.GONE : View.VISIBLE);
        list.addView(row);
        return row;
    }
}
