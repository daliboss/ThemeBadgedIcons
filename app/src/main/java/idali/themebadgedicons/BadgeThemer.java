package idali.themebadgedicons;

import android.os.Build;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Forces launcher icon-theming onto badged / file-drawable shortcut icons.
 *
 * How it works (verified by disassembling the device's own launcher,
 * Launcher3QuickStep / Android 16 / SDK 36):
 *
 *   When the launcher builds a shortcut icon it calls
 *       IconOptions.setSourceHint(SourceHint)
 *   SourceHint carries the original app's ComponentKey AND an `isFileDrawable`
 *   flag. Later, MonoIconThemeController.createThemedBitmap(..., SourceHint) reads
 *   that flag:
 *
 *       if (sourceHint != null) isFileDrawable = sourceHint.isFileDrawable();
 *       getMonochromeDrawable(..., isFileDrawable);   // isFileDrawable => skip theming
 *
 *   Badged shortcut icons (contacts, cloned/work icons, app shortcuts) are raw
 *   file/bitmap drawables, so isFileDrawable == true and the theme controller
 *   BAILS OUT of the monochrome/themed path — leaving those icons unthemed while
 *   the badge itself still gets themed.
 *
 *   By nulling SourceHint here, isFileDrawable defaults to false, so the launcher
 *   runs the icon through the normal themed path. Result: badged icons get themed
 *   too. The badge is NOT removed — it's drawn separately, afterwards.
 *
 * Scoped to the launcher only. Purely runtime hooks (no overlays), so it coexists
 * with a ROM's built-in Iconify overlay theming.
 */
public class BadgeThemer {

    public static void hook(XC_LoadPackage.LoadPackageParam lp) {
        safe(lp, BadgeThemer::hookSetSourceHint);
    }

    private static void safe(XC_LoadPackage.LoadPackageParam lp,
                             java.util.function.Consumer<XC_LoadPackage.LoadPackageParam> fn) {
        try {
            fn.accept(lp);
        } catch (Throwable t) {
            XposedBridge.log("[" + ThemeHook.TAG + "] " + fn + " crashed: " + t);
        }
    }

    /**
     * Null out IconOptions.setSourceHint's argument so badged/file-drawable icons
     * are no longer flagged as un-themeable, and get themed like everything else.
     */
    private static void hookSetSourceHint(XC_LoadPackage.LoadPackageParam lp) {
        String[] iconOptionsClasses = {
            "com.android.launcher3.icons.BaseIconFactory$IconOptions",
            "android.util.BaseIconFactory$IconOptions",
            "android.content.pm.BaseIconFactory$IconOptions",
        };
        for (String name : iconOptionsClasses) {
            Class<?> iconOptions = XposedHelpers.findClassIfExists(name, lp.classLoader);
            if (iconOptions == null) continue;

            for (java.lang.reflect.Method m : iconOptions.getDeclaredMethods()) {
                if (!"setSourceHint".equals(m.getName())) continue;
                if (m.getParameterTypes().length != 1) continue;
                hookMethod(iconOptions, "setSourceHint", m.getParameterTypes(),
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                // Drop the SourceHint => isFileDrawable defaults to
                                // false => icon takes the themed path.
                                param.args[0] = null;
                            }
                        });
            }
            XposedBridge.log("[" + ThemeHook.TAG + "] Hooked " + name
                    + ".setSourceHint (force-theme badged icons)");
            return;
        }
        XposedBridge.log("[" + ThemeHook.TAG + "] IconOptions.setSourceHint NOT FOUND in "
                + lp.packageName + " (SDK " + Build.VERSION.SDK_INT + ")");
    }

    /** Flatten paramTypes into findAndHookMethod's varargs (Xposed quirk). */
    private static void hookMethod(Class<?> cls, String methodName,
                                   Class<?>[] paramTypes, Object callback) {
        Object[] args = new Object[paramTypes.length + 1];
        System.arraycopy(paramTypes, 0, args, 0, paramTypes.length);
        args[paramTypes.length] = callback;
        XposedHelpers.findAndHookMethod(cls, methodName, args);
    }
}
