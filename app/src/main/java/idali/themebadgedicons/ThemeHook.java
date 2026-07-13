package idali.themebadgedicons;

import android.os.Build;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * ThemeBadgedIcons — entry point (registered in assets/xposed_init).
 *
 * Purpose: force the launcher's icon-theming (monochrome/themed icons) to apply
 * to BADGED shortcut icons too — contact shortcuts, cloned/work-profile icons,
 * app-shortcut icons, etc. By default (Android 12+/16) the launcher tags those
 * as "file drawables" via SourceHint and SKIPS theming them, so they stay full
 * color while everything else is themed. This module removes that skip signal.
 *
 * It does NOT remove the badge — the badge stays; the underlying icon simply
 * gets themed like the rest of your icons.
 *
 * Scoped to the launcher process only (LSPosed scope + this gate). Purely runtime
 * method hooks, so it never conflicts with a ROM's Iconify/overlay theming
 * (different layer: Xposed = runtime methods, overlays = resources).
 */
public class ThemeHook implements IXposedHookLoadPackage {

    public static final String TAG = "ThemeBadgedIcons";

    private static final String[] KNOWN_LAUNCHERS = {
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.hihonor.android.launcher",
        "com.huawei.android.launcher",
        "com.samsung.android.launcher",
        "com.sec.android.app.launcher",
        "net.oneplus.launcher",
        "com.teslacoilsw.launcher",
        "com.microsoft.launcher",
        "com.lge.launcher2",
        "com.sonymobile.home",
        "com.motorola.launcher3",
    };

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        if (!lp.isFirstApplication) return;

        boolean isLauncher = false;
        for (String pkg : KNOWN_LAUNCHERS) {
            if (pkg.equals(lp.packageName)) { isLauncher = true; break; }
        }
        if (!isLauncher) return;

        XposedBridge.log("[" + TAG + "] Loaded launcher " + lp.packageName
                + " (SDK " + Build.VERSION.SDK_INT + ") — applying badged-icon theming hooks");
        try {
            BadgeThemer.hook(lp);
        } catch (Throwable t) {
            XposedBridge.log("[" + TAG + "] BadgeThemer failed: " + t.getMessage());
        }
    }
}
