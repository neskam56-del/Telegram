package org.telegram.ui.ghost.design;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

/** Reads the real installed APK version instead of hardcoding it in UI. */
public final class GhostVersion {

    private GhostVersion() {}

    public static PackageInfo getPackageInfo(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException("Unable to read installed package", e);
        }
    }

    public static String getName(Context context) {
        PackageInfo info = getPackageInfo(context);
        return info.versionName != null ? info.versionName : "—";
    }

    public static long getCode(Context context) {
        PackageInfo info = getPackageInfo(context);
        if (Build.VERSION.SDK_INT >= 28) {
            return info.getLongVersionCode();
        }
        return info.versionCode;
    }

    public static String getFullVersion(Context context) {
        return "Версия " + getName(context) + " · " + getCode(context);
    }
}
