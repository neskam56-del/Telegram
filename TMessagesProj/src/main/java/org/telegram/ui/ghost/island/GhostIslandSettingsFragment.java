package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ghostgram.ModWallpaperManager;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColorPicker;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ghost.design.GhostComponents;
import org.telegram.ui.ghost.design.GhostGlassManager;
import org.telegram.ui.ghost.design.GhostIconView;
import org.telegram.ui.ghost.design.GhostSliderRow;
import org.telegram.ui.ghost.design.GhostSwitch;
import org.telegram.ui.ghost.design.GhostUI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.telegram.ui.ghost.design.GhostUI.dp;
import static org.telegram.ui.ghost.design.GhostUI.full;

/**
 * Настройки Ghost Island в дизайне Ghost UI 2.0 (BaseFragment, не Activity).
 * Содержит живой предпросмотр, стили, геометрию, цвета, анимации, жесты,
 * приватность, приоритеты событий, пользовательские материалы и профили.
 */
public class GhostIslandSettingsFragment extends BaseFragment implements GhostIslandConfig.Listener {

    private static final int REQUEST_PICK_BACKGROUND = 9301;
    private static final int REQUEST_PICK_FONT = 9302;
    private static final int REQUEST_PICK_ICON = 9303;

    private static final String[] DEMO_NAMES = {
            "Музыка", "Загрузка", "Отправка", "Звонок", "Запись", "Подключение", "Обновление", "APK"
    };

    private FrameLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private LinearLayout toolbar;
    private GhostGlassManager glassManager;
    private GhostIslandView previewView;
    private FrameLayout previewHost;
    private final ArrayList<GhostUI.GhostButton> demoButtons = new ArrayList<>();
    private int insetTop, insetBottom;
    private int demoIndex = 0;
    private boolean previewExpanded = false;
    private String pendingIconKey;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        GhostIslandConfig.init(ApplicationContextHolder.get());
        GhostIslandConfig.addListener(this);
        return true;
    }

    private static final class ApplicationContextHolder {
        static Context get() {
            return org.telegram.messenger.ApplicationLoader.applicationContext;
        }
    }

    @Override
    public void onFragmentDestroy() {
        GhostIslandConfig.removeListener(this);
        if (previewView != null) {
            previewView.release();
            previewView = null;
        }
        if (glassManager != null) {
            glassManager.release();
            glassManager = null;
        }
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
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
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toolbar = GhostComponents.toolbar(context, "Ghost Island", this::finishFragment, null);
        root.addView(toolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        insetTop = AndroidUtilities.statusBarHeight;
        insetBottom = AndroidUtilities.navigationBarHeight;
        applyInsets();
        buildContent(context);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final androidx.core.graphics.Insets systemInsets = AndroidUtilities.getDefaultWindowInsets(insets, false);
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
                    dp(getContext(), 14), insetBottom + dp(getContext(), 40));
        }
    }

    private void rebuildContent() {
        if (content == null || getContext() == null) return;
        int y = scrollView != null ? scrollView.getScrollY() : 0;
        buildContent(getContext());
        if (scrollView != null) {
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }
    }

    @Override
    public void onGhostIslandConfigChanged() {
        refreshPreview();
        if (glassManager != null) glassManager.invalidate();
        if (root != null) root.invalidate();
    }

    private void refreshPreview() {
        if (previewView == null) return;
        previewView.applyConfig();
        previewView.bindEvent(buildPreviewEvent(), previewExpanded);
        previewView.invalidate();
        if (glassManager != null) glassManager.invalidate();
    }

    // ============================================================ UI

    private void buildContent(Context context) {
        content.removeAllViews();
        buildPreviewCard(context);
        buildMainSwitch(context);
        buildStyleSection(context);
        buildProfilesSection(context);
        buildGeometrySection(context);
        buildColorsSection(context);
        buildVisibilitySection(context);
        buildAnimationsSection(context);
        buildContentTogglesSection(context);
        buildGesturesSection(context);
        buildPrioritySection(context);
        buildPrivacySection(context);
        buildCustomAssetsSection(context);
        buildResetSection(context);
        content.addView(GhostUI.space(context, 24));
        updateSettingsEnabledState();
    }

    private void updateSettingsEnabledState() {
        if (content == null) return;
        for (int i = 3; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            setViewTreeEnabled(child, GhostIslandConfig.enabled);
            child.setAlpha(GhostIslandConfig.enabled ? 1f : 0.45f);
        }
    }

    private void setViewTreeEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setViewTreeEnabled(group.getChildAt(i), enabled);
            }
        }
    }

    private LinearLayout newGroup(Context context, String title) {
        content.addView(GhostComponents.sectionCompact(context, title), full());
        LinearLayout group = GhostComponents.group(context, glassManager);
        content.addView(group, full());
        return group;
    }

    private GhostComponents.SettingRow addRow(LinearLayout parent, GhostIconView.Icon icon,
                                              String title, String subtitle, String value, Runnable action) {
        GhostComponents.divider(parent);
        GhostComponents.SettingRow row = GhostComponents.row(getContext(), icon, title, subtitle, value, action);
        parent.addView(row, full());
        return row;
    }

    private void addSwitch(LinearLayout parent, GhostIconView.Icon icon, String title, String subtitle,
                           boolean checked, GhostSwitch.OnChangedListener listener) {
        GhostComponents.divider(parent);
        GhostComponents.SettingRow row = GhostComponents.switchRow(getContext(), icon, title, subtitle, checked, listener);
        parent.addView(row, full());
    }

    private GhostSliderRow addSlider(LinearLayout parent, String title, int min, int max, String unit,
                                     int value, final int defaultValue,
                                     final SliderSetter setter) {
        GhostComponents.divider(parent);
        GhostSliderRow row = new GhostSliderRow(getContext(), title, min, max, unit, value, (v, stop) -> {
            setter.onChanged(v);
            refreshPreview();
            if (stop) {
                GhostIslandConfig.save();
            }
        });
        row.setOnLongClickListener(v -> {
            setter.onChanged(defaultValue);
            row.setValue(defaultValue, false);
            GhostIslandConfig.save();
            refreshPreview();
            try {
                android.widget.Toast.makeText(getContext(), title + ": сброшено", android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {
            }
            return true;
        });
        parent.addView(row, full());
        return row;
    }

    private interface SliderSetter {
        void onChanged(int value);
    }

    // ------------------------------------------------------------ preview

    private void buildPreviewCard(Context context) {
        LinearLayout card = GhostComponents.group(context, glassManager);
        card.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));

        TextView header = GhostUI.text(context, "Живой предпросмотр", 14, GhostUI.TEXT, true);
        card.addView(header, full());

        previewHost = new FrameLayout(context);
        previewHost.setMinimumHeight(dp(context, 205));
        card.addView(previewHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 205)));

        if (previewView != null) {
            previewView.release();
        }
        previewView = new GhostIslandView(context);
        previewView.setCallback(new GhostIslandView.Callback() {
            @Override
            public void onIslandTap() {
                previewExpanded = !previewExpanded;
                refreshPreview();
            }

            @Override
            public void onIslandDoubleTap() {
                previewExpanded = !previewExpanded;
                refreshPreview();
            }

            @Override
            public void onIslandLongPress() {
                previewExpanded = !previewExpanded;
                refreshPreview();
            }

            @Override
            public void onIslandSwipe(int direction) {
                if (direction == GhostIslandView.SWIPE_LEFT) {
                    demoIndex = (demoIndex + 1) % DEMO_NAMES.length;
                } else if (direction == GhostIslandView.SWIPE_RIGHT) {
                    demoIndex = (demoIndex - 1 + DEMO_NAMES.length) % DEMO_NAMES.length;
                } else if (direction == GhostIslandView.SWIPE_UP) {
                    previewExpanded = false;
                } else if (direction == GhostIslandView.SWIPE_DOWN) {
                    previewExpanded = true;
                }
                updateDemoSelection();
                refreshPreview();
            }

            @Override
            public void onIslandDragStart() {
            }

            @Override
            public void onIslandDragMove(float dx, float dy) {
                previewView.setTranslationX(dx);
                previewView.setTranslationY(dy);
            }

            @Override
            public void onIslandDragEnd() {
                previewView.animate().translationX(0).translationY(0).setDuration(180).start();
            }

            @Override
            public void onIslandAction(GhostIslandEvent.Action action) {
                if (action != null && action.configAction == GhostIslandConfig.ACTION_PRIMARY) {
                    // В предпросмотре основное действие просто переключает состояние.
                    previewExpanded = !previewExpanded;
                    refreshPreview();
                }
            }

            @Override
            public void onIslandExpandedChanged(boolean expanded) {
                previewExpanded = expanded;
            }
        });
        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        previewHost.addView(previewView, previewParams);
        previewView.setShowing(true);
        previewView.bindEvent(buildPreviewEvent(), previewExpanded);

        HorizontalScrollView scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(context);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(context, 2), dp(context, 8), dp(context, 2), dp(context, 2));
        demoButtons.clear();
        for (int i = 0; i < DEMO_NAMES.length; i++) {
            final int index = i;
            GhostUI.GhostButton chip = GhostUI.button(context, DEMO_NAMES[i], GhostUI.ACCENT);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            chip.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
            chip.setOnClickListener(v -> {
                demoIndex = index;
                updateDemoSelection();
                refreshPreview();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 36));
            lp.rightMargin = dp(context, 6);
            chips.addView(chip, lp);
            demoButtons.add(chip);
        }
        scroller.addView(chips, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroller, full());
        updateDemoSelection();
        content.addView(card, full());
    }

    private void updateDemoSelection() {
        for (int i = 0; i < demoButtons.size(); i++) {
            GhostUI.GhostButton chip = demoButtons.get(i);
            boolean selected = i == demoIndex;
            chip.setColor(selected ? GhostUI.ACCENT : 0xFF8E90A5);
            chip.setAlpha(selected ? 1f : 0.8f);
        }
    }

    private GhostIslandEvent buildPreviewEvent() {
        GhostIslandEvent event;
        switch (demoIndex) {
            case 0: {
                event = new GhostIslandEvent("preview:music", GhostIslandEvent.GROUP_MUSIC);
                event.title = "Ghost Island";
                event.subtitle = "Ghostgram · демо-трек";
                event.icon = GhostIconView.Icon.MUSIC;
                event.progress = 0.42f;
                event.elapsedText = "1:24 / 3:20";
                event.showEqualizer = true;
                event.persistent = true;
                event.addControl("p_prev", GhostIconView.Icon.PREV, "Предыдущий трек", GhostIslandConfig.ACTION_SKIP_BACK, () -> {});
                event.addControl("p_play", GhostIconView.Icon.PAUSE, "Пауза", GhostIslandConfig.ACTION_PRIMARY, () -> {}, true);
                event.addControl("p_next", GhostIconView.Icon.NEXT, "Следующий трек", GhostIslandConfig.ACTION_SKIP, () -> {});
                event.addAction("p_player", GhostIconView.Icon.MUSIC, "Плеер", GhostIslandConfig.ACTION_OPEN, () -> {});
                break;
            }
            case 1: {
                event = new GhostIslandEvent("preview:download", GhostIslandEvent.GROUP_DOWNLOAD);
                event.title = GhostIslandConfig.showFileNames ? "Ghostgram-demo.apk" : "Загрузка файла";
                event.subtitle = previewDetails("63%", "2.4 МБ/с", "24.6 МБ / 39.1 МБ", "~6 с");
                event.icon = GhostIconView.Icon.DOWNLOAD;
                event.progress = 0.63f;
                event.persistent = true;
                event.addAction("p_cancel", GhostIconView.Icon.CLOSE, "Отменить", GhostIslandConfig.ACTION_CANCEL, () -> {});
                event.addAction("p_open", GhostIconView.Icon.FOLDER, "Загрузки", GhostIslandConfig.ACTION_OPEN, () -> {});
                break;
            }
            case 2: {
                event = new GhostIslandEvent("preview:upload", GhostIslandEvent.GROUP_UPLOAD);
                event.title = GhostIslandConfig.showFileNames ? "video_2026.mp4" : "Отправка видео";
                event.subtitle = previewDetails("37%", "1.8 МБ/с", "18.5 МБ / 50.0 МБ", "~18 с");
                event.icon = GhostIconView.Icon.VIDEO;
                event.progress = 0.37f;
                event.persistent = true;
                event.addAction("p_cancel", GhostIconView.Icon.CLOSE, "Отменить", GhostIslandConfig.ACTION_CANCEL, () -> {});
                event.addAction("p_chat", GhostIconView.Icon.CHAT, "Открыть чат", GhostIslandConfig.ACTION_OPEN, () -> {});
                break;
            }
            case 3: {
                event = new GhostIslandEvent("preview:call", GhostIslandEvent.GROUP_CALL);
                event.title = GhostIslandConfig.privacyHideName ? "Скрыто" : "Алексей";
                event.subtitle = "Звонок";
                event.icon = GhostIconView.Icon.PHONE;
                event.elapsedText = "01:42";
                event.showEqualizer = true;
                event.audioLevel = 0.45f;
                event.persistent = true;
                event.addControl("p_mute", GhostIconView.Icon.MIC, "Микрофон", GhostIslandConfig.ACTION_MUTE, () -> {});
                event.addControl("p_speaker", GhostIconView.Icon.SPEAKER, "Динамик", GhostIslandConfig.ACTION_SPEAKER, () -> {});
                event.addControl("p_end", GhostIconView.Icon.PHONE_OFF, "Завершить", GhostIslandConfig.ACTION_END_CALL, () -> {});
                event.addAction("p_open_call", GhostIconView.Icon.PHONE, "Открыть звонок", GhostIslandConfig.ACTION_OPEN, () -> {});
                event.addAction("p_end2", GhostIconView.Icon.PHONE_OFF, "Завершить", GhostIslandConfig.ACTION_END_CALL, () -> {});
                break;
            }
            case 4: {
                event = new GhostIslandEvent("preview:recording", GhostIslandEvent.GROUP_RECORDING);
                event.title = "Голосовое сообщение";
                event.subtitle = "Идёт запись";
                event.icon = GhostIconView.Icon.MIC;
                event.elapsedText = "00:17";
                event.showEqualizer = true;
                event.audioLevel = 0.62f;
                event.persistent = true;
                event.addControl("p_rec_pause", GhostIconView.Icon.PAUSE, "Пауза", GhostIslandConfig.ACTION_PAUSE_RECORD, () -> {});
                event.addControl("p_rec_cancel", GhostIconView.Icon.CLOSE, "Отменить", GhostIslandConfig.ACTION_CANCEL, () -> {});
                event.addControl("p_rec_send", GhostIconView.Icon.CHECK, "Отправить", GhostIslandConfig.ACTION_PRIMARY, () -> {});
                event.addAction("p_rec_send2", GhostIconView.Icon.CHECK, "Отправить", GhostIslandConfig.ACTION_PRIMARY, () -> {});
                event.addAction("p_rec_cancel2", GhostIconView.Icon.CLOSE, "Отменить", GhostIslandConfig.ACTION_CANCEL, () -> {});
                break;
            }
            case 5: {
                event = new GhostIslandEvent("preview:connection", GhostIslandEvent.GROUP_CONNECTION);
                event.title = "Соединение";
                event.subtitle = "Ожидание сети";
                event.icon = GhostIconView.Icon.WIFI;
                event.persistent = true;
                event.addAction("p_proxy", GhostIconView.Icon.SETTINGS, "Прокси", GhostIslandConfig.ACTION_OPEN, () -> {});
                break;
            }
            case 6: {
                event = new GhostIslandEvent("preview:update", GhostIslandEvent.GROUP_UPDATE);
                event.title = "Доступна новая версия";
                event.subtitle = "Ghostgram 13.2.2 (7301)";
                event.icon = GhostIconView.Icon.GHOST;
                event.persistent = true;
                event.addAction("p_download", GhostIconView.Icon.DOWNLOAD, "Скачать", GhostIslandConfig.ACTION_PRIMARY, () -> {});
                event.addAction("p_later", GhostIconView.Icon.CLOCK, "Позже", GhostIslandConfig.ACTION_DISMISS, () -> {});
                event.addAction("p_more", GhostIconView.Icon.LINK, "Открыть", GhostIslandConfig.ACTION_OPEN, () -> {});
                break;
            }
            default: {
                event = new GhostIslandEvent("preview:apk", GhostIslandEvent.GROUP_APK_DOWNLOAD);
                event.title = "Скачивание 13.2.2";
                event.subtitle = previewDetails("72%", "3.1 МБ/с", "26.0 МБ / 36.1 МБ", "~3 с");
                event.icon = GhostIconView.Icon.DOWNLOAD;
                event.progress = 0.72f;
                event.persistent = true;
                event.addAction("p_apk_cancel", GhostIconView.Icon.CLOSE, "Отменить", GhostIslandConfig.ACTION_CANCEL, () -> {});
                break;
            }
        }
        return event;
    }

    private String previewDetails(String percent, String speed, String size, String eta) {
        StringBuilder sb = new StringBuilder();
        if (GhostIslandConfig.showPercent) sb.append(percent);
        if (GhostIslandConfig.showSpeed) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(speed);
        }
        if (sb.length() > 0) sb.append(" · ");
        sb.append(size);
        if (GhostIslandConfig.showRemaining) sb.append(" · ").append(eta);
        return sb.toString();
    }

    // ------------------------------------------------------------ sections

    private void buildMainSwitch(Context context) {
        LinearLayout group = newGroup(context, "ОСНОВНОЕ");
        addSwitch(group, GhostIconView.Icon.GHOST, "Включить Ghost Island",
                "Интерактивная капсула активности поверх интерфейса", GhostIslandConfig.enabled, checked -> {
                    GhostIslandConfig.enabled = checked;
                    GhostIslandConfig.save();
                    rebuildContent();
                });
    }

    private void buildStyleSection(Context context) {
        LinearLayout group = newGroup(context, "СТИЛЬ И ПРЕСЕТЫ");
        addRow(group, GhostIconView.Icon.PALETTE, "Визуальный стиль",
                GhostIslandConfig.VISUAL_STYLE_NAMES[GhostIslandConfig.visualStyle],
                null, this::showVisualStyleDialog);
        addRow(group, GhostIconView.Icon.SPARKLES, "Готовые профили",
                "Ghost Default, Minimal, Pure Black, Liquid Glass, Music, AMOLED",
                GhostIslandConfig.activeProfile, this::showPresetDialog);
        addSwitch(group, GhostIconView.Icon.PALETTE, "Автоматический цвет события",
                "Иконки и индикаторы окрашиваются под событие", GhostIslandConfig.adaptiveColors, checked -> {
                    GhostIslandConfig.adaptiveColors = checked;
                    GhostIslandConfig.save();
                    rebuildContent();
                });
        addSwitch(group, GhostIconView.Icon.MUSIC, "Цвет от обложки музыки",
                "Извлекать акцент из текущей обложки", GhostIslandConfig.adaptiveMusicColor, checked -> {
                    GhostIslandConfig.adaptiveMusicColor = checked;
                    GhostIslandConfig.save();
                    rebuildContent();
                });
    }

    private void showVisualStyleDialog() {
        if (getParentActivity() == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle("Визуальный стиль");
        b.setItems(GhostIslandConfig.VISUAL_STYLE_NAMES, (d, which) -> {
            GhostIslandConfig.visualStyle = which;
            GhostIslandConfig.save();
            rebuildContent();
        });
        b.setNegativeButton("Отмена", null);
        showDialog(b.create());
    }

    private void showPresetDialog() {
        if (getParentActivity() == null) return;
        final String[] names = {"Ghost Default", "Minimal", "Pure Black", "Liquid Glass", "Music", "AMOLED", "Custom"};
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle("Готовые профили");
        b.setItems(names, (d, which) -> {
            GhostIslandConfig.applyPreset(which);
            rebuildContent();
        });
        b.setNegativeButton("Отмена", null);
        showDialog(b.create());
    }

    private void buildProfilesSection(Context context) {
        LinearLayout group = newGroup(context, "МОИ ПРОФИЛИ");
        addRow(group, GhostIconView.Icon.STAR, "Сохранить текущий профиль",
                "Будет сохранено только оформление", GhostIslandConfig.activeProfile, this::promptSaveProfile);
        addRow(group, GhostIconView.Icon.CONTACTS, "Применить профиль",
                "Выбрать из сохранённых", null, this::showApplyProfileDialog);
        addRow(group, GhostIconView.Icon.MOVE, "Переименовать / дублировать / удалить",
                "Управление сохранёнными профилями", null, this::showManageProfilesDialog);
        addRow(group, GhostIconView.Icon.DOWNLOAD, "Экспортировать оформление",
                "JSON в буфер обмена (без аккаунтов и данных)", null, this::exportAppearance);
        addRow(group, GhostIconView.Icon.UPLOAD, "Импортировать оформление",
                "Вставить JSON из буфера обмена", null, this::promptImportAppearance);
    }

    private void promptSaveProfile() {
        if (getParentActivity() == null) return;
        final EditText input = new EditText(getParentActivity());
        input.setHint("Название профиля");
        input.setSingleLine(true);
        if (!TextUtils.isEmpty(GhostIslandConfig.activeProfile)) {
            input.setText(GhostIslandConfig.activeProfile);
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Сохранить профиль")
                .setView(input)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) return;
                    GhostIslandConfig.saveProfile(name);
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showApplyProfileDialog() {
        if (getParentActivity() == null) return;
        final ArrayList<String> names = GhostIslandConfig.getProfileNames();
        if (names.isEmpty()) {
            showInfo("Нет сохранённых профилей");
            return;
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Применить профиль")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    GhostIslandConfig.applyProfile(names.get(which));
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showManageProfilesDialog() {
        if (getParentActivity() == null) return;
        final ArrayList<String> names = GhostIslandConfig.getProfileNames();
        if (names.isEmpty()) {
            showInfo("Нет сохранённых профилей");
            return;
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Профиль")
                .setItems(names.toArray(new String[0]), (d, which) -> showProfileActions(names.get(which)))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showProfileActions(final String name) {
        if (getParentActivity() == null) return;
        String[] actions = {"Применить", "Переименовать", "Дублировать", "Удалить"};
        new AlertDialog.Builder(getParentActivity())
                .setTitle(name)
                .setItems(actions, (d, which) -> {
                    switch (which) {
                        case 0:
                            GhostIslandConfig.applyProfile(name);
                            rebuildContent();
                            break;
                        case 1:
                            promptText("Новое имя", name, result -> {
                                GhostIslandConfig.renameProfile(name, result);
                                rebuildContent();
                            });
                            break;
                        case 2:
                            promptText("Имя копии", name + " copy", result -> {
                                GhostIslandConfig.duplicateProfile(name, result);
                                rebuildContent();
                            });
                            break;
                        case 3:
                            GhostIslandConfig.deleteProfile(name);
                            rebuildContent();
                            break;
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private interface TextCallback {
        void onText(String value);
    }

    private void promptText(String title, String initial, final TextCallback callback) {
        if (getParentActivity() == null) return;
        final EditText input = new EditText(getParentActivity());
        input.setSingleLine(true);
        input.setText(initial == null ? "" : initial);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(getParentActivity())
                .setTitle(title)
                .setView(input)
                .setPositiveButton("ОК", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (!TextUtils.isEmpty(value)) callback.onText(value);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void exportAppearance() {
        String json = GhostIslandConfig.serializeAppearance();
        if (TextUtils.isEmpty(json)) {
            showInfo("Не удалось подготовить экспорт");
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Ghost Island appearance", json));
            showInfo("Оформление скопировано в буфер обмена");
        } catch (Throwable t) {
            FileLog.e(t);
            showInfo("Не удалось скопировать");
        }
    }

    private void promptImportAppearance() {
        if (getParentActivity() == null) return;
        final EditText input = new EditText(getParentActivity());
        input.setHint("Вставьте JSON оформления");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        try {
            ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()
                    && clipboard.getPrimaryClip() != null && clipboard.getPrimaryClip().getItemCount() > 0) {
                CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(getContext());
                if (text != null) input.setText(text.toString());
            }
        } catch (Throwable ignore) {
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Импорт оформления")
                .setMessage("Будут применены только параметры внешнего вида и жестов. Данные аккаунтов не затрагиваются.")
                .setView(input)
                .setPositiveButton("Импортировать", (d, w) -> {
                    if (GhostIslandConfig.applyAppearanceJson(input.getText().toString())) {
                        showInfo("Оформление применено");
                        rebuildContent();
                    } else {
                        showInfo("Некорректный JSON оформления");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void buildGeometrySection(Context context) {
        LinearLayout group = newGroup(context, "РАЗМЕР И ПОЛОЖЕНИЕ");
        addRow(group, GhostIconView.Icon.MOVE, "Положение",
                positionName(), null, this::showPositionDialog);
        addRow(group, GhostIconView.Icon.MOVE, "Горизонтальное выравнивание",
                gravityName(), null, this::showGravityDialog);
        addSlider(group, "Ширина капсулы", GhostIslandConfig.WIDTH_MIN, GhostIslandConfig.WIDTH_MAX, "%",
                GhostIslandConfig.widthPercent, 100, v -> GhostIslandConfig.widthPercent = v);
        addSlider(group, "Масштаб", GhostIslandConfig.SCALE_MIN, GhostIslandConfig.SCALE_MAX, "%",
                GhostIslandConfig.scalePercent, 100, v -> GhostIslandConfig.scalePercent = v);
        addSlider(group, "Скругление", GhostIslandConfig.RADIUS_MIN, GhostIslandConfig.RADIUS_MAX, "dp",
                GhostIslandConfig.cornerRadiusDp, 32, v -> GhostIslandConfig.cornerRadiusDp = v);
        addSlider(group, "Размер текста", 75, 150, "%",
                GhostIslandConfig.textSizeScalePercent, 100, v -> GhostIslandConfig.textSizeScalePercent = v);
        addSlider(group, "Боковой отступ", 0, 60, "dp",
                GhostIslandConfig.sideMarginDp, 14, v -> GhostIslandConfig.sideMarginDp = v);
        addSlider(group, "Верхний отступ", 0, 120, "dp",
                GhostIslandConfig.marginTopDp, 8, v -> GhostIslandConfig.marginTopDp = v);
        addSlider(group, "Нижний отступ", 0, 200, "dp",
                GhostIslandConfig.marginBottomDp, 12, v -> GhostIslandConfig.marginBottomDp = v);
        addSlider(group, "Горизонтальное смещение", -200, 200, "dp",
                GhostIslandConfig.horizontalOffsetDp, 0, v -> GhostIslandConfig.horizontalOffsetDp = v);
        addSlider(group, "Смещение по X (своё положение)", 0, 100, "%",
                GhostIslandConfig.customPositionX, 50, v -> GhostIslandConfig.customPositionX = v);
        addSlider(group, "Смещение по Y (своё положение)", 0, 100, "%",
                GhostIslandConfig.customPositionY, 8, v -> GhostIslandConfig.customPositionY = v);
        addSlider(group, "Размер обложки", 60, 160, "%",
                GhostIslandConfig.coverSizePercent, 100, v -> GhostIslandConfig.coverSizePercent = v);
        addSlider(group, "Скругление обложки", 0, 32, "dp",
                GhostIslandConfig.coverRadiusDp, 12, v -> GhostIslandConfig.coverRadiusDp = v);
        addSlider(group, "Ширина раскрытой панели", 240, 720, "dp",
                GhostIslandConfig.popupWidthDp, 420, v -> GhostIslandConfig.popupWidthDp = v);
        addSlider(group, "Высота раскрытой панели", 70, 150, "%",
                GhostIslandConfig.popupHeightPercent, 100, v -> GhostIslandConfig.popupHeightPercent = v);
        addRow(group, GhostIconView.Icon.MOVE, "Вернуть по центру", "Сбросить смещения и положение", null, () -> {
            GhostIslandConfig.position = GhostIslandConfig.POSITION_TOP;
            GhostIslandConfig.gravity = GhostIslandConfig.GRAVITY_CENTER;
            GhostIslandConfig.horizontalOffsetDp = 0;
            GhostIslandConfig.customPositionX = 50;
            GhostIslandConfig.customPositionY = 8;
            GhostIslandConfig.save();
            rebuildContent();
        });
    }

    private String positionName() {
        switch (GhostIslandConfig.position) {
            case GhostIslandConfig.POSITION_BOTTOM:
                return "Снизу над Dock";
            case GhostIslandConfig.POSITION_CUSTOM:
                return "Пользовательское";
            case GhostIslandConfig.POSITION_TOP:
            default:
                return "Сверху по центру";
        }
    }

    private String gravityName() {
        switch (GhostIslandConfig.gravity) {
            case GhostIslandConfig.GRAVITY_START:
                return "Слева";
            case GhostIslandConfig.GRAVITY_END:
                return "Справа";
            default:
                return "По центру";
        }
    }

    private void showPositionDialog() {
        if (getParentActivity() == null) return;
        final String[] names = {"Сверху по центру", "Снизу над Dock", "Пользовательское"};
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Положение")
                .setItems(names, (d, which) -> {
                    GhostIslandConfig.position = which;
                    GhostIslandConfig.save();
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showGravityDialog() {
        if (getParentActivity() == null) return;
        final String[] names = {"Слева", "По центру", "Справа"};
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Горизонтальное выравнивание")
                .setItems(names, (d, which) -> {
                    GhostIslandConfig.gravity = which;
                    GhostIslandConfig.save();
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void buildColorsSection(Context context) {
        LinearLayout group = newGroup(context, "ЦВЕТА И ОФОРМЛЕНИЕ");
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет акцента", colorHex(GhostIslandConfig.accentColor),
                null, () -> showColorPicker("Цвет акцента", GhostIslandConfig.accentColor, c -> GhostIslandConfig.accentColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет фона", colorHex(GhostIslandConfig.fillColor),
                null, () -> showColorPicker("Цвет фона", GhostIslandConfig.fillColor, c -> GhostIslandConfig.fillColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет текста", colorHex(GhostIslandConfig.textColor),
                null, () -> showColorPicker("Цвет текста", GhostIslandConfig.textColor, c -> GhostIslandConfig.textColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Вторичный цвет текста", colorHex(GhostIslandConfig.secondaryTextColor),
                null, () -> showColorPicker("Вторичный текст", GhostIslandConfig.secondaryTextColor, c -> GhostIslandConfig.secondaryTextColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет иконок", colorHex(GhostIslandConfig.iconColor),
                null, () -> showColorPicker("Цвет иконок", GhostIslandConfig.iconColor, c -> GhostIslandConfig.iconColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет обводки", colorHex(GhostIslandConfig.borderColor),
                null, () -> showColorPicker("Цвет обводки", GhostIslandConfig.borderColor, c -> GhostIslandConfig.borderColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет индикатора загрузки", colorHex(GhostIslandConfig.progressColor),
                null, () -> showColorPicker("Цвет прогресса", GhostIslandConfig.progressColor, c -> GhostIslandConfig.progressColor = c));
        addRow(group, GhostIconView.Icon.PALETTE, "Цвет эквалайзера", colorHex(GhostIslandConfig.equalizerColor),
                null, () -> showColorPicker("Цвет эквалайзера", GhostIslandConfig.equalizerColor, c -> GhostIslandConfig.equalizerColor = c));
        addSlider(group, "Прозрачность заливки", GhostIslandConfig.FILL_MIN, GhostIslandConfig.FILL_MAX, "%",
                GhostIslandConfig.fillPercent, 88, v -> GhostIslandConfig.fillPercent = v);
        addSlider(group, "Сила размытия (Liquid Glass)", GhostIslandConfig.BLUR_MIN, GhostIslandConfig.BLUR_MAX, "%",
                GhostIslandConfig.blurPercent, 50, v -> GhostIslandConfig.blurPercent = v);
        addSlider(group, "Толщина обводки", 0, 5, "dp",
                GhostIslandConfig.borderWidthDp, 1, v -> GhostIslandConfig.borderWidthDp = v);
        addSlider(group, "Прозрачность обводки", 0, 100, "%",
                GhostIslandConfig.borderAlpha, 15, v -> GhostIslandConfig.borderAlpha = v);
        addSlider(group, "Размер тени", 0, 24, "dp",
                GhostIslandConfig.shadowSizeDp, 6, v -> GhostIslandConfig.shadowSizeDp = v);
        addSlider(group, "Сила свечения", 0, 100, "%",
                GhostIslandConfig.glowStrengthPercent, 50, v -> GhostIslandConfig.glowStrengthPercent = v);
        addSwitch(group, GhostIconView.Icon.GLASS, "Обводка", "Тонкая рамка капсулы", GhostIslandConfig.border, checked -> {
            GhostIslandConfig.border = checked;
            GhostIslandConfig.save();
        });
        addSwitch(group, GhostIconView.Icon.SPARKLES, "Верхний блик", "Тонкая светлая линия сверху", GhostIslandConfig.highlight, checked -> {
            GhostIslandConfig.highlight = checked;
            GhostIslandConfig.save();
        });
        addSwitch(group, GhostIconView.Icon.GLASS, "Тень", "Мягкая тень под капсулой", GhostIslandConfig.shadow, checked -> {
            GhostIslandConfig.shadow = checked;
            GhostIslandConfig.save();
        });
        addSwitch(group, GhostIconView.Icon.SPARKLES, "Свечение", "Подсветка вокруг капсулы", GhostIslandConfig.glow, checked -> {
            GhostIslandConfig.glow = checked;
            GhostIslandConfig.save();
        });
        addRow(group, GhostIconView.Icon.PALETTE, "Цвета событий",
                "Отдельный акцент для каждого типа события", null, this::showEventColorsDialog);
        addRow(group, GhostIconView.Icon.REFRESH, "Сбросить цвета событий",
                "Вернуть стандартные акценты", null, () -> {
                    for (int bit : GhostIslandConfig.CATEGORY_BITS) {
                        GhostIslandConfig.resetEventColor(bit);
                    }
                    GhostIslandConfig.save();
                    rebuildContent();
                });
    }

    private void showEventColorsDialog() {
        if (getParentActivity() == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle("Цвет события");
        b.setItems(GhostIslandConfig.CATEGORY_NAMES, (d, which) -> {
            int bit = GhostIslandConfig.CATEGORY_BITS[which];
            showColorPicker(GhostIslandConfig.CATEGORY_NAMES[which], GhostIslandConfig.getEventColor(bit),
                    c -> GhostIslandConfig.setEventColor(bit, c));
        });
        b.setNeutralButton("Сбросить все", (d, w) -> {
            for (int bit : GhostIslandConfig.CATEGORY_BITS) {
                GhostIslandConfig.resetEventColor(bit);
            }
            rebuildContent();
        });
        b.setNegativeButton("Отмена", null);
        showDialog(b.create());
    }

    private void showColorPicker(final String title, final int initialColor, final ColorCallback callback) {
        final Context context = getParentActivity();
        if (context == null) return;
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        container.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 22, 4, 22, 8));

        final int[] picked = {initialColor | 0xFF000000};
        ColorPicker colorPicker = new ColorPicker(context, false, (color, num, applyNow) -> {
            picked[0] = color | 0xFF000000;
            callback.onColor(picked[0]);
            refreshPreview();
        }) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(300), MeasureSpec.EXACTLY));
            }
        };
        colorPicker.setColor(initialColor, 0);
        colorPicker.setType(-1, true, 1, 1, false, 0, false);
        container.addView(colorPicker, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 300));

        final BottomSheet sheet = new BottomSheet(context, true);
        TextView cancel = GhostUI.text(context, "Отмена", 14, Theme.getColor(Theme.key_dialogTextBlue2), true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        cancel.setOnClickListener(v -> {
            callback.onColor(initialColor);
            refreshPreview();
            sheet.dismiss();
        });
        TextView save = GhostUI.text(context, "Применить", 14, Theme.getColor(Theme.key_dialogTextBlue2), true);
        save.setGravity(Gravity.CENTER);
        save.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        save.setOnClickListener(v -> {
            callback.onColor(colorPicker.getColor() | 0xFF000000);
            GhostIslandConfig.save();
            refreshPreview();
            sheet.dismiss();
            rebuildContent();
        });
        LinearLayout buttons = new LinearLayout(context);
        buttons.setGravity(Gravity.END);
        buttons.addView(cancel);
        buttons.addView(save);
        container.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 12, 4, 12, 0));
        sheet.setCustomView(container);
        showDialog(sheet);
    }

    private interface ColorCallback {
        void onColor(int color);
    }

    private static String colorHex(int color) {
        return String.format("#%06X", 0xFFFFFF & color);
    }

    private void buildVisibilitySection(Context context) {
        LinearLayout group = newGroup(context, "ЭЛЕМЕНТЫ И МИНИМАЛИЗМ");
        addSwitch(group, GhostIconView.Icon.EYE_OFF, "Минималистичный режим",
                "Убрать подзаголовок, эквалайзер и лишние детали", GhostIslandConfig.minimalMode, checked -> {
                    GhostIslandConfig.minimalMode = checked;
                    GhostIslandConfig.save();
                    refreshPreview();
                });
        addSwitch(group, GhostIconView.Icon.GHOST, "Показывать иконку события",
                "Векторная иконка слева", GhostIslandConfig.showIcon, checked -> {
                    GhostIslandConfig.showIcon = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.USER, "Показывать аватар и обложку",
                "Аватар звонка, обложка трека", GhostIslandConfig.showAvatar, checked -> {
                    GhostIslandConfig.showAvatar = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.DOWNLOAD, "Показывать прогресс",
                "Кольцо и полоса прогресса", GhostIslandConfig.showProgress, checked -> {
                    GhostIslandConfig.showProgress = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MUSIC, "Показывать эквалайзер",
                "Анимированные полосы", GhostIslandConfig.showEqualizer, checked -> {
                    GhostIslandConfig.showEqualizer = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.PLAY, "Показывать кнопки управления",
                "Компактные круглые кнопки", GhostIslandConfig.showControls, checked -> {
                    GhostIslandConfig.showControls = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CLOCK, "Показывать время",
                "Длительность/позиция в раскрытом виде", GhostIslandConfig.showElapsed, checked -> {
                    GhostIslandConfig.showElapsed = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CHECK, "Показывать проценты",
                "В тексте загрузки/отправки", GhostIslandConfig.showPercent, checked -> {
                    GhostIslandConfig.showPercent = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.ZAP, "Показывать скорость",
                "Скорость передачи", GhostIslandConfig.showSpeed, checked -> {
                    GhostIslandConfig.showSpeed = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CLOCK, "Показывать оставшееся время",
                "Примерная оценка завершения", GhostIslandConfig.showRemaining, checked -> {
                    GhostIslandConfig.showRemaining = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.FILE, "Показывать названия файлов",
                "Имя файла в загрузках и отправке", GhostIslandConfig.showFileNames, checked -> {
                    GhostIslandConfig.showFileNames = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MUSIC, "Показывать название трека",
                "В компактной музыкальной капсуле", GhostIslandConfig.showTrackTitle, checked -> {
                    GhostIslandConfig.showTrackTitle = checked;
                    GhostIslandConfig.save();
                });
    }

    private void buildAnimationsSection(Context context) {
        LinearLayout group = newGroup(context, "АНИМАЦИИ");
        addRow(group, GhostIconView.Icon.SPARKLES, "Стиль анимации",
                GhostIslandConfig.ANIM_NAMES[GhostIslandConfig.animationStyle], null, this::showAnimationStyleDialog);
        addSlider(group, "Скорость анимаций", 50, 200, "%",
                GhostIslandConfig.animationSpeedPercent, 100, v -> GhostIslandConfig.animationSpeedPercent = v);
        addSlider(group, "Длительность", 80, 900, "ms",
                GhostIslandConfig.animationDurationMs, 300, v -> GhostIslandConfig.animationDurationMs = v);
        addSlider(group, "Сила пружины", 0, 100, "%",
                GhostIslandConfig.springStrengthPercent, 50, v -> GhostIslandConfig.springStrengthPercent = v);
        addSlider(group, "Полосок эквалайзера", 3, 24, "",
                GhostIslandConfig.equalizerBars, 5, v -> GhostIslandConfig.equalizerBars = v);
        addSlider(group, "Скорость эквалайзера", 50, 300, "%",
                GhostIslandConfig.equalizerSpeedPercent, 100, v -> GhostIslandConfig.equalizerSpeedPercent = v);
        addSlider(group, "Высота эквалайзера", 50, 150, "%",
                GhostIslandConfig.equalizerHeightPercent, 100, v -> GhostIslandConfig.equalizerHeightPercent = v);
        addSwitch(group, GhostIconView.Icon.SPARKLES, "Анимации",
                "Общая анимация капсулы", GhostIslandConfig.animations, checked -> {
                    GhostIslandConfig.animations = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.DOWNLOAD, "Анимация появления",
                "Плавное появление капсулы", GhostIslandConfig.animateAppear, checked -> {
                    GhostIslandConfig.animateAppear = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CLOSE, "Анимация исчезновения",
                "Плавное скрытие капсулы", GhostIslandConfig.animateDisappear, checked -> {
                    GhostIslandConfig.animateDisappear = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CHECK, "Анимация смены события",
                "Лёгкий импульс при переключении", GhostIslandConfig.animateEventSwitch, checked -> {
                    GhostIslandConfig.animateEventSwitch = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.DOWNLOAD, "Плавность прогресса",
                "Сглаживание обновлений прогресса", GhostIslandConfig.progressSmoothing, checked -> {
                    GhostIslandConfig.progressSmoothing = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MUSIC, "Анимация обложки",
                "Плавная смена обложки трека", GhostIslandConfig.coverAnimation, checked -> {
                    GhostIslandConfig.coverAnimation = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.BATTERY, "Адаптивная частота обновления",
                "Реже перерисовывать при энергосбережении", GhostIslandConfig.adaptiveFps, checked -> {
                    GhostIslandConfig.adaptiveFps = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.PHONE, "Тактильный отклик",
                "Короткая вибрация при нажатии", GhostIslandConfig.haptics, checked -> {
                    GhostIslandConfig.haptics = checked;
                    GhostIslandConfig.vibration = checked;
                    GhostIslandConfig.save();
                });
    }

    private void showAnimationStyleDialog() {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Стиль анимации")
                .setItems(GhostIslandConfig.ANIM_NAMES, (d, which) -> {
                    GhostIslandConfig.animationStyle = which;
                    GhostIslandConfig.save();
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void buildContentTogglesSection(Context context) {
        LinearLayout group = newGroup(context, "СОБЫТИЯ");
        addSwitch(group, GhostIconView.Icon.CHECK, "Несколько событий",
                "Показывать очередь и переключаться между событиями", GhostIslandConfig.multipleEvents, checked -> {
                    GhostIslandConfig.multipleEvents = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MESSAGE, "Разворачивать критичные события",
                "Звонок и запись могут открыться сразу", GhostIslandConfig.autoExpandOnCritical, checked -> {
                    GhostIslandConfig.autoExpandOnCritical = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CLOCK, "Сворачивать после бездействия",
                "Автоматически возвращать компактный вид", GhostIslandConfig.collapseWhenIdle, checked -> {
                    GhostIslandConfig.collapseWhenIdle = checked;
                    GhostIslandConfig.save();
                });
        addSlider(group, "Задержка сворачивания", 2000, 30000, "ms",
                GhostIslandConfig.collapseDelayMs, 6000, v -> GhostIslandConfig.collapseDelayMs = v);
        addSlider(group, "Длительность коротких событий", 1500, 20000, "ms",
                GhostIslandConfig.transientDurationMs, 4500, v -> GhostIslandConfig.transientDurationMs = v);
        addSlider(group, "Мин. размер загрузки для капсулы", 0, 200, "МБ",
                GhostIslandConfig.minDownloadSizeMb, 1, v -> GhostIslandConfig.minDownloadSizeMb = v);
        for (int i = 0; i < GhostIslandConfig.CATEGORY_KEYS.length; i++) {
            final int bit = GhostIslandConfig.CATEGORY_BITS[i];
            GhostComponents.divider(group);
            final String key = GhostIslandConfig.CATEGORY_KEYS[i];
            GhostComponents.SettingRow row = GhostComponents.switchRow(context, categoryIcon(bit),
                    GhostIslandConfig.CATEGORY_NAMES[i], "Показывать это событие",
                    (GhostIslandConfig.categories & bit) != 0, checked -> {
                        GhostIslandConfig.setCategoryEnabled(bit, checked);
                        rebuildContent();
                    });
            group.addView(row, full());
        }
    }

    private static GhostIconView.Icon categoryIcon(int bit) {
        switch (bit) {
            case GhostIslandConfig.CAT_MUSIC:
                return GhostIconView.Icon.MUSIC;
            case GhostIslandConfig.CAT_DOWNLOAD:
                return GhostIconView.Icon.DOWNLOAD;
            case GhostIslandConfig.CAT_UPLOAD:
                return GhostIconView.Icon.UPLOAD;
            case GhostIslandConfig.CAT_CALL:
                return GhostIconView.Icon.PHONE;
            case GhostIslandConfig.CAT_RECORDING:
                return GhostIconView.Icon.MIC;
            case GhostIslandConfig.CAT_CONNECTION:
                return GhostIconView.Icon.WIFI;
            case GhostIslandConfig.CAT_UPDATE:
                return GhostIconView.Icon.REFRESH;
            case GhostIslandConfig.CAT_APK_DOWNLOAD:
                return GhostIconView.Icon.DOWNLOAD;
            default:
                return GhostIconView.Icon.GHOST;
        }
    }

    private void buildGesturesSection(Context context) {
        LinearLayout group = newGroup(context, "ЖЕСТЫ И ПЕРЕМЕЩЕНИЕ");
        addRow(group, GhostIconView.Icon.SWIPE, "Одиночное нажатие",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.tapAction], null,
                () -> pickGestureAction("Одиночное нажатие", GhostIslandConfig.tapAction, v -> GhostIslandConfig.tapAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Двойное нажатие",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.doubleTapAction], null,
                () -> pickGestureAction("Двойное нажатие", GhostIslandConfig.doubleTapAction, v -> GhostIslandConfig.doubleTapAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Удержание",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.longPressAction], null,
                () -> pickGestureAction("Удержание", GhostIslandConfig.longPressAction, v -> GhostIslandConfig.longPressAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Свайп вверх",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.swipeUpAction], null,
                () -> pickGestureAction("Свайп вверх", GhostIslandConfig.swipeUpAction, v -> GhostIslandConfig.swipeUpAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Свайп вниз",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.swipeDownAction], null,
                () -> pickGestureAction("Свайп вниз", GhostIslandConfig.swipeDownAction, v -> GhostIslandConfig.swipeDownAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Свайп влево",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.swipeLeftAction], null,
                () -> pickGestureAction("Свайп влево", GhostIslandConfig.swipeLeftAction, v -> GhostIslandConfig.swipeLeftAction = v));
        addRow(group, GhostIconView.Icon.SWIPE, "Свайп вправо",
                GhostIslandConfig.ACTION_NAMES[GhostIslandConfig.swipeRightAction], null,
                () -> pickGestureAction("Свайп вправо", GhostIslandConfig.swipeRightAction, v -> GhostIslandConfig.swipeRightAction = v));
        addSwitch(group, GhostIconView.Icon.MOVE, "Режим перемещения пальцем",
                "Перетаскивание капсулы по экрану (не мешает обычным свайпам)", GhostIslandConfig.dragToMove, checked -> {
                    GhostIslandConfig.dragToMove = checked;
                    GhostIslandConfig.dragEnabled = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MOVE, "Прилипание к краям",
                "Выравнивать капсулу у краёв после перетаскивания", GhostIslandConfig.snapToEdges, checked -> {
                    GhostIslandConfig.snapToEdges = checked;
                    GhostIslandConfig.save();
                });
    }

    private interface IntCallback {
        void onValue(int value);
    }

    private void pickGestureAction(String title, int current, final IntCallback callback) {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity())
                .setTitle(title)
                .setItems(GhostIslandConfig.ACTION_NAMES, (d, which) -> {
                    callback.onValue(which);
                    GhostIslandConfig.save();
                    rebuildContent();
                    d.dismiss();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void buildPrioritySection(Context context) {
        LinearLayout group = newGroup(context, "ПРИОРИТЕТ СОБЫТИЙ");
        ArrayList<String> keys = GhostIslandConfig.getPriorityKeys();
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            String value = (i + 1) + " / " + keys.size();
            addRow(group, GhostIconView.Icon.MOVE, String.valueOf(i + 1) + ". " + GhostIslandConfig.priorityName(key),
                    "Нажмите, чтобы изменить позицию", value, () -> showPriorityActions(key));
        }
    }

    private void showPriorityActions(final String key) {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity())
                .setTitle(GhostIslandConfig.priorityName(key))
                .setItems(new String[]{"Поднять выше", "Опустить ниже"}, (d, which) -> {
                    GhostIslandConfig.movePriority(key, which == 0 ? -1 : 1);
                    rebuildContent();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void buildPrivacySection(Context context) {
        LinearLayout group = newGroup(context, "ПРИВАТНОСТЬ И ЭКРАНЫ");
        addSwitch(group, GhostIconView.Icon.EYE_OFF, "Скрывать чувствительные данные",
                "Маскировать содержимое, помеченное как приватное", GhostIslandConfig.maskSensitive, checked -> {
                    GhostIslandConfig.maskSensitive = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.USER, "Скрывать имя собеседника",
                "В звонках и записи", GhostIslandConfig.privacyHideName, checked -> {
                    GhostIslandConfig.privacyHideName = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.USER, "Скрывать аватар",
                "Не отображать фото контакта и обложку", GhostIslandConfig.privacyHideAvatar, checked -> {
                    GhostIslandConfig.privacyHideAvatar = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.FILE, "Скрывать название файла",
                "В загрузках и отправке", GhostIslandConfig.privacyHideFileName, checked -> {
                    GhostIslandConfig.privacyHideFileName = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MUSIC, "Скрывать название трека",
                "Не показывать название композиции", GhostIslandConfig.privacyHideTrack, checked -> {
                    GhostIslandConfig.privacyHideTrack = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.LOCK, "Скрывать при блокировке Telegram",
                "Не показывать на экране пароля", GhostIslandConfig.hideInSecureScreens, checked -> {
                    GhostIslandConfig.hideInSecureScreens = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.LOCK, "Показывать на экране блокировки",
                "Не рекомендуется: личные данные на lock screen", GhostIslandConfig.showWhileLocked, checked -> {
                    GhostIslandConfig.showWhileLocked = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.CHAT, "Скрывать при открытой клавиатуре",
                "Не перекрывать поле ввода", GhostIslandConfig.hideWithKeyboard, checked -> {
                    GhostIslandConfig.hideWithKeyboard = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MOVE, "Поднимать при открытой клавиатуре",
                "Оставлять капсулу видимой, сдвигая вверх", GhostIslandConfig.liftWithKeyboard, checked -> {
                    GhostIslandConfig.liftWithKeyboard = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.PHONE, "Скрывать на экране звонка",
                "Не дублировать родной интерфейс VoIP", GhostIslandConfig.hideOnCallScreen, checked -> {
                    GhostIslandConfig.hideOnCallScreen = checked;
                    GhostIslandConfig.save();
                });
        addSwitch(group, GhostIconView.Icon.MONITOR, "Скрывать при защите от скриншотов",
                "Если окно помечено FLAG_SECURE", GhostIslandConfig.hideOnScreenCapture, checked -> {
                    GhostIslandConfig.hideOnScreenCapture = checked;
                    GhostIslandConfig.save();
                });
    }

    private void buildCustomAssetsSection(Context context) {
        LinearLayout group = newGroup(context, "СВОИ МАТЕРИАЛЫ");
        addRow(group, GhostIconView.Icon.FOLDER, "Фон капсулы из галереи",
                "PNG, JPG, WebP, GIF, анимированный WebP (до 24 МБ)",
                TextUtils.isEmpty(GhostIslandConfig.backgroundUri) ? "Не выбрано" : "Загружен",
                () -> pickDocument("image/*", REQUEST_PICK_BACKGROUND));
        addSlider(group, "Масштаб изображения", 100, 300, "%",
                GhostIslandConfig.backgroundScalePercent, 100, v -> GhostIslandConfig.backgroundScalePercent = v);
        addSlider(group, "Фокус по X", 0, 100, "%",
                GhostIslandConfig.backgroundFocusX, 50, v -> GhostIslandConfig.backgroundFocusX = v);
        addSlider(group, "Фокус по Y", 0, 100, "%",
                GhostIslandConfig.backgroundFocusY, 50, v -> GhostIslandConfig.backgroundFocusY = v);
        addSlider(group, "Затемнение изображения", 0, 90, "%",
                GhostIslandConfig.backgroundDimPercent, 0, v -> GhostIslandConfig.backgroundDimPercent = v);
        addSlider(group, "Прозрачность изображения", 10, 100, "%",
                GhostIslandConfig.backgroundAlphaPercent, 100, v -> GhostIslandConfig.backgroundAlphaPercent = v);
        addSlider(group, "Размытие изображения", 0, 100, "%",
                GhostIslandConfig.backgroundBlurPercent, 0, v -> GhostIslandConfig.backgroundBlurPercent = v);
        addRow(group, GhostIconView.Icon.CLOSE, "Удалить фон капсулы",
                "Вернуть стандартное оформление", null, () -> {
                    deleteInternalFile(GhostIslandConfig.backgroundUri);
                    GhostIslandConfig.backgroundUri = "";
                    GhostIslandConfig.save();
                    rebuildContent();
                });
        addRow(group, GhostIconView.Icon.FOLDER, "Шрифт TTF/OTF",
                "Локальный файл шрифта (до 2 МБ)",
                TextUtils.isEmpty(GhostIslandConfig.customFontUri) ? "Стандартный" : "Загружен",
                () -> pickDocument("*/*", REQUEST_PICK_FONT));
        addRow(group, GhostIconView.Icon.CLOSE, "Удалить свой шрифт",
                "Вернуть системный шрифт", null, () -> {
                    deleteInternalFile(GhostIslandConfig.customFontUri);
                    GhostIslandConfig.customFontUri = "";
                    GhostIslandConfig.save();
                    rebuildContent();
                });
        addRow(group, GhostIconView.Icon.MUSIC, "Свои иконки событий",
                "Выбрать картинку для каждого типа события", null, this::showIconPickerDialog);
        addRow(group, GhostIconView.Icon.REFRESH, "Сбросить свои иконки",
                "Вернуть векторные иконки Ghostgram", null, () -> {
                    GhostIslandConfig.clearIconOverrides();
                    rebuildContent();
                });
    }

    private void showIconPickerDialog() {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Иконка события")
                .setItems(GhostIslandConfig.CATEGORY_NAMES, (d, which) -> {
                    pendingIconKey = GhostIslandConfig.CATEGORY_KEYS[which];
                    pickDocument("image/*", REQUEST_PICK_ICON);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void pickDocument(String mime, int requestCode) {
        if (getParentActivity() == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mime);
            if ("*/*".equals(mime)) {
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "font/ttf", "font/otf", "application/x-font-ttf",
                        "application/x-font-otf", "application/octet-stream", "*/*"
                });
            }
            startActivityForResult(Intent.createChooser(intent, "Выбрать файл"), requestCode);
        } catch (Throwable t) {
            FileLog.e(t);
            showInfo("Не удалось открыть выбор файла");
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_PICK_BACKGROUND || requestCode == REQUEST_PICK_FONT || requestCode == REQUEST_PICK_ICON) {
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null && getParentActivity() != null) {
                final Uri uri = data.getData();
                if (requestCode == REQUEST_PICK_BACKGROUND) {
                    importFile(uri, "ghost_island_bg", 24L * 1024 * 1024, true);
                } else if (requestCode == REQUEST_PICK_FONT) {
                    importFile(uri, "ghost_island_font", 2L * 1024 * 1024, false);
                } else if (requestCode == REQUEST_PICK_ICON && !TextUtils.isEmpty(pendingIconKey)) {
                    importFile(uri, "ghost_island_icon_" + pendingIconKey, 8L * 1024 * 1024, true);
                }
            }
            pendingIconKey = null;
            return;
        }
        super.onActivityResultFragment(requestCode, resultCode, data);
    }

    private void importFile(final Uri uri, final String baseName, long maxBytes, final boolean image) {
        if (getContext() == null || getParentActivity() == null) return;
        final Context appContext = getContext().getApplicationContext();
        final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.showDelayed(150);
        new Thread(() -> {
            String error = null;
            File tmp = new File(appContext.getFilesDir(), baseName + ".tmp");
            try {
                String mime = appContext.getContentResolver().getType(uri);
                if (image && mime != null && !mime.startsWith("image/")) {
                    throw new IllegalStateException("Файл не является изображением");
                }
                String suffix = image ? ".img" : ".ttf";
                if (mime != null) {
                    if (mime.contains("png")) suffix = ".png";
                    else if (mime.contains("jpeg") || mime.contains("jpg")) suffix = ".jpg";
                    else if (mime.contains("webp")) suffix = ".webp";
                    else if (mime.contains("gif")) suffix = ".gif";
                    else if (mime.contains("otf")) suffix = ".otf";
                    else if (mime.contains("ttf")) suffix = ".ttf";
                } else if (!image) {
                    String last = uri.getLastPathSegment();
                    if (last != null && last.toLowerCase().endsWith(".otf")) suffix = ".otf";
                }
                File target = new File(appContext.getFilesDir(), baseName + suffix);
                try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("Нет доступа к файлу");
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        byte[] buffer = new byte[16384];
                        long total = 0;
                        int count;
                        while ((count = in.read(buffer)) > 0) {
                            total += count;
                            if (total > maxBytes) {
                                throw new IllegalStateException("Файл слишком большой");
                            }
                            out.write(buffer, 0, count);
                        }
                        out.flush();
                    }
                }
                if (tmp.length() == 0) {
                    throw new IllegalStateException("Пустой файл");
                }
                if (image) {
                    Bitmap probe = GhostIslandMedia.loadBitmap(appContext, tmp.getAbsolutePath(), 256);
                    if (probe == null || probe.isRecycled()) {
                        throw new IllegalStateException("Не удалось декодировать изображение");
                    }
                    probe.recycle();
                } else {
                    Typeface probe = Typeface.createFromFile(tmp);
                    if (probe == null) {
                        throw new IllegalStateException("Не удалось загрузить шрифт");
                    }
                }
                if (target.exists() && !target.delete()) {
                    throw new IllegalStateException("Не удалось заменить предыдущий файл");
                }
                if (!tmp.renameTo(target)) {
                    throw new IllegalStateException("Не удалось сохранить файл");
                }
                final String path = target.getAbsolutePath();
                AndroidUtilities.runOnUIThread(() -> {
                    try { progress.dismiss(); } catch (Throwable ignore) {}
                    if (isFinishing()) return;
                    if (!image) {
                        // Новый файл может занять путь старого (то же расширение) — не удалять его.
                        if (!path.equals(GhostIslandConfig.customFontUri)) {
                            deleteInternalFile(GhostIslandConfig.customFontUri);
                        }
                        GhostIslandConfig.customFontUri = path;
                    } else if (baseName.startsWith("ghost_island_icon_")) {
                        String key = baseName.substring("ghost_island_icon_".length());
                        String oldIcon = GhostIslandConfig.getIconOverride(key);
                        if (!path.equals(oldIcon)) {
                            deleteInternalFile(oldIcon);
                        }
                        GhostIslandConfig.setIconOverride(key, path);
                    } else {
                        if (!path.equals(GhostIslandConfig.backgroundUri)) {
                            deleteInternalFile(GhostIslandConfig.backgroundUri);
                        }
                        GhostIslandConfig.backgroundUri = path;
                    }
                    GhostIslandConfig.save();
                    rebuildContent();
                    showInfo("Файл сохранён");
                });
                return;
            } catch (Throwable t) {
                FileLog.e("Ghost Island asset import failed: " + t.getClass().getSimpleName());
                error = t.getMessage() == null ? "Не удалось загрузить файл" : t.getMessage();
            } finally {
                if (tmp.exists()) {
                    tmp.delete();
                }
            }
            final String message = error;
            AndroidUtilities.runOnUIThread(() -> {
                try { progress.dismiss(); } catch (Throwable ignore) {}
                if (isFinishing()) return;
                showInfo(message == null ? "Не удалось загрузить файл" : message);
            });
        }, "ghost-island-import").start();
    }

    private void deleteInternalFile(String path) {
        if (TextUtils.isEmpty(path)) return;
        try {
            File file = new File(path);
            File dir = getContext().getFilesDir();
            if (file.getParentFile() != null && file.getParentFile().equals(dir)) {
                file.delete();
            }
        } catch (Throwable ignore) {
        }
    }

    private void buildResetSection(Context context) {
        LinearLayout group = newGroup(context, "СБРОС");
        addRow(group, GhostIconView.Icon.REFRESH, "Сбросить оформление",
                "Вернуть цвета, размеры, анимации и жесты по умолчанию", null, () -> {
                    confirm("Сбросить оформление?", "Пользовательские материалы и профили будут удалены из настроек внешнего вида.", () -> {
                        GhostIslandConfig.resetAppearance();
                        rebuildContent();
                    });
                });
        addRow(group, GhostIconView.Icon.CLOSE, "Сбросить все настройки Ghost Island",
                "Включая события, приватность и профили", null, () -> {
                    confirm("Сбросить все настройки?", "Функция останется включённой или выключенной как сейчас.", () -> {
                        GhostIslandConfig.resetAll();
                        rebuildContent();
                    });
                });
    }

    private void confirm(String title, String message, final Runnable action) {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Сбросить", (d, w) -> action.run())
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showInfo(String text) {
        try {
            if (getParentActivity() == null) return;
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, text).show();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
