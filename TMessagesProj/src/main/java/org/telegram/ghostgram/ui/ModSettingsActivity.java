package org.telegram.ghostgram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.ghostgram.ModConfig;
import org.telegram.ghostgram.ModWallpaperManager;
import org.telegram.ghostgram.ui.ModGlassStyle;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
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

import static org.telegram.ui.ghost.design.GhostUI.dp;
import static org.telegram.ui.ghost.design.GhostUI.full;

/**
 * Настройки мода в стиле Ghost UI 2.0: Liquid Glass, обои (источник, цвета, картинка,
 * затемнение, размытие) и автоотключение. Все существующие ключи SharedPreferences сохранены.
 */
public class ModSettingsActivity extends BaseFragment implements ModConfig.Listener {

    private static final int REQUEST_PICK_WALLPAPER = 941;

    private FrameLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private LinearLayout toolbar;
    private GhostGlassManager glassManager;
    private WallpaperPreviewView previewView;
    private int insetTop;
    private int insetBottom;
    private boolean firstResume = true;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        ModConfig.addListener(this);
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        ModConfig.removeListener(this);
        if (glassManager != null) {
            glassManager.release();
            glassManager = null;
        }
        super.onFragmentDestroy();
    }

    @Override
    public void onModConfigChanged() {
        if (previewView != null) {
            previewView.invalidate();
        }
        if (glassManager != null) {
            glassManager.invalidate();
        }
        if (root != null) {
            root.invalidate();
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setAddToContainer(false);
        actionBar.setVisibility(View.GONE);
        ModConfig.addListener(this);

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
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toolbar = GhostComponents.toolbar(context, "Настройки мода", this::finishFragment, null);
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
        if (content == null || getContext() == null) return;
        int y = scrollView != null ? scrollView.getScrollY() : 0;
        buildContent(getContext());
        if (scrollView != null) {
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }
    }

    private void buildContent(Context context) {
        content.removeAllViews();

        previewView = new WallpaperPreviewView(context);
        content.addView(previewView, full());

        content.addView(GhostComponents.sectionCompact(context, "LIQUID GLASS"), full());
        LinearLayout glassGroup = GhostComponents.group(context, glassManager);

        addSwitch(glassGroup, context, GhostIconView.Icon.GLASS, "Liquid Glass",
                "Стеклянные панели и размытие", ModConfig.glassEnabled, checked -> {
                    ModConfig.setGlassEnabled(checked);
                    if (previewView != null) previewView.invalidate();
                    rebuildContent();
                });

        GhostSliderRow blurRow = new GhostSliderRow(context, "Сила размытия", 0, 100, "%",
                ModConfig.glassBlur, (value, stop) -> {
                    ModConfig.glassBlur = value;
                    if (previewView != null) previewView.invalidate();
                    if (stop) ModConfig.save();
                });
        blurRow.setRowEnabled(ModConfig.glassEnabled && ModConfig.isBlurSupported());
        GhostComponents.divider(glassGroup);
        glassGroup.addView(blurRow, full());

        GhostSliderRow opacityRow = new GhostSliderRow(context, "Плотность заливки панелей",
                ModConfig.GLASS_OPACITY_MIN, ModConfig.GLASS_OPACITY_MAX, "%", ModConfig.glassOpacity,
                (value, stop) -> {
                    ModConfig.glassOpacity = value;
                    if (previewView != null) previewView.invalidate();
                    if (stop) ModConfig.save();
                });
        opacityRow.setRowEnabled(ModConfig.glassEnabled);
        GhostComponents.divider(glassGroup);
        glassGroup.addView(opacityRow, full());
        content.addView(glassGroup, full());

        TextView glassInfo = GhostUI.text(context, ModConfig.isBlurSupported()
                        ? "Размытие обоев под панелями считается один раз и кэшируется."
                        : "Android 11 и ниже: размытия нет, панели рисуются полупрозрачными с рамкой.",
                12.5f, GhostUI.SECONDARY, false);
        glassInfo.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 4));
        content.addView(glassInfo, full());

        content.addView(GhostComponents.sectionCompact(context, "ОБОИ"), full());
        LinearLayout wpGroup = GhostComponents.group(context, glassManager);

        addRow(wpGroup, context, GhostIconView.Icon.PALETTE, "Источник обоев",
                null, getWallpaperModeName(ModConfig.wallpaperMode), this::showWallpaperModeDialog);

        if (ModConfig.wallpaperMode == ModConfig.WP_COLOR) {
            addRow(wpGroup, context, GhostIconView.Icon.PALETTE, "Цвет обоев",
                    null, colorHex(ModConfig.wallpaperColor1), () -> showColorPickerSheet(true));
        } else if (ModConfig.wallpaperMode == ModConfig.WP_GRADIENT) {
            addRow(wpGroup, context, GhostIconView.Icon.PALETTE, "Верхний цвет",
                    null, colorHex(ModConfig.wallpaperColor1), () -> showColorPickerSheet(true));
            addRow(wpGroup, context, GhostIconView.Icon.PALETTE, "Нижний цвет",
                    null, colorHex(ModConfig.wallpaperColor2), () -> showColorPickerSheet(false));
        } else if (ModConfig.wallpaperMode == ModConfig.WP_IMAGE) {
            addRow(wpGroup, context, GhostIconView.Icon.DOWNLOAD, "Выбрать картинку из галереи",
                    null, ModWallpaperManager.hasWallpaperImage() ? "Загружена" : "Не выбрана",
                    this::openGalleryForWallpaper);
            if (ModWallpaperManager.hasWallpaperImage()) {
                addRow(wpGroup, context, GhostIconView.Icon.GLASS, "Удалить сохранённую картинку",
                        null, null, this::confirmDeleteWallpaperImage);
            }
        }

        GhostSliderRow dimRow = new GhostSliderRow(context, "Затемнение обоев", 0, 100, "%",
                ModConfig.wallpaperDim, (value, stop) -> {
                    ModConfig.wallpaperDim = value;
                    if (previewView != null) previewView.invalidate();
                    if (stop) ModConfig.save();
                });
        GhostComponents.divider(wpGroup);
        wpGroup.addView(dimRow, full());

        GhostSliderRow wpBlurRow = new GhostSliderRow(context, "Размытие обоев", 0, 100, "%",
                ModConfig.wallpaperBlur, (value, stop) -> {
                    ModConfig.wallpaperBlur = value;
                    if (previewView != null) previewView.invalidate();
                    if (stop) ModConfig.save();
                });
        wpBlurRow.setRowEnabled(ModConfig.wallpaperMode == ModConfig.WP_IMAGE
                && ModWallpaperManager.hasWallpaperImage());
        GhostComponents.divider(wpGroup);
        wpGroup.addView(wpBlurRow, full());
        content.addView(wpGroup, full());

        TextView wpInfo = GhostUI.text(context, ModConfig.wallpaperMode == ModConfig.WP_IMAGE
                        ? "Картинка сжимается под экран и размывается в фоне без нагрузки при прокрутке."
                        : "Ползунок размытия обоев активен при выборе своей картинки из галереи.",
                12.5f, GhostUI.SECONDARY, false);
        wpInfo.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 4));
        content.addView(wpInfo, full());

        content.addView(GhostComponents.sectionCompact(context, "АВТООТКЛЮЧЕНИЕ СТЕКЛА"), full());
        LinearLayout autoGroup = GhostComponents.group(context, glassManager);
        addSwitch(autoGroup, context, GhostIconView.Icon.BATTERY, "При экономии батареи",
                "Отключать стекло в режиме энергосбережения",
                ModConfig.glassAutoOffBatterySaver, checked -> {
                    ModConfig.glassAutoOffBatterySaver = checked;
                    ModConfig.save();
                });
        addSwitch(autoGroup, context, GhostIconView.Icon.ZAP, "На слабых устройствах",
                "Отключать стекло на устройствах с малым объёмом памяти",
                ModConfig.glassAutoOffLowEnd, checked -> {
                    ModConfig.glassAutoOffLowEnd = checked;
                    ModConfig.save();
                });
        content.addView(autoGroup, full());
        content.addView(GhostUI.space(context, 20));
    }

    private String colorHex(int color) {
        return String.format("#%06X", 0xFFFFFF & color);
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

    private static String getWallpaperModeName(int mode) {
        switch (mode) {
            case ModConfig.WP_COLOR:
                return "Цвет";
            case ModConfig.WP_GRADIENT:
                return "Градиент";
            case ModConfig.WP_IMAGE:
                return "Картинка";
            case ModConfig.WP_NONE:
            default:
                return "Стандартные";
        }
    }

    private void showWallpaperModeDialog() {
        if (getParentActivity() == null) return;
        final CharSequence[] items = new CharSequence[]{
                "Стандартные", "Сплошной цвет", "Градиент", "Картинка из галереи"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Обои настроек");
        builder.setItems(items, (dialog, which) -> {
            int newMode;
            switch (which) {
                case 1:
                    newMode = ModConfig.WP_COLOR;
                    break;
                case 2:
                    newMode = ModConfig.WP_GRADIENT;
                    break;
                case 3:
                    newMode = ModConfig.WP_IMAGE;
                    break;
                case 0:
                default:
                    newMode = ModConfig.WP_NONE;
                    break;
            }
            if (newMode == ModConfig.WP_IMAGE && !ModWallpaperManager.hasWallpaperImage()) {
                ModConfig.wallpaperMode = ModConfig.WP_IMAGE;
                ModConfig.save();
                rebuildContent();
                openGalleryForWallpaper();
                return;
            }
            ModConfig.wallpaperMode = newMode;
            ModConfig.save();
            rebuildContent();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    private void showColorPickerSheet(final boolean firstColor) {
        final Context context = getParentActivity();
        if (context == null) return;
        final int initialColor = firstColor ? ModConfig.wallpaperColor1 : ModConfig.wallpaperColor2;
        final int[] pickedColor = new int[]{initialColor};

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));

        TextView titleView = new TextView(context);
        titleView.setText(firstColor
                ? (ModConfig.wallpaperMode == ModConfig.WP_GRADIENT ? "Верхний цвет градиента" : "Цвет обоев")
                : "Нижний цвет градиента");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        container.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 22, 4, 22, 8));

        ColorPicker colorPicker = new ColorPicker(context, false, (color, num, applyNow) -> {
            pickedColor[0] = color | 0xFF000000;
            if (firstColor) {
                ModConfig.wallpaperColor1 = pickedColor[0];
            } else {
                ModConfig.wallpaperColor2 = pickedColor[0];
            }
            if (previewView != null) previewView.invalidate();
        }) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(300), MeasureSpec.EXACTLY));
            }
        };
        colorPicker.setColor(initialColor, 0);
        colorPicker.setType(-1, true, 1, 1, false, 0, false);
        container.addView(colorPicker, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 300));

        LinearLayout buttonsRow = new LinearLayout(context);
        buttonsRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonsRow.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);

        final boolean[] applied = new boolean[]{false};
        final BottomSheet sheet = new BottomSheet(context, true) {
            @Override
            public void dismiss() {
                if (!applied[0]) {
                    if (firstColor) {
                        ModConfig.wallpaperColor1 = initialColor;
                    } else {
                        ModConfig.wallpaperColor2 = initialColor;
                    }
                    if (previewView != null) previewView.invalidate();
                }
                super.dismiss();
            }
        };

        TextView cancelBtn = new TextView(context);
        cancelBtn.setText("Отмена");
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        cancelBtn.setTypeface(AndroidUtilities.bold());
        cancelBtn.setTextColor(Theme.getColor(Theme.key_dialogTextBlue2));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        cancelBtn.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector), 2));
        cancelBtn.setOnClickListener(v -> sheet.dismiss());
        buttonsRow.addView(cancelBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 38, 0, 0, 8, 0));

        TextView saveBtn = new TextView(context);
        saveBtn.setText("Применить");
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        saveBtn.setTypeface(AndroidUtilities.bold());
        saveBtn.setTextColor(Theme.getColor(Theme.key_dialogTextBlue2));
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        saveBtn.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector), 2));
        saveBtn.setOnClickListener(v -> {
            applied[0] = true;
            int finalColor = colorPicker.getColor() | 0xFF000000;
            if (firstColor) {
                ModConfig.wallpaperColor1 = finalColor;
            } else {
                ModConfig.wallpaperColor2 = finalColor;
            }
            ModConfig.save();
            previewView.invalidate();
            rebuildContent();
            sheet.dismiss();
        });
        buttonsRow.addView(saveBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 38));

        container.addView(buttonsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.RIGHT, 16, 6, 16, 0));

        sheet.setCustomView(container);
        showDialog(sheet);
    }

    private void openGalleryForWallpaper() {
        if (getParentActivity() == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Выберите обои"), REQUEST_PICK_WALLPAPER);
        } catch (Throwable t) {
            FileLog.e(t);
            try {
                Intent fallback = new Intent(Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                fallback.setType("image/*");
                startActivityForResult(fallback, REQUEST_PICK_WALLPAPER);
            } catch (Throwable t2) {
                FileLog.e(t2);
                BulletinFactory.of(this).createErrorBulletin("Не удалось открыть галерею").show();
            }
        }
    }

    private void confirmDeleteWallpaperImage() {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить картинку обоев?");
        builder.setMessage("Сохранённый файл обоев будет удалён, а фон переключится на стандартные обои.");
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            ModWallpaperManager.deleteWallpaperFile();
            ModConfig.wallpaperMode = ModConfig.WP_NONE;
            ModConfig.save();
            rebuildContent();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_PICK_WALLPAPER) {
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null && getParentActivity() != null) {
                final Uri uri = data.getData();
                final AlertDialog progressDialog = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
                progressDialog.setCanCancel(false);
                progressDialog.showDelayed(180);

                ModWallpaperManager.saveWallpaperFromUri(getParentActivity(), uri, success -> {
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignore) {
                    }
                    if (isFinishing()) return;
                    rebuildContent();
                    if (success) {
                        BulletinFactory.of(ModSettingsActivity.this)
                                .createSimpleBulletin(R.raw.contact_check, "Обои сохранены").show();
                    } else {
                        BulletinFactory.of(ModSettingsActivity.this)
                                .createErrorBulletin("Не удалось загрузить изображение").show();
                    }
                });
            } else if (ModConfig.wallpaperMode == ModConfig.WP_IMAGE && !ModWallpaperManager.hasWallpaperImage()) {
                ModConfig.wallpaperMode = ModConfig.WP_NONE;
                ModConfig.save();
                rebuildContent();
            }
            return;
        }
        super.onActivityResultFragment(requestCode, resultCode, data);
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

    /** Живое превью обоев и стеклянной карточки в стиле Ghost UI. */
    private static class WallpaperPreviewView extends View {
        private final Drawable wallpaperDrawable;
        private final Path clipPath = new Path();
        private final RectF cardRect = new RectF();
        private final RectF glassRect = new RectF();
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glassFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glassStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        WallpaperPreviewView(Context context) {
            super(context);
            wallpaperDrawable = ModWallpaperManager.createDrawable(true);
            wallpaperDrawable.setCallback(new Drawable.Callback() {
                @Override
                public void invalidateDrawable(@NonNull Drawable who) {
                    invalidate();
                }

                @Override
                public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {
                    postDelayed(what, Math.max(0L, when - android.os.SystemClock.uptimeMillis()));
                }

                @Override
                public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {
                    removeCallbacks(what);
                }
            });

            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(AndroidUtilities.dp(1));
            borderPaint.setColor(GhostUI.GLASS_BORDER);

            glassStrokePaint.setStyle(Paint.Style.STROKE);
            glassStrokePaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(0.7f)));
            glassStrokePaint.setColor(GhostUI.GLASS_BORDER);

            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextSize(AndroidUtilities.dp(14));

            subTextPaint.setColor(0xCCFFFFFF);
            subTextPaint.setTextSize(AndroidUtilities.dp(12));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            super.onMeasure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(150), MeasureSpec.EXACTLY)
            );
        }

        @Override
        protected void onDetachedFromWindow() {
            wallpaperDrawable.setCallback(null);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float radius = AndroidUtilities.dpf2(24);
            cardRect.set(0, AndroidUtilities.dpf2(4), getWidth(), getHeight() - AndroidUtilities.dpf2(4));

            int save = canvas.save();
            clipPath.rewind();
            clipPath.addRoundRect(cardRect, radius, radius, Path.Direction.CW);
            canvas.clipPath(clipPath);

            wallpaperDrawable.setBounds(
                    Math.round(cardRect.left), Math.round(cardRect.top),
                    Math.round(cardRect.right), Math.round(cardRect.bottom)
            );
            wallpaperDrawable.draw(canvas);

            float gMarginH = AndroidUtilities.dp(18);
            float gHeight = AndroidUtilities.dp(62);
            float gTop = cardRect.centerY() - gHeight / 2f;
            glassRect.set(cardRect.left + gMarginH, gTop, cardRect.right - gMarginH, gTop + gHeight);
            float gRadius = AndroidUtilities.dp(16);

            if (ModConfig.isGlassActive()) {
                glassFillPaint.setColor(0x55161721);
            } else {
                glassFillPaint.setColor(0xF21D1E27);
            }
            canvas.drawRoundRect(glassRect, gRadius, gRadius, glassFillPaint);
            canvas.drawRoundRect(glassRect, gRadius, gRadius, glassStrokePaint);

            float textX = glassRect.left + AndroidUtilities.dp(14);
            canvas.drawText("Предпросмотр Liquid Glass", textX, glassRect.top + AndroidUtilities.dp(25), textPaint);
            String sub = "Обои: " + getWallpaperModeName(ModConfig.wallpaperMode)
                    + " · Затемнение " + ModConfig.wallpaperDim + "%";
            canvas.drawText(sub, textX, glassRect.top + AndroidUtilities.dp(45), subTextPaint);

            canvas.restoreToCount(save);
            canvas.drawRoundRect(cardRect, radius, radius, borderPaint);
        }
    }
}
