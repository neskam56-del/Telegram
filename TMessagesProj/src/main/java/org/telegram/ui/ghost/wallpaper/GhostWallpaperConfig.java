package org.telegram.ui.ghost.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Настройки «Фон и глубина» Ghostgram: свои обои и эффект глубины отдельно
 * для профиля, настроек и нижней панели (Dock).
 *
 * Все ключи — в отдельном приватном файле настроек, ключи основного клиента
 * не затрагиваются. Чтение дешёвое: значения кэшируются самим SharedPreferences.
 */
public final class GhostWallpaperConfig {

    public static final String TARGET_PROFILE = "profile";
    public static final String TARGET_SETTINGS = "settings";
    public static final String TARGET_DOCK = "dock";

    public static final String[] ALL_TARGETS = {
            TARGET_PROFILE, TARGET_SETTINGS, TARGET_DOCK
    };

    private static final String PREFS_NAME = "ghost_wallpaper_preferences";

    private final SharedPreferences prefs;

    public GhostWallpaperConfig(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences preferences() {
        return prefs;
    }

    public static boolean isValidTarget(String target) {
        if (target == null) {
            return false;
        }
        for (String known : ALL_TARGETS) {
            if (known.equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** Свои обои для экрана включены. */
    public boolean wallpaperEnabled(String target) {
        return isValidTarget(target) && prefs.getBoolean("wallpaper_" + target, false);
    }

    public void setWallpaperEnabled(String target, boolean value) {
        if (!isValidTarget(target)) {
            return;
        }
        prefs.edit().putBoolean("wallpaper_" + target, value).apply();
    }

    /** Эффект глубины: общий выключатель (главный). */
    public boolean depthGlobal() {
        return prefs.getBoolean("depth_global", true);
    }

    public void setDepthGlobal(boolean value) {
        prefs.edit().putBoolean("depth_global", value).apply();
    }

    /** Эффект глубины для конкретного экрана (с учётом общего выключателя). */
    public boolean depthEnabled(String target) {
        return isValidTarget(target) && depthGlobal()
                && prefs.getBoolean("depth_" + target, true);
    }

    /** Только собственный флаг экрана, без общего выключателя (для UI настроек). */
    public boolean depthEnabledOwn(String target) {
        return isValidTarget(target) && prefs.getBoolean("depth_" + target, true);
    }

    public void setDepthEnabled(String target, boolean value) {
        if (!isValidTarget(target)) {
            return;
        }
        prefs.edit().putBoolean("depth_" + target, value).apply();
    }

    /** Сила эффекта 0..100 (по умолчанию 50). */
    public int depthStrength() {
        return clamp(prefs.getInt("depth_strength", 50), 0, 100);
    }

    public void setDepthStrength(int value) {
        prefs.edit().putInt("depth_strength", clamp(value, 0, 100)).apply();
    }

    public boolean depthInverted() {
        return prefs.getBoolean("depth_inverted", false);
    }

    public void setDepthInverted(boolean value) {
        prefs.edit().putBoolean("depth_inverted", value).apply();
    }

    /** Затемнение 0..80 процентов, чтобы текст читался. */
    public int dim(String target) {
        return clamp(prefs.getInt("dim_" + target, 30), 0, 80);
    }

    public void setDim(String target, int value) {
        if (!isValidTarget(target)) {
            return;
        }
        prefs.edit().putInt("dim_" + target, clamp(value, 0, 80)).apply();
    }

    /** Меняется при каждой смене картинки, чтобы экраны перезагрузили обои. */
    public int revision(String target) {
        return prefs.getInt("rev_" + target, 0);
    }

    public void bumpRevision(String target) {
        if (!isValidTarget(target)) {
            return;
        }
        prefs.edit().putInt("rev_" + target, revision(target) + 1).apply();
    }

    public void resetTarget(String target) {
        if (!isValidTarget(target)) {
            return;
        }
        prefs.edit()
                .remove("wallpaper_" + target)
                .remove("depth_" + target)
                .remove("dim_" + target)
                .apply();
        bumpRevision(target);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
