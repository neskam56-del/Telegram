package org.telegram.ui.ghost.island;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ghost.design.GhostUI;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Настройки Ghost Island. Хранятся в отдельном SharedPreferences ("ghost_island_ui"),
 * чтобы не смешиваться с ghostgram_config. Экспортируются/импортируются только
 * параметры внешнего вида и жестов; функциональные переключатели и приватность
 * в экспорт не попадают.
 */
public class GhostIslandConfig {

    public interface Listener {
        void onGhostIslandConfigChanged();
    }

    private static final String PREFS_NAME = "ghost_island_ui";

    // ===== форма компактной капсулы (совместимость с прошлой версией) =====
    public static final int STYLE_COMPACT = 0;
    public static final int STYLE_EXPANDED = 1;
    public static final int STYLE_MINIMAL = 2;

    // ===== визуальные стили =====
    public static final int VISUAL_GHOST = 0;
    public static final int VISUAL_PURE_BLACK = 1;
    public static final int VISUAL_GLASS = 2;
    public static final int VISUAL_ADAPTIVE = 3;
    public static final int VISUAL_NEON = 4;
    public static final int VISUAL_CUSTOM = 5;

    public static final String[] VISUAL_STYLE_NAMES = {
            "Ghost", "Pure Black", "Liquid Glass", "Adaptive", "Neon", "Custom"
    };

    public static final int POSITION_TOP = 0;
    public static final int POSITION_BOTTOM = 1;
    public static final int POSITION_CUSTOM = 2;

    public static final int GRAVITY_START = 0;
    public static final int GRAVITY_CENTER = 1;
    public static final int GRAVITY_END = 2;

    public static final int ACCENT_CATEGORY = 0;
    public static final int ACCENT_CUSTOM = 1;

    // ===== действия жестов =====
    public static final int ACTION_NONE = 0;
    public static final int ACTION_TOGGLE = 1;
    public static final int ACTION_DISMISS = 2;
    public static final int ACTION_OPEN = 3;
    public static final int ACTION_PRIMARY = 4;
    public static final int ACTION_SETTINGS = 5;
    public static final int ACTION_MUTE = 6;
    public static final int ACTION_SPEAKER = 7;
    public static final int ACTION_END_CALL = 8;
    public static final int ACTION_CANCEL = 9;
    public static final int ACTION_INSTALL = 10;
    public static final int ACTION_PAUSE_RECORD = 11;
    public static final int ACTION_STOP_RECORD = 12;
    public static final int ACTION_SKIP = 13;
    public static final int ACTION_SKIP_BACK = 14;
    public static final int ACTION_PREV_EVENT = 15;
    public static final int ACTION_NEXT_EVENT = 16;
    public static final int ACTION_EXPAND = 17;
    public static final int ACTION_COLLAPSE = 18;
    public static final int ACTION_LAST = ACTION_COLLAPSE;

    public static final String[] ACTION_NAMES = {
            "Ничего", "Развернуть / свернуть", "Скрыть событие", "Открыть экран",
            "Основное действие", "Настройки острова", "Микрофон вкл/выкл", "Динамик",
            "Завершить звонок", "Отменить передачу", "Установить обновление",
            "Пауза записи", "Остановить запись", "Следующий трек", "Предыдущий трек",
            "Предыдущее событие", "Следующее событие", "Развернуть", "Свернуть"
    };

    // ===== категории (битовая маска) =====
    public static final int CAT_MUSIC = 1;
    public static final int CAT_DOWNLOAD = 2;
    public static final int CAT_UPLOAD = 4;
    public static final int CAT_CALL = 8;
    public static final int CAT_RECORDING = 16;
    public static final int CAT_CONNECTION = 32;
    public static final int CAT_UPDATE = 64;
    public static final int CAT_APK_DOWNLOAD = 128;
    public static final int CAT_ALL = CAT_MUSIC | CAT_DOWNLOAD | CAT_UPLOAD | CAT_CALL
            | CAT_RECORDING | CAT_CONNECTION | CAT_UPDATE | CAT_APK_DOWNLOAD;

    public static final String[] CATEGORY_KEYS = {
            "music", "download", "upload", "call", "recording", "connection", "update", "apk_download"
    };
    public static final int[] CATEGORY_BITS = {
            CAT_MUSIC, CAT_DOWNLOAD, CAT_UPLOAD, CAT_CALL, CAT_RECORDING,
            CAT_CONNECTION, CAT_UPDATE, CAT_APK_DOWNLOAD
    };
    public static final String[] CATEGORY_NAMES = {
            "Музыка", "Загрузка файлов", "Отправка файлов", "Звонок",
            "Запись голоса", "Соединение", "Обновление Ghostgram", "Скачивание APK"
    };
    public static final String[] CATEGORY_ICON_KEYS = {
            "music", "download", "upload", "call", "recording", "connection", "update", "apk_download"
    };

    // ===== анимации =====
    public static final int ANIM_SMOOTH = 0;
    public static final int ANIM_SPRING = 1;
    public static final int ANIM_ELASTIC = 2;
    public static final int ANIM_FADE = 3;
    public static final int ANIM_SCALE = 4;
    public static final int ANIM_MORPH = 5;
    public static final int ANIM_NONE = 6;
    public static final String[] ANIM_NAMES = {
            "Ghost Smooth", "Spring", "Elastic", "Fade", "Scale", "Morph", "Без анимаций"
    };

    // ===== функциональные (не экспортируются) =====
    public static boolean enabled = true;
    public static int categories = CAT_ALL;
    public static boolean maskSensitive = false;
    public static boolean hideInSecureScreens = true;
    public static boolean hideWithKeyboard = true;
    public static boolean liftWithKeyboard = false;
    public static boolean hideOnCallScreen = true;
    public static boolean showWhileLocked = false;
    public static boolean hideOnScreenCapture = false;
    public static int transientDurationMs = 4500;
    public static boolean autoExpandOnCritical = true;
    public static boolean collapseWhenIdle = true;
    public static int collapseDelayMs = 6000;
    public static boolean multipleEvents = true;
    public static int minDownloadSizeMb = 1;
    public static boolean dragToMove = false;
    public static boolean vibration = true;
    public static boolean privacyHideName = false;
    public static boolean privacyHideAvatar = false;
    public static boolean privacyHideFileName = false;
    public static boolean privacyHideTrack = false;

    // ===== внешний вид (экспортируются) =====
    public static int visualStyle = VISUAL_GHOST;
    public static int style = STYLE_COMPACT;
    public static int position = POSITION_TOP;
    public static int gravity = GRAVITY_CENTER;
    public static int widthPercent = 100;
    public static int cornerRadiusDp = 28;
    public static int scalePercent = 100;
    public static int textScalePercent = 100;
    public static int textSizeScalePercent = 100;
    public static int marginTopDp = 8;
    public static int marginBottomDp = 12;
    public static int sideMarginDp = 14;
    public static int horizontalOffsetDp = 0;
    public static int customPositionX = 50;
    public static int customPositionY = 8;
    public static int accentMode = ACCENT_CUSTOM;
    public static int accentColor = 0xFFB6A5FF;
    public static int fillColor = 0xFF0E0E16;
    public static int fillPercent = 88;
    public static int blurPercent = 50;
    public static int textColor = 0xFFF5F4FA;
    public static int secondaryTextColor = 0xFFA6A4BA;
    public static int iconColor = 0xFFB6A5FF;
    public static int borderColor = 0xFFB6A5FF;
    public static int borderWidthDp = 1;
    public static int borderAlpha = 15;
    public static int progressColor = 0xFFB6A5FF;
    public static int equalizerColor = 0xFFB6A5FF;
    public static boolean border = true;
    public static boolean highlight = true;
    public static boolean shadow = true;
    public static int shadowSizeDp = 6;
    public static boolean glow = false;
    public static int glowStrengthPercent = 50;
    public static boolean adaptiveColors = false;
    public static boolean adaptiveMusicColor = false;
    public static boolean showIcon = true;
    public static boolean showAvatar = true;
    public static boolean showProgress = true;
    public static boolean showEqualizer = true;
    public static boolean showControls = true;
    public static boolean showElapsed = true;
    public static boolean showPercent = true;
    public static boolean showSpeed = true;
    public static boolean showRemaining = true;
    public static boolean showFileNames = true;
    public static boolean showTrackTitle = true;
    public static boolean minimalMode = false;
    public static int coverSizePercent = 100;
    public static int coverRadiusDp = 12;
    public static int popupWidthDp = 420;
    public static int popupHeightPercent = 100;
    public static boolean animations = true;
    public static int animationStyle = ANIM_SMOOTH;
    public static int animationSpeedPercent = 100;
    public static int animationDurationMs = 300;
    public static int springStrengthPercent = 50;
    public static boolean animateAppear = true;
    public static boolean animateDisappear = true;
    public static boolean animateEventSwitch = true;
    public static int equalizerBars = 5;
    public static int equalizerSpeedPercent = 100;
    public static int equalizerHeightPercent = 100;
    public static boolean progressSmoothing = true;
    public static boolean coverAnimation = true;
    public static boolean adaptiveFps = true;
    public static boolean haptics = true;
    public static boolean dragEnabled = false;
    public static boolean snapToEdges = true;
    public static int tapAction = ACTION_TOGGLE;
    public static int doubleTapAction = ACTION_NONE;
    public static int swipeUpAction = ACTION_DISMISS;
    public static int swipeDownAction = ACTION_EXPAND;
    public static int swipeLeftAction = ACTION_PREV_EVENT;
    public static int swipeRightAction = ACTION_NEXT_EVENT;
    public static int longPressAction = ACTION_EXPAND;

    // ===== пользовательские материалы =====
    public static String backgroundUri = "";
    public static int backgroundScalePercent = 100;
    public static int backgroundFocusX = 50;
    public static int backgroundFocusY = 50;
    public static int backgroundDimPercent = 0;
    public static int backgroundAlphaPercent = 100;
    public static int backgroundBlurPercent = 0;
    public static String customFontUri = "";

    // ===== порядок приоритетов событий (ключи через запятую) =====
    public static String priorityOrder = "call,recording,music,upload,download,apk_download,connection,update";

    // ===== цвета событий =====
    private static final Map<String, Integer> eventColors = new LinkedHashMap<>();
    private static final Map<String, String> iconOverrides = new LinkedHashMap<>();
    private static final Map<String, String> profiles = new LinkedHashMap<>();
    public static String activeProfile = "";

    public static final int WIDTH_MIN = 45, WIDTH_MAX = 100;
    public static final int RADIUS_MIN = 8, RADIUS_MAX = 48;
    public static final int SCALE_MIN = 75, SCALE_MAX = 135;
    public static final int TEXT_SCALE_MIN = 75, TEXT_SCALE_MAX = 150;
    public static final int FILL_MIN = 15, FILL_MAX = 100;
    public static final int BLUR_MIN = 0, BLUR_MAX = 60;

    private static SharedPreferences prefs;
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static int revision;

    public static void init(Context context) {
        if (context == null) {
            return;
        }
        if (prefs != null) {
            return;
        }
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        load();
    }

    private static void load() {
        if (prefs == null) return;
        enabled = prefs.getBoolean("enabled", true);
        categories = prefs.getInt("categories", CAT_ALL);
        maskSensitive = prefs.getBoolean("mask_sensitive", false);
        hideInSecureScreens = prefs.getBoolean("hide_secure", true);
        hideWithKeyboard = prefs.getBoolean("hide_keyboard", true);
        liftWithKeyboard = prefs.getBoolean("lift_keyboard", false);
        hideOnCallScreen = prefs.getBoolean("hide_call_screen", true);
        showWhileLocked = prefs.getBoolean("show_locked", false);
        hideOnScreenCapture = prefs.getBoolean("hide_capture", false);
        transientDurationMs = clamp(prefs.getInt("transient_ms", 4500), 1500, 20000);
        autoExpandOnCritical = prefs.getBoolean("auto_expand", true);
        collapseWhenIdle = prefs.getBoolean("collapse_idle", true);
        collapseDelayMs = clamp(prefs.getInt("collapse_ms", 6000), 2000, 30000);
        multipleEvents = prefs.getBoolean("multiple_events", true);
        minDownloadSizeMb = clamp(prefs.getInt("min_download_mb", 1), 0, 200);
        dragToMove = prefs.getBoolean("drag_to_move", false);
        vibration = prefs.getBoolean("vibration", true);
        privacyHideName = prefs.getBoolean("privacy_name", false);
        privacyHideAvatar = prefs.getBoolean("privacy_avatar", false);
        privacyHideFileName = prefs.getBoolean("privacy_file", false);
        privacyHideTrack = prefs.getBoolean("privacy_track", false);

        visualStyle = clamp(prefs.getInt("visual_style", VISUAL_GHOST), VISUAL_GHOST, VISUAL_CUSTOM);
        style = clamp(prefs.getInt("style", STYLE_COMPACT), STYLE_COMPACT, STYLE_MINIMAL);
        position = clamp(prefs.getInt("position", POSITION_TOP), POSITION_TOP, POSITION_CUSTOM);
        gravity = clamp(prefs.getInt("gravity", GRAVITY_CENTER), GRAVITY_START, GRAVITY_END);
        widthPercent = clamp(prefs.getInt("width", 100), WIDTH_MIN, WIDTH_MAX);
        cornerRadiusDp = clamp(prefs.getInt("radius", 28), RADIUS_MIN, RADIUS_MAX);
        scalePercent = clamp(prefs.getInt("scale", 100), SCALE_MIN, SCALE_MAX);
        textScalePercent = clamp(prefs.getInt("text_scale", 100), TEXT_SCALE_MIN, TEXT_SCALE_MAX);
        textSizeScalePercent = clamp(prefs.getInt("text_size", 100), 75, 150);
        marginTopDp = clamp(prefs.getInt("margin_top", 8), 0, 120);
        marginBottomDp = clamp(prefs.getInt("margin_bottom", 12), 0, 200);
        sideMarginDp = clamp(prefs.getInt("margin_side", 14), 0, 60);
        horizontalOffsetDp = clamp(prefs.getInt("offset_x", 0), -200, 200);
        customPositionX = clamp(prefs.getInt("custom_x", 50), 0, 100);
        customPositionY = clamp(prefs.getInt("custom_y", 8), 0, 100);
        accentMode = clamp(prefs.getInt("accent_mode", ACCENT_CUSTOM), ACCENT_CATEGORY, ACCENT_CUSTOM);
        accentColor = prefs.getInt("accent_color", 0xFFB6A5FF) | 0xFF000000;
        fillColor = prefs.getInt("fill_color", 0xFF0E0E16) | 0xFF000000;
        fillPercent = clamp(prefs.getInt("fill_percent", 88), FILL_MIN, FILL_MAX);
        blurPercent = clamp(prefs.getInt("blur_percent", 50), BLUR_MIN, BLUR_MAX);
        textColor = prefs.getInt("text_color", 0xFFF5F4FA) | 0xFF000000;
        secondaryTextColor = prefs.getInt("secondary_text_color", 0xFFA6A4BA) | 0xFF000000;
        iconColor = prefs.getInt("icon_color", 0xFFB6A5FF) | 0xFF000000;
        borderColor = prefs.getInt("border_color", 0xFFB6A5FF) | 0xFF000000;
        borderWidthDp = clamp(prefs.getInt("border_width", 1), 0, 5);
        borderAlpha = clamp(prefs.getInt("border_alpha", 15), 0, 100);
        progressColor = prefs.getInt("progress_color", 0xFFB6A5FF) | 0xFF000000;
        equalizerColor = prefs.getInt("equalizer_color", 0xFFB6A5FF) | 0xFF000000;
        border = prefs.getBoolean("border", true);
        highlight = prefs.getBoolean("highlight", true);
        shadow = prefs.getBoolean("shadow", true);
        shadowSizeDp = clamp(prefs.getInt("shadow_size", 6), 0, 24);
        glow = prefs.getBoolean("glow", false);
        glowStrengthPercent = clamp(prefs.getInt("glow_strength", 50), 0, 100);
        adaptiveColors = prefs.getBoolean("adaptive_colors", false);
        adaptiveMusicColor = prefs.getBoolean("adaptive_music", false);
        showIcon = prefs.getBoolean("show_icon", true);
        showAvatar = prefs.getBoolean("show_avatar", true);
        showProgress = prefs.getBoolean("show_progress", true);
        showEqualizer = prefs.getBoolean("show_equalizer", true);
        showControls = prefs.getBoolean("show_controls", true);
        showElapsed = prefs.getBoolean("show_elapsed", true);
        showPercent = prefs.getBoolean("show_percent", true);
        showSpeed = prefs.getBoolean("show_speed", true);
        showRemaining = prefs.getBoolean("show_remaining", true);
        showFileNames = prefs.getBoolean("show_filenames", true);
        showTrackTitle = prefs.getBoolean("show_track_title", true);
        minimalMode = prefs.getBoolean("minimal_mode", false);
        coverSizePercent = clamp(prefs.getInt("cover_size", 100), 60, 160);
        coverRadiusDp = clamp(prefs.getInt("cover_radius", 12), 0, 32);
        popupWidthDp = clamp(prefs.getInt("popup_width", 420), 240, 720);
        popupHeightPercent = clamp(prefs.getInt("popup_height", 100), 70, 150);
        animations = prefs.getBoolean("animations", true);
        animationStyle = clamp(prefs.getInt("anim_style", ANIM_SMOOTH), ANIM_SMOOTH, ANIM_NONE);
        animationSpeedPercent = clamp(prefs.getInt("anim_speed", 100), 50, 200);
        animationDurationMs = clamp(prefs.getInt("anim_ms", 300), 80, 900);
        springStrengthPercent = clamp(prefs.getInt("spring", 50), 0, 100);
        animateAppear = prefs.getBoolean("anim_appear", true);
        animateDisappear = prefs.getBoolean("anim_disappear", true);
        animateEventSwitch = prefs.getBoolean("anim_switch", true);
        equalizerBars = clamp(prefs.getInt("eq_bars", 5), 3, 24);
        equalizerSpeedPercent = clamp(prefs.getInt("eq_speed", 100), 50, 300);
        equalizerHeightPercent = clamp(prefs.getInt("eq_height", 100), 50, 150);
        progressSmoothing = prefs.getBoolean("progress_smoothing", true);
        coverAnimation = prefs.getBoolean("cover_anim", true);
        adaptiveFps = prefs.getBoolean("adaptive_fps", true);
        haptics = prefs.getBoolean("haptics", true);
        dragEnabled = prefs.getBoolean("drag", false);
        snapToEdges = prefs.getBoolean("snap", true);
        tapAction = clamp(prefs.getInt("tap", ACTION_TOGGLE), ACTION_NONE, ACTION_LAST);
        doubleTapAction = clamp(prefs.getInt("double_tap", ACTION_NONE), ACTION_NONE, ACTION_LAST);
        swipeUpAction = clamp(prefs.getInt("swipe_up", ACTION_DISMISS), ACTION_NONE, ACTION_LAST);
        swipeDownAction = clamp(prefs.getInt("swipe_down", ACTION_EXPAND), ACTION_NONE, ACTION_LAST);
        swipeLeftAction = clamp(prefs.getInt("swipe_left", ACTION_PREV_EVENT), ACTION_NONE, ACTION_LAST);
        swipeRightAction = clamp(prefs.getInt("swipe_right", ACTION_NEXT_EVENT), ACTION_NONE, ACTION_LAST);
        longPressAction = clamp(prefs.getInt("long_press", ACTION_EXPAND), ACTION_NONE, ACTION_LAST);

        backgroundUri = prefs.getString("background_uri", "");
        backgroundScalePercent = clamp(prefs.getInt("bg_scale", 100), 100, 300);
        backgroundFocusX = clamp(prefs.getInt("bg_focus_x", 50), 0, 100);
        backgroundFocusY = clamp(prefs.getInt("bg_focus_y", 50), 0, 100);
        backgroundDimPercent = clamp(prefs.getInt("bg_dim", 0), 0, 90);
        backgroundAlphaPercent = clamp(prefs.getInt("bg_alpha", 100), 10, 100);
        backgroundBlurPercent = clamp(prefs.getInt("bg_blur", 0), 0, 100);
        customFontUri = prefs.getString("custom_font_uri", "");
        priorityOrder = prefs.getString("priority_order", "call,recording,music,upload,download,apk_download,connection,update");

        eventColors.clear();
        iconOverrides.clear();
        profiles.clear();
        try {
            String colors = prefs.getString("event_colors", null);
            if (!TextUtils.isEmpty(colors)) {
                JSONObject obj = new JSONObject(colors);
                Iterator<String> it = obj.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    eventColors.put(key, obj.optInt(key, 0) | 0xFF000000);
                }
            }
            String icons = prefs.getString("icon_overrides", null);
            if (!TextUtils.isEmpty(icons)) {
                parseStringMap(new JSONObject(icons), iconOverrides);
            }
            String profilesJson = prefs.getString("profiles", null);
            if (!TextUtils.isEmpty(profilesJson)) {
                JSONObject obj = new JSONObject(profilesJson);
                Iterator<String> it = obj.keys();
                while (it.hasNext()) {
                    String name = it.next();
                    profiles.put(name, obj.optString(name, ""));
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        activeProfile = prefs.getString("active_profile", "");
    }

    public static void save() {
        if (prefs == null) return;
        prefs.edit()
                .putBoolean("enabled", enabled)
                .putInt("categories", categories)
                .putBoolean("mask_sensitive", maskSensitive)
                .putBoolean("hide_secure", hideInSecureScreens)
                .putBoolean("hide_keyboard", hideWithKeyboard)
                .putBoolean("lift_keyboard", liftWithKeyboard)
                .putBoolean("hide_call_screen", hideOnCallScreen)
                .putBoolean("show_locked", showWhileLocked)
                .putBoolean("hide_capture", hideOnScreenCapture)
                .putInt("transient_ms", transientDurationMs)
                .putBoolean("auto_expand", autoExpandOnCritical)
                .putBoolean("collapse_idle", collapseWhenIdle)
                .putInt("collapse_ms", collapseDelayMs)
                .putBoolean("multiple_events", multipleEvents)
                .putInt("min_download_mb", minDownloadSizeMb)
                .putBoolean("drag_to_move", dragToMove)
                .putBoolean("vibration", vibration)
                .putBoolean("privacy_name", privacyHideName)
                .putBoolean("privacy_avatar", privacyHideAvatar)
                .putBoolean("privacy_file", privacyHideFileName)
                .putBoolean("privacy_track", privacyHideTrack)
                .putInt("visual_style", visualStyle)
                .putInt("style", style)
                .putInt("position", position)
                .putInt("gravity", gravity)
                .putInt("width", widthPercent)
                .putInt("radius", cornerRadiusDp)
                .putInt("scale", scalePercent)
                .putInt("text_scale", textScalePercent)
                .putInt("text_size", textSizeScalePercent)
                .putInt("margin_top", marginTopDp)
                .putInt("margin_bottom", marginBottomDp)
                .putInt("margin_side", sideMarginDp)
                .putInt("offset_x", horizontalOffsetDp)
                .putInt("custom_x", customPositionX)
                .putInt("custom_y", customPositionY)
                .putInt("accent_mode", accentMode)
                .putInt("accent_color", accentColor)
                .putInt("fill_color", fillColor)
                .putInt("fill_percent", fillPercent)
                .putInt("blur_percent", blurPercent)
                .putInt("text_color", textColor)
                .putInt("secondary_text_color", secondaryTextColor)
                .putInt("icon_color", iconColor)
                .putInt("border_color", borderColor)
                .putInt("border_width", borderWidthDp)
                .putInt("border_alpha", borderAlpha)
                .putInt("progress_color", progressColor)
                .putInt("equalizer_color", equalizerColor)
                .putBoolean("border", border)
                .putBoolean("highlight", highlight)
                .putBoolean("shadow", shadow)
                .putInt("shadow_size", shadowSizeDp)
                .putBoolean("glow", glow)
                .putInt("glow_strength", glowStrengthPercent)
                .putBoolean("adaptive_colors", adaptiveColors)
                .putBoolean("adaptive_music", adaptiveMusicColor)
                .putBoolean("show_icon", showIcon)
                .putBoolean("show_avatar", showAvatar)
                .putBoolean("show_progress", showProgress)
                .putBoolean("show_equalizer", showEqualizer)
                .putBoolean("show_controls", showControls)
                .putBoolean("show_elapsed", showElapsed)
                .putBoolean("show_percent", showPercent)
                .putBoolean("show_speed", showSpeed)
                .putBoolean("show_remaining", showRemaining)
                .putBoolean("show_filenames", showFileNames)
                .putBoolean("show_track_title", showTrackTitle)
                .putBoolean("minimal_mode", minimalMode)
                .putInt("cover_size", coverSizePercent)
                .putInt("cover_radius", coverRadiusDp)
                .putInt("popup_width", popupWidthDp)
                .putInt("popup_height", popupHeightPercent)
                .putBoolean("animations", animations)
                .putInt("anim_style", animationStyle)
                .putInt("anim_speed", animationSpeedPercent)
                .putInt("anim_ms", animationDurationMs)
                .putInt("spring", springStrengthPercent)
                .putBoolean("anim_appear", animateAppear)
                .putBoolean("anim_disappear", animateDisappear)
                .putBoolean("anim_switch", animateEventSwitch)
                .putInt("eq_bars", equalizerBars)
                .putInt("eq_speed", equalizerSpeedPercent)
                .putInt("eq_height", equalizerHeightPercent)
                .putBoolean("progress_smoothing", progressSmoothing)
                .putBoolean("cover_anim", coverAnimation)
                .putBoolean("adaptive_fps", adaptiveFps)
                .putBoolean("haptics", haptics)
                .putBoolean("drag", dragEnabled)
                .putBoolean("snap", snapToEdges)
                .putInt("tap", tapAction)
                .putInt("double_tap", doubleTapAction)
                .putInt("swipe_up", swipeUpAction)
                .putInt("swipe_down", swipeDownAction)
                .putInt("swipe_left", swipeLeftAction)
                .putInt("swipe_right", swipeRightAction)
                .putInt("long_press", longPressAction)
                .putString("background_uri", backgroundUri == null ? "" : backgroundUri)
                .putInt("bg_scale", backgroundScalePercent)
                .putInt("bg_focus_x", backgroundFocusX)
                .putInt("bg_focus_y", backgroundFocusY)
                .putInt("bg_dim", backgroundDimPercent)
                .putInt("bg_alpha", backgroundAlphaPercent)
                .putInt("bg_blur", backgroundBlurPercent)
                .putString("custom_font_uri", customFontUri == null ? "" : customFontUri)
                .putString("priority_order", priorityOrder == null ? "" : priorityOrder)
                .putString("event_colors", stringifyIntMap(eventColors))
                .putString("icon_overrides", stringifyMap(iconOverrides))
                .putString("profiles", stringifyMap(profiles))
                .putString("active_profile", activeProfile == null ? "" : activeProfile)
                .apply();
        bumpAndNotify();
    }

    private static void bumpAndNotify() {
        revision++;
        AndroidUtilities.runOnUIThread(() -> {
            for (Listener listener : listeners) {
                if (listener != null) {
                    try {
                        listener.onGhostIslandConfigChanged();
                    } catch (Throwable t) {
                        FileLog.e("GhostIsland config listener error", t);
                    }
                }
            }
            if (NotificationCenter.getGlobalInstance() != null) {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostIslandConfigChanged);
            }
        });
    }

    public static void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public static void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public static int getRevision() {
        return revision;
    }

    /** Учитывает общий выключатель анимаций Ghostgram, системную настройку и стиль "Без анимаций". */
    public static boolean animationsEnabled() {
        if (!animations || animationStyle == ANIM_NONE) return false;
        return GhostUI.animationsEnabled();
    }

    public static boolean powerSaving() {
        return adaptiveFps && LiteMode.isPowerSaverApplied();
    }

    public static long animDuration() {
        if (!animationsEnabled()) return 0L;
        long duration = Math.max(1, animationDurationMs);
        int speed = clamp(animationSpeedPercent, 50, 200);
        return Math.max(40L, Math.round(duration * 100f / speed));
    }

    // ===== категории =====
    public static boolean isCategoryEnabled(int categoryBit) {
        return enabled && (categories & categoryBit) != 0;
    }

    public static void setCategoryEnabled(int categoryBit, boolean value) {
        int next = value ? (categories | categoryBit) : (categories & ~categoryBit);
        if (next == categories) return;
        categories = next;
        save();
    }

    // ===== цвета событий =====
    public static int getEventColor(int categoryBit) {
        String key = categoryKey(categoryBit);
        Integer color = eventColors.get(key);
        if (color != null) return color | 0xFF000000;
        return defaultColorForCategory(categoryBit);
    }

    public static void setEventColor(int categoryBit, int color) {
        String key = categoryKey(categoryBit);
        int value = color | 0xFF000000;
        Integer old = eventColors.put(key, value);
        if (old != null && old.intValue() == value) return;
        save();
    }

    public static void resetEventColor(int categoryBit) {
        if (eventColors.remove(categoryKey(categoryBit)) != null) {
            save();
        }
    }

    public static int defaultColorForCategory(int categoryBit) {
        switch (categoryBit) {
            case CAT_MUSIC:
                return 0xFFB6A5FF;
            case CAT_DOWNLOAD:
                return 0xFF83B9FF;
            case CAT_UPLOAD:
                return 0xFFBAA5FF;
            case CAT_CALL:
                return 0xFF54DCA0;
            case CAT_RECORDING:
                return 0xFFFF7185;
            case CAT_CONNECTION:
                return 0xFFF2BE78;
            case CAT_UPDATE:
                return 0xFFC0A8FF;
            case CAT_APK_DOWNLOAD:
                return 0xFF94B8FF;
            default:
                return 0xFFB6A5FF;
        }
    }

    public static String categoryKey(int categoryBit) {
        switch (categoryBit) {
            case CAT_MUSIC:
                return "music";
            case CAT_DOWNLOAD:
                return "download";
            case CAT_UPLOAD:
                return "upload";
            case CAT_CALL:
                return "call";
            case CAT_RECORDING:
                return "recording";
            case CAT_CONNECTION:
                return "connection";
            case CAT_UPDATE:
                return "update";
            case CAT_APK_DOWNLOAD:
                return "apk_download";
            default:
                return "none";
        }
    }

    // ===== приоритеты =====
    public static int priorityRank(int categoryBit) {
        String key = categoryKey(categoryBit);
        String order = priorityOrder == null ? "" : priorityOrder;
        String[] parts = order.split(",");
        for (int i = 0; i < parts.length; i++) {
            if (key.equals(parts[i].trim())) {
                return parts.length - i;
            }
        }
        // Неизвестная категория — в конец.
        return 0;
    }

    public static ArrayList<String> getPriorityKeys() {
        ArrayList<String> result = new ArrayList<>();
        String order = priorityOrder == null ? "" : priorityOrder;
        for (String part : order.split(",")) {
            String key = part.trim();
            if (!TextUtils.isEmpty(key) && !result.contains(key)) {
                result.add(key);
            }
        }
        for (String key : CATEGORY_KEYS) {
            if (!result.contains(key)) {
                result.add(key);
            }
        }
        return result;
    }

    public static String priorityName(String key) {
        for (int i = 0; i < CATEGORY_KEYS.length; i++) {
            if (CATEGORY_KEYS[i].equals(key)) {
                return CATEGORY_NAMES[i];
            }
        }
        return key;
    }

    public static void movePriority(String key, int delta) {
        ArrayList<String> keys = getPriorityKeys();
        int index = keys.indexOf(key);
        if (index < 0) return;
        int target = index + delta;
        if (target < 0 || target >= keys.size()) return;
        Collections.swap(keys, index, target);
        StringBuilder sb = new StringBuilder();
        for (String item : keys) {
            if (sb.length() > 0) sb.append(',');
            sb.append(item);
        }
        priorityOrder = sb.toString();
        save();
    }

    // ===== иконки из галереи =====
    public static String getIconOverride(String key) {
        String value = iconOverrides.get(key);
        return TextUtils.isEmpty(value) ? null : value;
    }

    public static void setIconOverride(String key, String value) {
        if (TextUtils.isEmpty(value)) {
            if (iconOverrides.remove(key) == null) return;
        } else {
            String old = iconOverrides.put(key, value);
            if (value.equals(old)) return;
        }
        save();
    }

    public static void clearIconOverrides() {
        if (iconOverrides.isEmpty()) return;
        iconOverrides.clear();
        save();
    }

    public static Map<String, String> getIconOverrides() {
        return Collections.unmodifiableMap(iconOverrides);
    }

    // ===== профили внешнего вида =====
    public static ArrayList<String> getProfileNames() {
        return new ArrayList<>(profiles.keySet());
    }

    public static boolean saveProfile(String name) {
        if (TextUtils.isEmpty(name)) return false;
        String json = serializeAppearance();
        if (json == null) return false;
        String trimmed = name.trim();
        String old = profiles.put(trimmed, json);
        activeProfile = trimmed;
        if (json.equals(old)) {
            if (prefs != null) prefs.edit().putString("active_profile", activeProfile).apply();
            return false;
        }
        save();
        return true;
    }

    public static boolean duplicateProfile(String from, String to) {
        if (TextUtils.isEmpty(from) || TextUtils.isEmpty(to) || from.equals(to)) return false;
        String json = profiles.get(from);
        if (json == null) return false;
        profiles.put(to.trim(), json);
        activeProfile = to.trim();
        save();
        return true;
    }

    public static boolean applyProfile(String name) {
        String json = profiles.get(name);
        if (TextUtils.isEmpty(json)) return false;
        boolean ok = applyAppearanceJson(json);
        if (ok) {
            activeProfile = name;
            save();
        }
        return ok;
    }

    public static void deleteProfile(String name) {
        if (profiles.remove(name) == null) return;
        if (name.equals(activeProfile)) activeProfile = "";
        save();
    }

    public static String renameProfile(String from, String to) {
        if (TextUtils.isEmpty(to) || from.equals(to)) return from;
        String json = profiles.remove(from);
        if (json == null) return from;
        profiles.put(to.trim(), json);
        if (from.equals(activeProfile)) activeProfile = to.trim();
        save();
        return to.trim();
    }

    /** Готовые встроенные пресеты внешнего вида. */
    public static void applyPreset(int preset) {
        switch (preset) {
            case 0: // Fgram (Ghost Default)
                visualStyle = VISUAL_GHOST;
                fillColor = 0xFF0E0E16; fillPercent = 88; blurPercent = 50;
                cornerRadiusDp = 28; accentColor = 0xFFB6A5FF; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFFA6A4BA; iconColor = 0xFFB6A5FF;
                borderColor = 0xFFB6A5FF; progressColor = 0xFFB6A5FF; equalizerColor = 0xFFB6A5FF;
                border = true; borderWidthDp = 1; borderAlpha = 16; glow = false; highlight = true;
                adaptiveColors = false; adaptiveMusicColor = false;
                scalePercent = 100; textScalePercent = 100; minimalMode = false;
                break;
            case 1: // Minimal
                visualStyle = VISUAL_GHOST;
                fillColor = 0xFF15161D; fillPercent = 92; blurPercent = 40;
                cornerRadiusDp = 28; accentColor = 0xFFE8E6F4; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFFA9AAB9; iconColor = 0xFFE8E6F4;
                borderColor = 0xFFFFFFFF; border = true; borderWidthDp = 1; borderAlpha = 10;
                adaptiveColors = false; adaptiveMusicColor = false; glow = false;
                minimalMode = true; showElapsed = true; showAvatar = false; showEqualizer = true;
                scalePercent = 96; textScalePercent = 95;
                break;
            case 2: // Pure Black
                visualStyle = VISUAL_PURE_BLACK;
                fillColor = 0xFF000000; fillPercent = 100; blurPercent = 0;
                cornerRadiusDp = 32; accentColor = 0xFFB6A5FF; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFFA9AAB9; iconColor = 0xFFB6A5FF;
                border = true; borderWidthDp = 1; borderAlpha = 12; glow = false;
                adaptiveColors = true; adaptiveMusicColor = false;
                minimalMode = false;
                break;
            case 3: // Fgram Glass
                visualStyle = VISUAL_GLASS;
                fillColor = 0xFF0E0E16; fillPercent = 82; blurPercent = 50;
                cornerRadiusDp = 28; accentColor = 0xFFB6A5FF; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFFA6A4BA; iconColor = 0xFFB6A5FF;
                borderColor = 0xFFB6A5FF; border = true; borderWidthDp = 1; borderAlpha = 16;
                glow = false; adaptiveColors = false; adaptiveMusicColor = false;
                minimalMode = false;
                break;
            case 4: // Music
                visualStyle = VISUAL_ADAPTIVE;
                fillColor = 0xFF1E1830; fillPercent = 86; blurPercent = 55;
                cornerRadiusDp = 34; accentColor = 0xFFB6A5FF; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFFB4AFD0; iconColor = 0xFFB6A5FF;
                borderColor = 0xFFB6A5FF; border = true; borderWidthDp = 1; borderAlpha = 20;
                glow = true; glowStrengthPercent = 45;
                adaptiveColors = true; adaptiveMusicColor = true; showEqualizer = true;
                showAvatar = true; minimalMode = false;
                break;
            case 5: // AMOLED
                visualStyle = VISUAL_PURE_BLACK;
                fillColor = 0xFF000000; fillPercent = 100; blurPercent = 0;
                cornerRadiusDp = 26; accentColor = 0xFFB6A5FF; textColor = 0xFFF5F4FA;
                secondaryTextColor = 0xFF9EA0B3; iconColor = 0xFFB6A5FF;
                border = true; borderWidthDp = 1; borderAlpha = 8; glow = false;
                adaptiveColors = false; adaptiveMusicColor = false;
                shadow = false; minimalMode = false;
                break;
            case 6: // Custom
                visualStyle = VISUAL_CUSTOM;
                break;
            default:
                return;
        }
        save();
    }

    // ===== импорт/экспорт только внешнего вида =====
    public static String serializeAppearance() {
        try {
            JSONObject o = new JSONObject();
            o.put("v", 2);
            o.put("visual_style", visualStyle);
            o.put("style", style);
            o.put("position", position);
            o.put("gravity", gravity);
            o.put("width", widthPercent);
            o.put("radius", cornerRadiusDp);
            o.put("scale", scalePercent);
            o.put("text_scale", textScalePercent);
            o.put("text_size", textSizeScalePercent);
            o.put("margin_top", marginTopDp);
            o.put("margin_bottom", marginBottomDp);
            o.put("margin_side", sideMarginDp);
            o.put("offset_x", horizontalOffsetDp);
            o.put("custom_x", customPositionX);
            o.put("custom_y", customPositionY);
            o.put("accent_mode", accentMode);
            o.put("accent_color", accentColor);
            o.put("fill_color", fillColor);
            o.put("fill_percent", fillPercent);
            o.put("blur_percent", blurPercent);
            o.put("text_color", textColor);
            o.put("secondary_text_color", secondaryTextColor);
            o.put("icon_color", iconColor);
            o.put("border_color", borderColor);
            o.put("border_width", borderWidthDp);
            o.put("border_alpha", borderAlpha);
            o.put("progress_color", progressColor);
            o.put("equalizer_color", equalizerColor);
            o.put("border", border);
            o.put("highlight", highlight);
            o.put("shadow", shadow);
            o.put("shadow_size", shadowSizeDp);
            o.put("glow", glow);
            o.put("glow_strength", glowStrengthPercent);
            o.put("adaptive_colors", adaptiveColors);
            o.put("adaptive_music", adaptiveMusicColor);
            o.put("show_icon", showIcon);
            o.put("show_avatar", showAvatar);
            o.put("show_progress", showProgress);
            o.put("show_equalizer", showEqualizer);
            o.put("show_controls", showControls);
            o.put("show_elapsed", showElapsed);
            o.put("show_percent", showPercent);
            o.put("show_speed", showSpeed);
            o.put("show_remaining", showRemaining);
            o.put("show_filenames", showFileNames);
            o.put("show_track_title", showTrackTitle);
            o.put("minimal_mode", minimalMode);
            o.put("cover_size", coverSizePercent);
            o.put("cover_radius", coverRadiusDp);
            o.put("popup_width", popupWidthDp);
            o.put("popup_height", popupHeightPercent);
            o.put("animations", animations);
            o.put("anim_style", animationStyle);
            o.put("anim_speed", animationSpeedPercent);
            o.put("anim_ms", animationDurationMs);
            o.put("spring", springStrengthPercent);
            o.put("anim_appear", animateAppear);
            o.put("anim_disappear", animateDisappear);
            o.put("anim_switch", animateEventSwitch);
            o.put("eq_bars", equalizerBars);
            o.put("eq_speed", equalizerSpeedPercent);
            o.put("eq_height", equalizerHeightPercent);
            o.put("progress_smoothing", progressSmoothing);
            o.put("cover_anim", coverAnimation);
            o.put("adaptive_fps", adaptiveFps);
            o.put("haptics", haptics);
            o.put("drag", dragEnabled);
            o.put("snap", snapToEdges);
            o.put("tap", tapAction);
            o.put("double_tap", doubleTapAction);
            o.put("swipe_up", swipeUpAction);
            o.put("swipe_down", swipeDownAction);
            o.put("swipe_left", swipeLeftAction);
            o.put("swipe_right", swipeRightAction);
            o.put("long_press", longPressAction);
            o.put("priority_order", priorityOrder);
            o.put("event_colors", new JSONObject(stringifyIntMap(eventColors)));
            o.put("icon_overrides", new JSONObject(stringifyMap(iconOverrides)));
            o.put("profiles", new JSONObject(stringifyMap(profiles)));
            return o.toString();
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    public static boolean applyAppearanceJson(String json) {
        if (TextUtils.isEmpty(json)) return false;
        try {
            JSONObject o = new JSONObject(json);
            visualStyle = clamp(optInt(o, "visual_style", visualStyle), VISUAL_GHOST, VISUAL_CUSTOM);
            style = clamp(optInt(o, "style", style), STYLE_COMPACT, STYLE_MINIMAL);
            position = clamp(optInt(o, "position", position), POSITION_TOP, POSITION_CUSTOM);
            gravity = clamp(optInt(o, "gravity", gravity), GRAVITY_START, GRAVITY_END);
            widthPercent = clamp(optInt(o, "width", widthPercent), WIDTH_MIN, WIDTH_MAX);
            cornerRadiusDp = clamp(optInt(o, "radius", cornerRadiusDp), RADIUS_MIN, RADIUS_MAX);
            scalePercent = clamp(optInt(o, "scale", scalePercent), SCALE_MIN, SCALE_MAX);
            textScalePercent = clamp(optInt(o, "text_scale", textScalePercent), TEXT_SCALE_MIN, TEXT_SCALE_MAX);
            textSizeScalePercent = clamp(optInt(o, "text_size", textSizeScalePercent), 75, 150);
            marginTopDp = clamp(optInt(o, "margin_top", marginTopDp), 0, 120);
            marginBottomDp = clamp(optInt(o, "margin_bottom", marginBottomDp), 0, 200);
            sideMarginDp = clamp(optInt(o, "margin_side", sideMarginDp), 0, 60);
            horizontalOffsetDp = clamp(optInt(o, "offset_x", horizontalOffsetDp), -200, 200);
            customPositionX = clamp(optInt(o, "custom_x", customPositionX), 0, 100);
            customPositionY = clamp(optInt(o, "custom_y", customPositionY), 0, 100);
            accentMode = clamp(optInt(o, "accent_mode", accentMode), ACCENT_CATEGORY, ACCENT_CUSTOM);
            accentColor = optInt(o, "accent_color", accentColor) | 0xFF000000;
            fillColor = optInt(o, "fill_color", fillColor) | 0xFF000000;
            fillPercent = clamp(optInt(o, "fill_percent", fillPercent), FILL_MIN, FILL_MAX);
            blurPercent = clamp(optInt(o, "blur_percent", blurPercent), BLUR_MIN, BLUR_MAX);
            textColor = optInt(o, "text_color", textColor) | 0xFF000000;
            secondaryTextColor = optInt(o, "secondary_text_color", secondaryTextColor) | 0xFF000000;
            iconColor = optInt(o, "icon_color", iconColor) | 0xFF000000;
            borderColor = optInt(o, "border_color", borderColor) | 0xFF000000;
            borderWidthDp = clamp(optInt(o, "border_width", borderWidthDp), 0, 5);
            borderAlpha = clamp(optInt(o, "border_alpha", borderAlpha), 0, 100);
            progressColor = optInt(o, "progress_color", progressColor) | 0xFF000000;
            equalizerColor = optInt(o, "equalizer_color", equalizerColor) | 0xFF000000;
            border = o.optBoolean("border", border);
            highlight = o.optBoolean("highlight", highlight);
            shadow = o.optBoolean("shadow", shadow);
            shadowSizeDp = clamp(optInt(o, "shadow_size", shadowSizeDp), 0, 24);
            glow = o.optBoolean("glow", glow);
            glowStrengthPercent = clamp(optInt(o, "glow_strength", glowStrengthPercent), 0, 100);
            adaptiveColors = o.optBoolean("adaptive_colors", adaptiveColors);
            adaptiveMusicColor = o.optBoolean("adaptive_music", adaptiveMusicColor);
            showIcon = o.optBoolean("show_icon", showIcon);
            showAvatar = o.optBoolean("show_avatar", showAvatar);
            showProgress = o.optBoolean("show_progress", showProgress);
            showEqualizer = o.optBoolean("show_equalizer", showEqualizer);
            showControls = o.optBoolean("show_controls", showControls);
            showElapsed = o.optBoolean("show_elapsed", showElapsed);
            showPercent = o.optBoolean("show_percent", showPercent);
            showSpeed = o.optBoolean("show_speed", showSpeed);
            showRemaining = o.optBoolean("show_remaining", showRemaining);
            showFileNames = o.optBoolean("show_filenames", showFileNames);
            showTrackTitle = o.optBoolean("show_track_title", showTrackTitle);
            minimalMode = o.optBoolean("minimal_mode", minimalMode);
            coverSizePercent = clamp(optInt(o, "cover_size", coverSizePercent), 60, 160);
            coverRadiusDp = clamp(optInt(o, "cover_radius", coverRadiusDp), 0, 32);
            popupWidthDp = clamp(optInt(o, "popup_width", popupWidthDp), 240, 720);
            popupHeightPercent = clamp(optInt(o, "popup_height", popupHeightPercent), 70, 150);
            animations = o.optBoolean("animations", animations);
            animationStyle = clamp(optInt(o, "anim_style", animationStyle), ANIM_SMOOTH, ANIM_NONE);
            animationSpeedPercent = clamp(optInt(o, "anim_speed", animationSpeedPercent), 50, 200);
            animationDurationMs = clamp(optInt(o, "anim_ms", animationDurationMs), 80, 900);
            springStrengthPercent = clamp(optInt(o, "spring", springStrengthPercent), 0, 100);
            animateAppear = o.optBoolean("anim_appear", animateAppear);
            animateDisappear = o.optBoolean("anim_disappear", animateDisappear);
            animateEventSwitch = o.optBoolean("anim_switch", animateEventSwitch);
            equalizerBars = clamp(optInt(o, "eq_bars", equalizerBars), 3, 24);
            equalizerSpeedPercent = clamp(optInt(o, "eq_speed", equalizerSpeedPercent), 50, 300);
            equalizerHeightPercent = clamp(optInt(o, "eq_height", equalizerHeightPercent), 50, 150);
            progressSmoothing = o.optBoolean("progress_smoothing", progressSmoothing);
            coverAnimation = o.optBoolean("cover_anim", coverAnimation);
            adaptiveFps = o.optBoolean("adaptive_fps", adaptiveFps);
            haptics = o.optBoolean("haptics", haptics);
            dragEnabled = o.optBoolean("drag", dragEnabled);
            snapToEdges = o.optBoolean("snap", snapToEdges);
            tapAction = clamp(optInt(o, "tap", tapAction), ACTION_NONE, ACTION_LAST);
            doubleTapAction = clamp(optInt(o, "double_tap", doubleTapAction), ACTION_NONE, ACTION_LAST);
            swipeUpAction = clamp(optInt(o, "swipe_up", swipeUpAction), ACTION_NONE, ACTION_LAST);
            swipeDownAction = clamp(optInt(o, "swipe_down", swipeDownAction), ACTION_NONE, ACTION_LAST);
            swipeLeftAction = clamp(optInt(o, "swipe_left", swipeLeftAction), ACTION_NONE, ACTION_LAST);
            swipeRightAction = clamp(optInt(o, "swipe_right", swipeRightAction), ACTION_NONE, ACTION_LAST);
            longPressAction = clamp(optInt(o, "long_press", longPressAction), ACTION_NONE, ACTION_LAST);
            if (o.has("priority_order")) {
                priorityOrder = o.optString("priority_order", priorityOrder);
            }
            JSONObject colors = o.optJSONObject("event_colors");
            if (colors != null) {
                eventColors.clear();
                Iterator<String> it = colors.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    eventColors.put(key, colors.optInt(key, 0) | 0xFF000000);
                }
            }
            JSONObject icons = o.optJSONObject("icon_overrides");
            if (icons != null) {
                iconOverrides.clear();
                parseStringMap(icons, iconOverrides);
            }
            JSONObject prof = o.optJSONObject("profiles");
            if (prof != null) {
                profiles.clear();
                Iterator<String> it = prof.keys();
                while (it.hasNext()) {
                    String name = it.next();
                    profiles.put(name, prof.optString(name, ""));
                }
            }
            save();
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static void resetAppearance() {
        visualStyle = VISUAL_GHOST;
        style = STYLE_COMPACT;
        position = POSITION_TOP;
        gravity = GRAVITY_CENTER;
        widthPercent = 100;
        cornerRadiusDp = 28;
        scalePercent = 100;
        textScalePercent = 100;
        textSizeScalePercent = 100;
        marginTopDp = 8;
        marginBottomDp = 12;
        sideMarginDp = 14;
        horizontalOffsetDp = 0;
        customPositionX = 50;
        customPositionY = 8;
        accentMode = ACCENT_CUSTOM;
        accentColor = 0xFFB6A5FF;
        fillColor = 0xFF0E0E16;
        fillPercent = 88;
        blurPercent = 50;
        textColor = 0xFFF5F4FA;
        secondaryTextColor = 0xFFA6A4BA;
        iconColor = 0xFFB6A5FF;
        borderColor = 0xFFB6A5FF;
        borderWidthDp = 1;
        borderAlpha = 16;
        progressColor = 0xFFB6A5FF;
        equalizerColor = 0xFFB6A5FF;
        border = true;
        highlight = true;
        shadow = true;
        shadowSizeDp = 6;
        glow = false;
        glowStrengthPercent = 50;
        adaptiveColors = false;
        adaptiveMusicColor = false;
        showIcon = true;
        showAvatar = true;
        showProgress = true;
        showEqualizer = true;
        showControls = true;
        showElapsed = true;
        showPercent = true;
        showSpeed = true;
        showRemaining = true;
        showFileNames = true;
        showTrackTitle = true;
        minimalMode = false;
        coverSizePercent = 100;
        coverRadiusDp = 12;
        popupWidthDp = 420;
        popupHeightPercent = 100;
        animations = true;
        animationStyle = ANIM_SMOOTH;
        animationSpeedPercent = 100;
        animationDurationMs = 300;
        springStrengthPercent = 50;
        animateAppear = true;
        animateDisappear = true;
        animateEventSwitch = true;
        equalizerBars = 5;
        equalizerSpeedPercent = 100;
        equalizerHeightPercent = 100;
        progressSmoothing = true;
        coverAnimation = true;
        adaptiveFps = true;
        haptics = true;
        dragEnabled = false;
        snapToEdges = true;
        tapAction = ACTION_TOGGLE;
        doubleTapAction = ACTION_NONE;
        swipeUpAction = ACTION_DISMISS;
        swipeDownAction = ACTION_EXPAND;
        swipeLeftAction = ACTION_PREV_EVENT;
        swipeRightAction = ACTION_NEXT_EVENT;
        longPressAction = ACTION_EXPAND;
        priorityOrder = "call,recording,music,upload,download,apk_download,connection,update";
        backgroundUri = "";
        backgroundScalePercent = 100;
        backgroundFocusX = 50;
        backgroundFocusY = 50;
        backgroundDimPercent = 0;
        backgroundAlphaPercent = 100;
        backgroundBlurPercent = 0;
        customFontUri = "";
        eventColors.clear();
        iconOverrides.clear();
        activeProfile = "";
        save();
    }

    public static void resetAll() {
        boolean wasEnabled = enabled;
        resetAppearance();
        categories = CAT_ALL;
        maskSensitive = false;
        hideInSecureScreens = true;
        hideWithKeyboard = true;
        liftWithKeyboard = false;
        hideOnCallScreen = true;
        showWhileLocked = false;
        hideOnScreenCapture = false;
        transientDurationMs = 4500;
        autoExpandOnCritical = true;
        collapseWhenIdle = true;
        collapseDelayMs = 6000;
        multipleEvents = true;
        minDownloadSizeMb = 1;
        dragToMove = false;
        vibration = true;
        privacyHideName = false;
        privacyHideAvatar = false;
        privacyHideFileName = false;
        privacyHideTrack = false;
        enabled = wasEnabled;
        profiles.clear();
        save();
    }

    private static void parseStringMap(JSONObject obj, Map<String, String> out) {
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            String key = it.next();
            String value = obj.optString(key, "");
            if (!TextUtils.isEmpty(value)) {
                out.put(key, value);
            }
        }
    }

    private static String stringifyMap(Map<String, String> map) {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, String> e : map.entrySet()) {
                if (!TextUtils.isEmpty(e.getKey()) && !TextUtils.isEmpty(e.getValue())) {
                    o.put(e.getKey(), e.getValue());
                }
            }
            return o.toString();
        } catch (Throwable t) {
            FileLog.e(t);
            return "{}";
        }
    }

    private static String stringifyIntMap(Map<String, Integer> map) {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Integer> e : map.entrySet()) {
                if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                    o.put(e.getKey(), e.getValue());
                }
            }
            return o.toString();
        } catch (Throwable t) {
            FileLog.e(t);
            return "{}";
        }
    }

    private static int optInt(JSONObject o, String key, int fallback) {
        return o.has(key) ? o.optInt(key, fallback) : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static Map<String, String> getProfiles() {
        return Collections.unmodifiableMap(new HashMap<>(profiles));
    }
}
