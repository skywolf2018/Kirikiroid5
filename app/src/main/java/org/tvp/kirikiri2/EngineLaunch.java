package org.tvp.kirikiri2;

import java.io.File;

/**
 * Single classification of a folder or file: ONS, Kirikiri, both, or not a game.
 * Launch paths must go through this so the two engines never share a leftover path.
 */
final class EngineLaunch {

    enum Kind {
        NONE,
        ONS,
        KRKR,
        BOTH
    }

    final Kind kind;
    final File folder;
    final File onsDir;
    final File krkrTarget;

    private EngineLaunch(Kind kind, File folder, File onsDir, File krkrTarget) {
        this.kind = kind;
        this.folder = folder;
        this.onsDir = onsDir;
        this.krkrTarget = krkrTarget;
    }

    static EngineLaunch none() {
        return new EngineLaunch(Kind.NONE, null, null, null);
    }

    static EngineLaunch inspect(File any) {
        if (any == null) {
            return none();
        }
        File folder;
        if (any.isDirectory()) {
            folder = any;
        } else if (any.isFile()) {
            folder = any.getParentFile();
        } else {
            return none();
        }
        if (folder == null || !folder.isDirectory() || GameScanner.isBroadStorageRoot(folder)) {
            return none();
        }
        File ons = GameScanner.onscripterGameDir(folder);
        File krkr = GameScanner.kirikiriLaunchTarget(folder);
        if (ons != null && krkr != null) {
            return new EngineLaunch(Kind.BOTH, folder, ons, krkr);
        }
        if (ons != null) {
            return new EngineLaunch(Kind.ONS, folder, ons, null);
        }
        if (krkr != null) {
            return new EngineLaunch(Kind.KRKR, folder, null, krkr);
        }
        return none();
    }

    boolean playable() {
        return kind != Kind.NONE;
    }

    boolean canOns() {
        return onsDir != null;
    }

    boolean canKrkr() {
        return krkrTarget != null;
    }
}
