package org.tvp.kirikiri2;

/**
 * Identities of the two native engines.
 * App {@code 1.4.3.avn} is the Youming shell, not a new Kirikiri kernel.
 *
 * Kirikiroid2 official last release is still 1.3.9 (2018-07-10, zeas2).
 * Community APKs named 1.4.x (Yuri / 2468785842/krkr2) are other projects
 * and cannot replace libgame in this tree.
 *
 * ONScripter in this tree is Ogapee 20230825 + Android GBK/font patches.
 * Official Ogapee later published 20240906; that is not this binary.
 */
final class EngineVersions {

    static final String KRKR = "1.3.9";
    static final String KRKR_YEAR = "2018";
    static final String ONS = "20230825";
    static final String ONS_NS = "2.96";
    static final String ONS_UPSTREAM = "20240906";

    private EngineVersions() {
    }
}
