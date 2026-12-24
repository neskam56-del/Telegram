package org.telegram.ghostgram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.ghostgram.GhostConfig;
import org.telegram.ghostgram.ModConfig;
import org.telegram.ghostgram.ModWallpaperManager;
import org.telegram.ghostgram.update.GhostUpdateManager;
import org.telegram.ghostgram.voice.VoiceChangerDSP;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ghost.design.GhostComponents;
import org.telegram.ui.ghost.design.GhostGlassManager;
import org.telegram.ui.ghost.design.GhostIconView;
import org.telegram.ui.ghost.design.GhostSwitch;
import org.telegram.ui.ghost.design.GhostUI;
import org.telegram.ui.ghost.design.GhostVersion;

import static org.telegram.ui.ghost.design.GhostUI.dp;
import static org.telegram.ui.ghost.design.GhostUI.full;

/**
 * Ghostgram Settings — нативный экран Ghost UI 2.0.
 * Сохраняет все существующие настройки и ключи SharedPreferences, разделяя их по категориям.
 */
public class GhostgramSettingsActivity extends BaseFragment {

    public static final String ARG_CATEGORY = "ghost_category";
    public static final String CATEGORY_GHOST = "ghost";
    public static final String CATEGORY_PRIVACY = "privacy";
    public static final String CATEGORY_MESSAGES = "messages";
    public static final String CATEGORY_VOICE = "voice";
    public static final String CATEGORY_PROFILE = "profile";
    public static final String CATEGORY_ANIMATIONS = "animations";
    public static final String CATEGORY_PERFORMANCE = "performance";
    public static final String CATEGORY_ADVANCED = "advanced";
    public static final String CATEGORY_ABOUT = "about";

    private String category;
    private FrameLayout root;
    private LinearLayout content;
    private ScrollView scrollView;
    private LinearLayout toolbar;
    private GhostGlassManager glassManager;
    private int insetTop;
    private int insetBottom;
    private boolean firstResume = true;

    private final ModConfig.Listener modConfigListener = () -> {
        if (glassManager != null) {
            glassManager.invalidate();
        }
        if (root != null) {
            root.invalidate();
        }
    };

    public GhostgramSettingsActivity() {
        this(null);
    }

    public GhostgramSettingsActivity(String category) {
        super();
        this.category = category;
    }

    public static GhostgramSettingsActivity newInstance(String category) {
        GhostgramSettingsActivity fragment = new GhostgramSettingsActivity();
        android.os.Bundle args = new android.os.Bundle();
        if (category != null) {
            args.putString(ARG_CATEGORY, category);
        }
        fragment.arguments = args;
        return fragment;
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        if (arguments != null) {
            category = arguments.getString(ARG_CATEGORY, category);
        }
        return true;
    }

    private String getTitleText() {
        if (category == null) {
            return "Ghostgram";
        }
        switch (category) {
            case CATEGORY_GHOST:
                return "Режим призрака";
            case CATEGORY_PRIVACY:
                return "Приватность";
            case CATEGORY_MESSAGES:
                return "Сообщения";
            case CATEGORY_VOICE:
                return "Настройки голоса";
            case CATEGORY_PROFILE:
                return "Профиль";
            case CATEGORY_ANIMATIONS:
                return "Анимации";
            case CATEGORY_PERFORMANCE:
                return "Производительность";
            case CATEGORY_ADVANCED:
                return "Дополнительно";
            case CATEGORY_ABOUT:
                return "О приложении";
            default:
                return "Ghostgram";
        }
    }

    @Override
    public View createView(Context context) {
        ModConfig.addListener(modConfigListener);
        actionBar.setAddToContainer(false);
        actionBar.setVisibility(View.GONE);

        root = new FrameLayout(context);
        root.setBackground(ModWallpaperManager.createDrawable(true));
        glassManager = new GhostGlassManager(root);

        scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        content = GhostUI.vertical(context);
        scrollView.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        toolbar = GhostComponents.toolbar(context, getTitleText(), this::finishFragment, this::showSearchDialog);
        root.addView(toolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
        ));

        insetTop = AndroidUtilities.statusBarHeight;
        insetBottom = AndroidUtilities.navigationBarHeight;
        applyInsets();
        buildContent(context);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final Insets systemInsets = AndroidUtilities.getDefaultWindowInsets(insets, false);
            insetTop = systemInsets.top;
            insetBottom = systemInsets.bottom;
            applyInsets();
            return WindowInsetsCompat.CONSUMED;
        });
        return fragmentView = root;
    }

    private void applyInsets() {
        if (toolbar != null) {
            toolbar.setPadding(dp(getContext(), 14), insetTop + dp(getContext(), 6),
                    dp(getContext(), 14), dp(getContext(), 8));
        }
        if (content != null) {
            content.setPadding(dp(getContext(), 14), insetTop + dp(getContext(), 78),
                    dp(getContext(), 14), insetBottom + dp(getContext(), 36));
        }
    }

    private void rebuildContent() {
        if (content == null || getContext() == null) {
            return;
        }
        int scrollY = scrollView != null ? scrollView.getScrollY() : 0;
        buildContent(getContext());
        if (scrollView != null) {
            scrollView.post(() -> scrollView.scrollTo(0, scrollY));
        }
    }

    private void buildContent(Context context) {
        content.removeAllViews();
        if (category == null) {
            buildRoot(context);
        } else {
            buildCategory(context, category);
        }
    }

    private void buildRoot(Context context) {
        content.addView(GhostComponents.hero(context, true, GhostVersion.getFullVersion(context),
                this::checkUpdates), full());

        LinearLayout tiles = GhostComponents.quickTiles(context,
                GhostComponents.quickTile(context, glassManager, GhostIconView.Icon.PALETTE,
                        "Оформление", "Цвета и обои", () -> presentFragment(new ModSettingsActivity())),
                GhostComponents.quickTile(context, glassManager, GhostIconView.Icon.GLASS,
                        "Liquid Glass", "Стекло и эффекты", () -> presentFragment(new ModSettingsActivity())));
        content.addView(tiles, full(context, 12));

        content.addView(GhostComponents.sectionCompact(context, "ВОЗМОЖНОСТИ"), full());
        LinearLayout features = GhostComponents.group(context, glassManager);
        addRow(features, context, GhostIconView.Icon.GHOST, "Режим призрака", null, null,
                () -> openCategory(CATEGORY_GHOST));
        addRow(features, context, GhostIconView.Icon.LOCK, "Приватность", null, null,
                () -> openCategory(CATEGORY_PRIVACY));
        addRow(features, context, GhostIconView.Icon.MESSAGE, "Сообщения", null, null,
                () -> openCategory(CATEGORY_MESSAGES));
        addRow(features, context, GhostIconView.Icon.MIC,
                "Настройки голоса", null, getVoicePresetName(),
                () -> openCategory(CATEGORY_VOICE));
        addRow(features, context, GhostIconView.Icon.USER, "Профиль", null, null,
                () -> openCategory(CATEGORY_PROFILE));
        addRow(features, context, GhostIconView.Icon.SPARKLES, "Анимации", null, null,
                () -> openCategory(CATEGORY_ANIMATIONS));
        addRow(features, context, GhostIconView.Icon.ZAP, "Производительность", null, null,
                () -> openCategory(CATEGORY_PERFORMANCE));
        content.addView(features, full());

        content.addView(GhostComponents.sectionCompact(context, "ИНТЕРФЕЙС"), full());
        LinearLayout uiGroup = GhostComponents.group(context, glassManager);
        addSwitch(uiGroup, context, GhostIconView.Icon.CHAT, "Компактный список",
                "Уменьшенная высота диалогов", GhostConfig.compactDialogs, checked -> {
                    GhostConfig.compactDialogs = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(uiGroup, context, GhostIconView.Icon.ONLINE, "Индикатор онлайн",
                "Показывать ваш статус онлайн", !GhostConfig.hideOnlineStatus, checked -> {
                    GhostConfig.hideOnlineStatus = !checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(uiGroup, context, GhostIconView.Icon.SPARKLES, "Анимации",
                "Плавные переходы Ghost UI", GhostConfig.ghostUiAnimations, checked -> {
                    GhostConfig.ghostUiAnimations = checked;
                    GhostConfig.saveConfig();
                });
        final SharedPreferences launchPrefs = context.getSharedPreferences("ghost_launch", Context.MODE_PRIVATE);
        addSwitch(uiGroup, context, GhostIconView.Icon.GHOST, "Анимация запуска",
                "Ghost-превью при холодном старте приложения",
                launchPrefs.getBoolean("enabled", true), checked ->
                        launchPrefs.edit().putBoolean("enabled", checked).apply());
        addSwitch(uiGroup, context, GhostIconView.Icon.EYE_OFF, "Ghost Peek",
                "Предпросмотр чата долгим нажатием на аватар", GhostConfig.ghostPeekEnabled, checked -> {
                    GhostConfig.ghostPeekEnabled = checked;
                    GhostConfig.saveConfig();
                });
        addRow(uiGroup, context, GhostIconView.Icon.GHOST, "Ghost Island",
                "Интерактивная капсула активности", null,
                () -> presentFragment(new org.telegram.ui.ghost.island.GhostIslandSettingsFragment()));
        addRow(uiGroup, context, GhostIconView.Icon.PALETTE, "Фон и глубина",
                "Свои обои и эффект глубины", null,
                () -> presentFragment(new org.telegram.ui.ghost.wallpaper.GhostWallpaperSettingsActivity()));
        content.addView(uiGroup, full());

        content.addView(GhostComponents.sectionCompact(context, "ПРИЛОЖЕНИЕ"), full());
        LinearLayout appGroup = GhostComponents.group(context, glassManager);
        addRow(appGroup, context, GhostIconView.Icon.DOWNLOAD, "Обновления",
                null, GhostVersion.getName(context), this::checkUpdates);
        addSwitch(appGroup, context, GhostIconView.Icon.WIFI, "Только по Wi-Fi", null,
                GhostConfig.updateWifiOnly, checked -> {
                    GhostConfig.updateWifiOnly = checked;
                    GhostConfig.saveConfig();
                });
        addRow(appGroup, context, GhostIconView.Icon.SETTINGS, "Дополнительно", null, null,
                () -> openCategory(CATEGORY_ADVANCED));
        addRow(appGroup, context, GhostIconView.Icon.INFO, "О приложении", null, null,
                () -> openCategory(CATEGORY_ABOUT));
        content.addView(appGroup, full());
        content.addView(GhostUI.space(context, 20));
    }

    private void buildCategory(Context context, String cat) {
        switch (cat) {
            case CATEGORY_GHOST:
                buildGhostCategory(context);
                break;
            case CATEGORY_PRIVACY:
                buildPrivacyCategory(context);
                break;
            case CATEGORY_MESSAGES:
                buildMessagesCategory(context);
                break;
            case CATEGORY_VOICE:
                buildVoiceCategory(context);
                break;
            case CATEGORY_PROFILE:
                buildProfileCategory(context);
                break;
            case CATEGORY_ANIMATIONS:
                buildAnimationsCategory(context);
                break;
            case CATEGORY_PERFORMANCE:
                buildPerformanceCategory(context);
                break;
            case CATEGORY_ADVANCED:
                buildAdvancedCategory(context);
                break;
            case CATEGORY_ABOUT:
                buildAboutCategory(context);
                break;
            default:
                buildRoot(context);
                break;
        }
        content.addView(GhostUI.space(context, 20));
    }

    private LinearLayout newCategoryGroup(Context context, String sectionTitle) {
        content.addView(GhostComponents.sectionCompact(context, sectionTitle), full());
        LinearLayout group = GhostComponents.group(context, glassManager);
        content.addView(group, full());
        return group;
    }

    private void buildGhostCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "РЕЖИМ ПРИЗРАКА");
        addSwitch(group, context, GhostIconView.Icon.GHOST, "Мастер Ghost Mode",
                "Скрытный режим во всех чатах", GhostConfig.ghostModeEnabled, checked -> {
                    GhostConfig.ghostModeEnabled = checked;
                    GhostConfig.saveConfig();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostModeChanged);
                });
        addSwitch(group, context, GhostIconView.Icon.GHOST, "Кнопка быстрого режима в чатах",
                "Значок призрака в верхней панели", GhostConfig.showGhostButton, checked -> {
                    GhostConfig.showGhostButton = checked;
                    GhostConfig.saveConfig();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostModeChanged);
                });
        addSwitch(group, context, GhostIconView.Icon.CHECK, "Не отправлять прочтение",
                "Без синих галочек", GhostConfig.hideReadReceipts, checked -> {
                    GhostConfig.hideReadReceipts = checked;
                    GhostConfig.saveConfig();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostModeChanged);
                });
        addSwitch(group, context, GhostIconView.Icon.MESSAGE, "Скрывать «печатает...»",
                "И запись голосового", GhostConfig.hideTypingStatus, checked -> {
                    GhostConfig.hideTypingStatus = checked;
                    GhostConfig.saveConfig();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostModeChanged);
                });
        addSwitch(group, context, GhostIconView.Icon.MIC, "Скрывать запись голоса",
                "Не показывать «записывает голосовое...»", GhostConfig.hideRecordingStatus, checked -> {
                    GhostConfig.hideRecordingStatus = checked;
                    GhostConfig.saveConfig();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostModeChanged);
                });

        LinearLayout anti = newCategoryGroup(context, "АНТИ-УДАЛЕНИЕ");
        addSwitch(anti, context, GhostIconView.Icon.STORAGE,
                "Сохранять удалённые сообщения", "Помечать удалённые сообщения",
                GhostConfig.antiDeleteEnabled, checked -> {
                    GhostConfig.antiDeleteEnabled = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(anti, context, GhostIconView.Icon.CHECK, "Значок удалённого сообщения",
                "Показывать иконку у удалённых сообщений", GhostConfig.antiDeleteShowIcon, checked -> {
                    GhostConfig.antiDeleteShowIcon = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(anti, context, GhostIconView.Icon.SPARKLES, "История редактирований",
                "Сохранять предыдущие версии сообщений", GhostConfig.antiEditEnabled, checked -> {
                    GhostConfig.antiEditEnabled = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildPrivacyCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "ПРИВАТНОСТЬ");
        addSwitch(group, context, GhostIconView.Icon.LOCK, "Разрешить скриншоты",
                "Обход FLAG_SECURE в секретных чатах", GhostConfig.allowScreenshots, checked -> {
                    GhostConfig.allowScreenshots = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(group, context, GhostIconView.Icon.USER, "Скрыть номер телефона",
                "Маскировать телефон в профиле и настройках", GhostConfig.hidePhoneNumber, checked -> {
                    GhostConfig.hidePhoneNumber = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(group, context, GhostIconView.Icon.PHONE, "Показывать свой номер",
                "Визуально подменяет номер (на сервере не меняется)", GhostConfig.customPhoneEnabled, checked -> {
                    GhostConfig.customPhoneEnabled = checked;
                    GhostConfig.saveConfig();
                });
        addRow(group, context, GhostIconView.Icon.PHONE, "Свой номер телефона",
                TextUtils.isEmpty(GhostConfig.customPhone) ? "Не задан" : GhostConfig.customPhone,
                this::showCustomPhoneDialog);
        addSwitch(group, context, GhostIconView.Icon.MONITOR, "Подмена геолокации",
                "Подставлять фейковые координаты при отправке локации", GhostConfig.fakeLocationEnabled, checked -> {
                    GhostConfig.fakeLocationEnabled = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildMessagesCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "СООБЩЕНИЯ");
        addSwitch(group, context, GhostIconView.Icon.MESSAGE, "Пересылка из защищённых чатов",
                "Обход noforwards: отправка копией", GhostConfig.bypassNoForwards, checked -> {
                    GhostConfig.bypassNoForwards = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(group, context, GhostIconView.Icon.USER, "Пересылка без имени",
                "Пункт «Без имени» в меню сообщений", GhostConfig.forwardNoAuthorEnabled, checked -> {
                    GhostConfig.forwardNoAuthorEnabled = checked;
                    GhostConfig.saveConfig();
                });
        addSwitch(group, context, GhostIconView.Icon.CHAT, "Скрыть рекомендации каналов",
                "Убирает блок рекомендованных каналов", GhostConfig.hideChannelRecommendations, checked -> {
                    GhostConfig.hideChannelRecommendations = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildVoiceCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "ГОЛОСОВОЙ ЭФФЕКТ");
        for (int i = 0; i < VoiceChangerDSP.PRESET_NAMES.length; i++) {
            final int preset = i;
            addRow(group, context, GhostIconView.Icon.MIC, VoiceChangerDSP.PRESET_NAMES[i],
                    i == 0 ? "Без изменения голоса" : "Эффект для звонков и голосовых",
                    GhostConfig.voiceChangerPreset == i ? "Выбран" : null, () -> {
                        VoiceChangerDSP.setPreset(preset);
                        rebuildContent();
                    });
        }
    }

    private void buildProfileCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "ПРОФИЛЬ");
        addRow(group, context, GhostIconView.Icon.SPARKLES, "Локальные подарки и NFT usernames",
                "Только у вас", () -> presentFragment(new LocalProfileActivity(currentAccount,
                        getUserConfig().getClientUserId())));
        addSwitch(group, context, GhostIconView.Icon.USER, "Показывать ID в профиле",
                "Отображать Telegram ID в чужих профилях, группах и каналах",
                GhostConfig.showProfileId, checked -> {
                    GhostConfig.showProfileId = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildAnimationsCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "АНИМАЦИИ");
        addSwitch(group, context, GhostIconView.Icon.SPARKLES, "Анимации интерфейса",
                "Плавные переходы, нажатия и переключатели Ghost UI",
                GhostConfig.ghostUiAnimations, checked -> {
                    GhostConfig.ghostUiAnimations = checked;
                    GhostConfig.saveConfig();
                });
        final SharedPreferences launchPrefs = context.getSharedPreferences("ghost_launch", Context.MODE_PRIVATE);
        addSwitch(group, context, GhostIconView.Icon.GHOST, "Анимация запуска",
                "Ghost-превью при холодном старте приложения",
                launchPrefs.getBoolean("enabled", true), checked ->
                        launchPrefs.edit().putBoolean("enabled", checked).apply());
    }

    private void buildPerformanceCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "ПРОИЗВОДИТЕЛЬНОСТЬ");
        addSwitch(group, context, GhostIconView.Icon.ZAP, "Принудительно 120 Гц",
                "Максимальная плавность на дисплее", GhostConfig.force120Hz, checked -> {
                    GhostConfig.force120Hz = checked;
                    GhostConfig.saveConfig();
                    if (checked && getParentActivity() != null) {
                        Display120HzFix.applyHighRefreshRate(getParentActivity());
                    }
                });
        addSwitch(group, context, GhostIconView.Icon.GLASS, "Отключить размытие",
                "Не использовать blur в Liquid Glass", GhostConfig.disableBlur, checked -> {
                    GhostConfig.disableBlur = checked;
                    GhostConfig.saveConfig();
                    if (glassManager != null) glassManager.invalidate();
                });
        addSwitch(group, context, GhostIconView.Icon.MONITOR, "Отключить Stories",
                "Скрыть истории в интерфейсе", GhostConfig.disableStories, checked -> {
                    GhostConfig.disableStories = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildAdvancedCategory(Context context) {
        LinearLayout group = newCategoryGroup(context, "ДОПОЛНИТЕЛЬНО");
        addSwitch(group, context, GhostIconView.Icon.MONITOR, "Подмена устройства",
                "Применяется при следующем подключении (перезапустите приложение)",
                GhostConfig.deviceSpoofEnabled, checked -> {
                    GhostConfig.deviceSpoofEnabled = checked;
                    GhostConfig.saveConfig();
                });
        int idx = GhostConfig.deviceSpoofIndex;
        String presetName = idx >= 0 && idx < GhostConfig.DEVICE_PRESETS.length
                ? GhostConfig.DEVICE_PRESETS[idx][0] : "";
        addRow(group, context, GhostIconView.Icon.SETTINGS, "Пресет устройства", presetName,
                this::showDevicePresetDialog);
        addSwitch(group, context, GhostIconView.Icon.DOWNLOAD, "Сохранять ограниченный контент",
                "Разрешить сохранение медиа с ограничениями", GhostConfig.allowSaveMedia, checked -> {
                    GhostConfig.allowSaveMedia = checked;
                    GhostConfig.saveConfig();
                });
    }

    private void buildAboutCategory(Context context) {
        content.addView(GhostComponents.hero(context, true, GhostVersion.getFullVersion(context),
                this::checkUpdates), full());
        content.addView(GhostUI.space(context, 12));
        LinearLayout group = GhostComponents.group(context, glassManager);
        content.addView(group, full());
        addRow(group, context, GhostIconView.Icon.INFO, "Версия приложения",
                GhostVersion.getName(context), null, null);
        addRow(group, context, GhostIconView.Icon.SETTINGS, "Код сборки",
                String.valueOf(GhostVersion.getCode(context)), null, null);
        addRow(group, context, GhostIconView.Icon.DOWNLOAD, "Проверить обновления",
                null, this::checkUpdates);
        TextView note = GhostUI.text(context,
                "Ghostgram — модифицированный Telegram для Android. Все существующие настройки и ключи сохранены.",
                13, GhostUI.SECONDARY, false);
        note.setLineSpacing(dp(context, 2), 1f);
        note.setPadding(0, dp(context, 12), 0, 0);
        content.addView(note, full());
    }

    private String getVoicePresetName() {
        int p = GhostConfig.voiceChangerPreset;
        return p >= 0 && p < VoiceChangerDSP.PRESET_NAMES.length ? VoiceChangerDSP.PRESET_NAMES[p] : "";
    }

    private GhostComponents.SettingRow addRow(LinearLayout parent, Context context,
                                              GhostIconView.Icon icon, String title, String subtitle,
                                              Runnable action) {
        return addRow(parent, context, icon, title, subtitle, null, action);
    }

    private GhostComponents.SettingRow addRow(LinearLayout parent, Context context,
                                              GhostIconView.Icon icon, String title, String subtitle,
                                              String value, Runnable action) {
        GhostComponents.divider(parent);
        GhostComponents.SettingRow row = GhostComponents.row(context, icon, title, subtitle, value, action);
        parent.addView(row, full());
        return row;
    }

    private void addSwitch(LinearLayout parent, Context context, GhostIconView.Icon icon,
                           String title, String subtitle, boolean checked,
                           GhostSwitch.OnChangedListener listener) {
        GhostComponents.divider(parent);
        GhostComponents.SettingRow row = GhostComponents.switchRow(context, icon, title, subtitle, checked, listener);
        parent.addView(row, full());
    }

    private void openCategory(String cat) {
        presentFragment(newInstance(cat));
    }

    private void checkUpdates() {
        GhostUpdateManager.check(true, getParentActivity(), true);
    }

    private void showSearchDialog() {
        final Activity activity = getParentActivity();
        if (activity == null) {
            return;
        }
        final String[] titles = new String[]{
                "Режим призрака", "Приватность", "Сообщения", "Настройки голоса",
                "Профиль", "Анимации", "Производительность", "Дополнительно",
                "О приложении", "Оформление и обои", "Liquid Glass", "Проверить обновления"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Поиск по настройкам");
        builder.setItems(titles, (dialog, which) -> {
            switch (which) {
                case 0:
                    openCategory(CATEGORY_GHOST);
                    break;
                case 1:
                    openCategory(CATEGORY_PRIVACY);
                    break;
                case 2:
                    openCategory(CATEGORY_MESSAGES);
                    break;
                case 3:
                    openCategory(CATEGORY_VOICE);
                    break;
                case 4:
                    openCategory(CATEGORY_PROFILE);
                    break;
                case 5:
                    openCategory(CATEGORY_ANIMATIONS);
                    break;
                case 6:
                    openCategory(CATEGORY_PERFORMANCE);
                    break;
                case 7:
                    openCategory(CATEGORY_ADVANCED);
                    break;
                case 8:
                    openCategory(CATEGORY_ABOUT);
                    break;
                case 9:
                case 10:
                    presentFragment(new ModSettingsActivity());
                    break;
                case 11:
                    checkUpdates();
                    break;
                default:
                    break;
            }
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    private void showCustomPhoneDialog() {
        if (getParentActivity() == null) return;
        final EditText editText = new EditText(getParentActivity());
        editText.setSingleLine(true);
        editText.setInputType(InputType.TYPE_CLASS_PHONE);
        editText.setHint("+7 999 123 45 67");
        editText.setText(GhostConfig.customPhone);
        editText.setSelection(editText.getText().length());
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        FrameLayout container = new FrameLayout(getParentActivity());
        int pad = AndroidUtilities.dp(24);
        container.setPadding(pad, AndroidUtilities.dp(8), pad, 0);
        container.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Свой номер телефона");
        builder.setView(container);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            GhostConfig.customPhone = editText.getText().toString().trim();
            GhostConfig.saveConfig();
            rebuildContent();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    private void showDevicePresetDialog() {
        if (getParentActivity() == null) return;
        final String[] names = new String[GhostConfig.DEVICE_PRESETS.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = GhostConfig.DEVICE_PRESETS[i][0];
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Пресет устройства");
        builder.setItems(names, (dialog, which) -> {
            GhostConfig.deviceSpoofIndex = which;
            GhostConfig.saveConfig();
            rebuildContent();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listResumedOnce) {
            rebuildContent();
        } else {
            listResumedOnce = true;
        }
    }
    private boolean listResumedOnce;

    @Override
    public void onFragmentDestroy() {
        ModConfig.removeListener(modConfigListener);
        if (glassManager != null) {
            glassManager.release();
            glassManager = null;
        }
        super.onFragmentDestroy();
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return false;
    }

    @Override
    public boolean isLightStatusBar() {
        return false;
    }
}
