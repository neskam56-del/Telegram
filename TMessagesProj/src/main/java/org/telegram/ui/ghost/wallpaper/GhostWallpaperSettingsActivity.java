package org.telegram.ui.ghost.wallpaper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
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

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.ghost.design.GhostComponents;
import org.telegram.ui.ghost.design.GhostGlassManager;
import org.telegram.ui.ghost.design.GhostIconView;
import org.telegram.ui.ghost.design.GhostSliderRow;
import org.telegram.ui.ghost.design.GhostSwitch;
import org.telegram.ui.ghost.design.GhostUI;

import static org.telegram.ui.ghost.design.GhostUI.dp;
import static org.telegram.ui.ghost.design.GhostUI.full;

/**
 * Экран «Фон и глубина» Ghostgram: свои обои и эффект глубины отдельно для профиля,
 * настроек и нижней панели (Dock). Стиль Ghost UI 2.0 — стеклянные карточки,
 * лавандовые линейные иконки, нативные переключатели, живой предпросмотр.
 */
public class GhostWallpaperSettingsActivity extends BaseFragment {

    private static final int REQ_PICK_BACK = 961;
    private static final int REQ_PICK_FRONT = 962;

    private GhostWallpaperConfig config;
    private FrameLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private LinearLayout toolbar;
    private GhostGlassManager glassManager;
    private PreviewView previewView;
    private int insetTop;
    private int insetBottom;
    private boolean firstResume = true;

    /** target, для которого выбирается картинка прямо сейчас. */
    private String pendingTarget;
    private boolean pendingFront;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        if (getParentActivity() != null) {
            config = new GhostWallpaperConfig(getParentActivity());
        }
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        if (glassManager != null) {
            glassManager.release();
            glassManager = null;
        }
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
        if (config == null) {
            config = new GhostWallpaperConfig(context);
        }
        actionBar.setAddToContainer(false);
        actionBar.setVisibility(View.GONE);

        root = new FrameLayout(context);
        root.setBackground(GhostUI.rounded(context, GhostUI.BACKGROUND, 0));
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

        toolbar = GhostComponents.toolbar(context, "Фон и глубина", this::finishFragment, null);
        root.addView(toolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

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

        previewView = new PreviewView(context, config);
        content.addView(previewView, full());

        content.addView(GhostComponents.sectionCompact(context, "ЭФФЕКТ ГЛУБИНЫ"), full());
        LinearLayout depthGroup = GhostComponents.group(context, glassManager);

        addSwitch(depthGroup, context, GhostIconView.Icon.MOVE, "Эффект глубины",
                "Параллакс обоев при наклоне устройства", config.depthGlobal(), checked -> {
                    config.setDepthGlobal(checked);
                    rebuildContent();
                });

        GhostSliderRow strengthRow = new GhostSliderRow(context, "Сила эффекта", 0, 100, "%",
                config.depthStrength(), (value, stop) -> {
                    config.setDepthStrength(value);
                    if (previewView != null) previewView.invalidate();
                });
        strengthRow.setRowEnabled(config.depthGlobal());
        GhostComponents.divider(depthGroup);
        depthGroup.addView(strengthRow, full());

        addSwitch(depthGroup, context, GhostIconView.Icon.REFRESH, "Инверсия направления",
                "Меняет сторону смещения обоев", config.depthInverted(), checked -> {
                    config.setDepthInverted(checked);
                    if (previewView != null) previewView.invalidate();
                });
        content.addView(depthGroup, full());

        TextView depthInfo = GhostUI.text(context,
                "Сенсор подключается только пока экран виден и эффект включён. При выключенных системных анимациях "
                        + "или в режиме экономии батареи глубины нет — обои остаются статичными.",
                12.5f, GhostUI.SECONDARY, false);
        depthInfo.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 4));
        content.addView(depthInfo, full());

        content.addView(GhostComponents.sectionCompact(context, "ПРОФИЛЬ"), full());
        buildTargetGroup(context, GhostWallpaperConfig.TARGET_PROFILE);

        content.addView(GhostComponents.sectionCompact(context, "НАСТРОЙКИ"), full());
        buildTargetGroup(context, GhostWallpaperConfig.TARGET_SETTINGS);

        content.addView(GhostComponents.sectionCompact(context, "НИЖНЯЯ ПАНЕЛЬ"), full());
        buildTargetGroup(context, GhostWallpaperConfig.TARGET_DOCK);

        content.addView(GhostUI.space(context, 20));
    }

    private void buildTargetGroup(Context context, String target) {
        LinearLayout group = GhostComponents.group(context, glassManager);

        addSwitch(group, context, GhostIconView.Icon.PALETTE, "Свои обои",
                "Своя картинка для этого экрана", config.wallpaperEnabled(target), checked -> {
                    config.setWallpaperEnabled(target, checked);
                    rebuildContent();
                });

        if (config.wallpaperEnabled(target)) {
            addRow(group, context, GhostIconView.Icon.DOWNLOAD, "Выбрать картинку",
                    null, GhostWallpaperStore.hasImage(target, false) ? "Загружена" : "Не выбрана",
                    () -> openPicker(target, false));

            addRow(group, context, GhostIconView.Icon.GLASS, "Передний слой (PNG)",
                    "Прозрачная картинка поверх — усиливает глубину",
                    GhostWallpaperStore.hasImage(target, true) ? "Загружен" : "Не выбран",
                    () -> openPicker(target, true));

            addSwitch(group, context, GhostIconView.Icon.MOVE, "Глубина на этом экране",
                    null, config.depthEnabledOwn(target), checked -> {
                        config.setDepthEnabled(target, checked);
                        rebuildContent();
                    });

            GhostSliderRow dimRow = new GhostSliderRow(context, "Затемнение", 0, 80, "%",
                    config.dim(target), (value, stop) -> {
                        config.setDim(target, value);
                        if (previewView != null) previewView.invalidate();
                    });
            GhostComponents.divider(group);
            group.addView(dimRow, full());

            if (GhostWallpaperStore.hasAnyImage(target)) {
                addRow(group, context, GhostIconView.Icon.CLOSE, "Удалить картинки",
                        null, null, () -> confirmDelete(target));
            }
        }

        content.addView(group, full());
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
        parent.addView(GhostComponents.switchRow(context, icon, title, subtitle, checked, listener), full());
    }

    private void openPicker(String target, boolean front) {
        if (getParentActivity() == null) {
            return;
        }
        pendingTarget = target;
        pendingFront = front;
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType(front ? "image/*" : "image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Выберите картинку"),
                    front ? REQ_PICK_FRONT : REQ_PICK_BACK);
        } catch (Throwable t) {
            org.telegram.messenger.FileLog.e(t);
            BulletinFactory.of(this).createErrorBulletin("Не удалось открыть галерею").show();
        }
    }

    private void confirmDelete(String target) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить картинки?");
        builder.setMessage("Сохранённые обои и передний слой будут удалены.");
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            GhostWallpaperStore.deleteTarget(target);
            config.bumpRevision(target);
            rebuildContent();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_PICK_BACK || requestCode == REQ_PICK_FRONT) {
            final boolean front = requestCode == REQ_PICK_FRONT;
            final String target = pendingTarget;
            pendingTarget = null;
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null
                    && getParentActivity() != null && target != null) {
                final Uri uri = data.getData();
                final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
                progress.setCanCancel(false);
                progress.showDelayed(180);
                GhostWallpaperStore.saveFromUri(getParentActivity(), target, uri, front, success -> {
                    try {
                        progress.dismiss();
                    } catch (Throwable ignore) {
                    }
                    if (isFinishing()) {
                        return;
                    }
                    if (success) {
                        config.bumpRevision(target);
                        rebuildContent();
                        BulletinFactory.of(GhostWallpaperSettingsActivity.this)
                                .createSimpleBulletin(R.raw.contact_check, "Сохранено").show();
                    } else {
                        BulletinFactory.of(GhostWallpaperSettingsActivity.this)
                                .createErrorBulletin("Не удалось загрузить изображение").show();
                    }
                });
            }
            return;
        }
        super.onActivityResultFragment(requestCode, resultCode, data);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (firstResume) {
            firstResume = false;
        } else {
            rebuildContent();
        }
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

    /** Живой предпросмотр: обои настроек + затемнение + подсказка о глубине. */
    private static class PreviewView extends View {
        private final GhostWallpaperConfig config;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint dimPaint = new Paint();
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF cardRect = new RectF();

        PreviewView(Context context, GhostWallpaperConfig config) {
            super(context);
            this.config = config;
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(0.7f)));
            borderPaint.setColor(GhostUI.GLASS_BORDER);
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextSize(AndroidUtilities.dp(14));
            subPaint.setColor(0xCCFFFFFF);
            subPaint.setTextSize(AndroidUtilities.dp(12));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(150), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float radius = AndroidUtilities.dpf2(24);
            cardRect.set(0, AndroidUtilities.dpf2(4), getWidth(), getHeight() - AndroidUtilities.dpf2(4));
            int save = canvas.save();
            clip.rewind();
            clip.addRoundRect(cardRect, radius, radius, Path.Direction.CW);
            canvas.clipPath(clip);

            Bitmap bmp = GhostWallpaperStore.getCached(config, GhostWallpaperConfig.TARGET_SETTINGS, false);
            if (bmp != null && !bmp.isRecycled()) {
                paint.setColor(0xFFFFFFFF);
                canvas.drawBitmap(bmp, null, cardRect, paint);
            } else {
                paint.setColor(GhostUI.SURFACE);
                canvas.drawRect(cardRect, paint);
            }
            Bitmap front = GhostWallpaperStore.getCached(config, GhostWallpaperConfig.TARGET_SETTINGS, true);
            if (front != null && !front.isRecycled()) {
                paint.setAlpha(255);
                canvas.drawBitmap(front, null, cardRect, paint);
            }
            int dim = config.dim(GhostWallpaperConfig.TARGET_SETTINGS);
            if (dim > 0) {
                dimPaint.setColor(0xFF000000);
                dimPaint.setAlpha(Math.round(255f * dim / 100f));
                canvas.drawRect(cardRect, dimPaint);
            }

            String line1 = "Фон и глубина";
            String line2 = config.depthGlobal()
                    ? "Глубина: " + config.depthStrength() + "%" + (config.depthInverted() ? " · инверсия" : "")
                    : "Глубина выключена";
            canvas.drawText(line1, cardRect.left + AndroidUtilities.dp(18),
                    cardRect.top + AndroidUtilities.dp(30), textPaint);
            canvas.drawText(line2, cardRect.left + AndroidUtilities.dp(18),
                    cardRect.top + AndroidUtilities.dp(50), subPaint);

            canvas.restoreToCount(save);
            canvas.drawRoundRect(cardRect, radius, radius, borderPaint);
        }
    }
}
