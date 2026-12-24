package org.telegram.ui.ghost.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.Nullable;

import org.telegram.ghostgram.ModConfig;
import org.telegram.ghostgram.ui.ModGlassBackground;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.ghost.design.GhostComponents;
import org.telegram.ui.ghost.design.GhostIconView;
import org.telegram.ui.ghost.design.GhostUI;

import java.util.ArrayList;

/**
 * Капсула Ghost Island. Дерево создаётся один раз в конструкторе: обновления
 * прогресса меняют только текст/числа/индикатор, без пересоздания child-views.
 */
@SuppressLint("ViewConstructor")
public class GhostIslandView extends FrameLayout implements GhostIslandConfig.Listener {

    public interface Callback {
        void onIslandTap();

        void onIslandDoubleTap();

        void onIslandLongPress();

        void onIslandSwipe(int direction);

        void onIslandDragStart();

        void onIslandDragMove(float dx, float dy);

        void onIslandDragEnd();

        void onIslandAction(GhostIslandEvent.Action action);

        void onIslandExpandedChanged(boolean expanded);
    }

    public static final int SWIPE_LEFT = -1;
    public static final int SWIPE_RIGHT = 1;
    public static final int SWIPE_UP = 2;
    public static final int SWIPE_DOWN = 3;

    private static final int MAX_CONTROLS = 3;
    private static final int MAX_ACTIONS = 4;
    private static final int ICON_DP = 34;

    private final Context ctx;
    private final LinearLayout column;
    private final LinearLayout contentRow;
    private final LinearLayout textColumn;
    private final FrameLayout iconSlot;
    private final GhostIconView iconView;
    private final BackupImageView avatarView;
    private final ImageView bitmapIconView;
    private final GhostProgressView ringProgress;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView elapsedView;
    private final GhostEqualizerView equalizer;
    private final LinearLayout controlsRow;
    private final GhostUI.GhostIconButton[] controlButtons = new GhostUI.GhostIconButton[MAX_CONTROLS];
    private final LinearLayout expandedSection;
    private final GhostUI.GhostButton[] actionButtons = new GhostUI.GhostButton[MAX_ACTIONS];
    private final TextView detailsView;
    private final LinearLayout seekLayout;
    private final SeekBar musicSeekBar;
    private final TextView seekTimeView;
    private final GhostProgressView lineProgress;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF glassRect = new RectF();
    private final Path clipPath = new Path();
    @Nullable
    private LinearGradient sheenGradient;
    private int sheenHeight = -1;
    @Nullable
    private ValueAnimator expandedAnimator;
    @Nullable
    private Runnable pendingTap;
    private boolean longPressFired;

    private final int touchSlop;
    private final int densityDpi;

    @Nullable
    private ModGlassBackground glass;
    @Nullable
    private Callback callback;
    @Nullable
    private GhostIslandEvent event;
    @Nullable
    private TLObject avatarSubject;
    @Nullable
    private AvatarDrawable avatarDrawable;
    @Nullable
    private Runnable longPressPending;

    private float cornerRadius;
    private float downX, downY, lastX, lastY;
    private long lastTapUpTime;
    private boolean dragging;
    private boolean seekDragging;
    private boolean expanded;
    private boolean showing;
    private boolean released;
    private boolean configDirty = true;
    private int accent = GhostUI.ACCENT;
    private int textColor = 0xFFF4F5FA;
    private int configRevision = -1;
    private float pendingLevel;
    private float coverScale = 1f;
    private int progressTint = GhostUI.ACCENT;
    private int equalizerTint = GhostUI.ACCENT;
    private int iconTint = GhostUI.ACCENT;
    private int borderTint = 0x2EFFFFFF;

    @Nullable
    private Drawable customBackground;
    private String customBackgroundPath;
    private long customBackgroundStamp;
    private int customBackgroundBlur = -1;
    private int backgroundGeneration;
    @Nullable
    private Bitmap customIconBitmap;
    private String customIconPath;
    private long customIconStamp;
    private int customIconGeneration;
    @Nullable
    private Typeface customTypeface;
    private String customFontPath;
    @Nullable
    private Bitmap musicPaletteSource;
    private int musicPaletteColor;
    @Nullable
    private Path backgroundPath;
    private boolean backgroundFailed;

    public GhostIslandView(Context context) {
        super(context);
        ctx = context;
        densityDpi = context.getResources().getDisplayMetrics().densityDpi;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);

        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        addView(column, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentRow = new LinearLayout(context);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.CENTER_VERTICAL);
        contentRow.setClipChildren(false);
        contentRow.setClipToPadding(false);
        column.addView(contentRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        iconSlot = new FrameLayout(context);
        iconSlot.setClipChildren(false);
        contentRow.addView(iconSlot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        avatarView = new BackupImageView(context);
        avatarView.setVisibility(GONE);
        iconSlot.addView(avatarView, new FrameLayout.LayoutParams(0, 0));

        bitmapIconView = new ImageView(context);
        bitmapIconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bitmapIconView.setClipToOutline(true);
        bitmapIconView.setVisibility(GONE);
        iconSlot.addView(bitmapIconView, new FrameLayout.LayoutParams(0, 0));

        iconView = new GhostIconView(context, GhostIconView.Icon.GHOST, GhostUI.ACCENT);
        iconView.setIcon(GhostIconView.Icon.GHOST, false);
        iconSlot.addView(iconView, new FrameLayout.LayoutParams(0, 0));

        ringProgress = new GhostProgressView(context);
        ringProgress.setMode(GhostProgressView.MODE_RING);
        ringProgress.setVisibility(GONE);
        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(0, 0);
        ringLp.gravity = Gravity.CENTER;
        iconSlot.addView(ringProgress, ringLp);

        textColumn = new LinearLayout(context);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(context);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setIncludeFontPadding(false);
        titleView.setLetterSpacing(0.01f);
        titleView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        subtitleView = new TextView(context);
        subtitleView.setMaxLines(1);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setIncludeFontPadding(false);
        textColumn.addView(titleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        textColumn.addView(subtitleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contentRow.addView(textColumn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        elapsedView = new TextView(context);
        elapsedView.setMaxLines(1);
        elapsedView.setIncludeFontPadding(false);
        // Tabular digits: elapsed time must not jitter while it ticks.
        elapsedView.setFontFeatureSettings("tnum");
        elapsedView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        elapsedView.setVisibility(GONE);
        contentRow.addView(elapsedView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        equalizer = new GhostEqualizerView(context);
        equalizer.setVisibility(GONE);
        contentRow.addView(equalizer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        controlsRow = new LinearLayout(context);
        controlsRow.setOrientation(LinearLayout.HORIZONTAL);
        controlsRow.setGravity(Gravity.CENTER_VERTICAL);
        controlsRow.setClipChildren(false);
        controlsRow.setClipToPadding(false);
        controlsRow.setVisibility(GONE);
        contentRow.addView(controlsRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < MAX_CONTROLS; i++) {
            GhostUI.GhostIconButton button = GhostComponents.iconButton(context, GhostIconView.Icon.PLAY, GhostUI.ACCENT);
            button.setVisibility(GONE);
            final int index = i;
            button.setOnClickListener(v -> fireControl(index));
            controlButtons[i] = button;
            controlsRow.addView(button);
        }

        detailsView = new TextView(context);
        detailsView.setMaxLines(6);
        detailsView.setEllipsize(TextUtils.TruncateAt.END);
        detailsView.setVisibility(GONE);
        column.addView(detailsView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        seekLayout = new LinearLayout(context);
        seekLayout.setOrientation(LinearLayout.VERTICAL);
        seekLayout.setVisibility(GONE);
        musicSeekBar = new SeekBar(context);
        musicSeekBar.setMax(1000);
        musicSeekBar.setPadding(0, 0, 0, 0);
        musicSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                seekDragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                seekDragging = false;
                GhostIslandEvent current = event;
                if (current != null && current.onSeek != null) {
                    try {
                        current.onSeek.onSeek(seekBar.getProgress() / 1000f);
                    } catch (Throwable t) {
                        FileLog.e(t);
                    }
                }
            }
        });
        seekLayout.addView(musicSeekBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(24)));
        seekTimeView = new TextView(context);
        seekTimeView.setSingleLine(true);
        seekTimeView.setIncludeFontPadding(false);
        seekTimeView.setFontFeatureSettings("tnum");
        seekTimeView.setGravity(Gravity.END);
        seekLayout.addView(seekTimeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(seekLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        expandedSection = new LinearLayout(context);
        expandedSection.setOrientation(LinearLayout.HORIZONTAL);
        expandedSection.setGravity(Gravity.CENTER_VERTICAL);
        expandedSection.setClipChildren(false);
        expandedSection.setClipToPadding(false);
        expandedSection.setVisibility(GONE);
        column.addView(expandedSection, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        for (int i = 0; i < MAX_ACTIONS; i++) {
            GhostUI.GhostButton button = GhostUI.button(context, "", GhostUI.ACCENT);
            button.setGravity(Gravity.CENTER);
            button.setMaxLines(1);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setVisibility(GONE);
            final int index = i;
            button.setOnClickListener(v -> fireActionButton(index));
            actionButtons[i] = button;
            expandedSection.addView(button, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        lineProgress = new GhostProgressView(context);
        lineProgress.setMode(GhostProgressView.MODE_LINE);
        lineProgress.setVisibility(GONE);
        column.addView(lineProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));

        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                float radius = Math.min(cornerRadius, Math.min(view.getWidth(), view.getHeight()) / 2f);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });

        applyConfig();
        GhostIslandConfig.addListener(this);
    }

    // ======================================================= публичный API

    public void setCallback(@Nullable Callback callback) {
        this.callback = callback;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public boolean isShowing() {
        return showing;
    }

    public void setShowing(boolean value) {
        if (showing == value) {
            return;
        }
        showing = value;
        setVisibility(value ? VISIBLE : GONE);
        updateAnimatedDrawableState();
        syncActiveState();
        if (!value) {
            cancelPendingLongPress();
            cancelPendingTap();
            dragging = false;
            setTranslationX(0f);
            setTranslationY(0f);
        }
        invalidate();
    }

    public void setExpanded(boolean value, boolean animate) {
        if (expanded == value) {
            return;
        }
        expanded = value;
        applyExpandedHeight(animate);
        syncActiveState();
        requestLayout();
        invalidate();
        if (callback != null) {
            callback.onIslandExpandedChanged(expanded);
        }
    }

    public void toggleExpanded() {
        setExpanded(!expanded, true);
    }

    /** Полная привязка события (изменилось содержимое). */
    public void bindEvent(@Nullable GhostIslandEvent next, boolean expandHint) {
        boolean groupChanged = event != null && next != null && event.group != next.group;
        if (groupChanged || next == null) {
            customIconBitmap = null;
            customIconPath = null;
            customIconStamp = 0L;
            customIconGeneration++;
        }
        boolean changed = configDirty || !isSameContent(event, next);
        event = next;
        configDirty = false;
        if (next != null) {
            reloadCustomIcon();
        }
        if (changed) {
            rebuildContent();
        }
        if (next != null && expandHint != expanded) {
            expanded = expandHint;
            applyExpandedHeight(showing);
            if (callback != null) {
                callback.onIslandExpandedChanged(expanded);
            }
        }
        refreshVisibility();
        applyProgress(next);
        applyElapsed(next);
        applyAudioLevel(next);
    }

    /** Дешёвый путь на каждый тик прогресса: только числа, без перестроек. */
    public void updateEvent(@Nullable GhostIslandEvent next) {
        if (next == null || event == null || !event.key.equals(next.key)) {
            bindEvent(next, expanded);
            return;
        }
        boolean changed = configDirty || !isSameContent(event, next);
        event = next;
        configDirty = false;
        if (changed) {
            rebuildContent();
            refreshVisibility();
        }
        applyProgress(next);
        applyElapsed(next);
        applyAudioLevel(next);
    }

    private void applyAudioLevel(@Nullable GhostIslandEvent current) {
        if (current != null && current.audioLevel >= 0f) {
            pendingLevel = Math.max(0f, Math.min(1f, current.audioLevel));
            if (showing && equalizer.getVisibility() == VISIBLE) {
                equalizer.setLevel(pendingLevel);
            }
        }
    }

    /** Реальный уровень звука 0..1 (запись/звонок). */
    public void setAudioLevel(float level) {
        pendingLevel = Math.max(0f, Math.min(1f, level));
        if (showing && equalizer.getVisibility() == VISIBLE) {
            equalizer.setLevel(pendingLevel);
        }
    }

    @Override
    public void onGhostIslandConfigChanged() {
        applyConfig();
        configDirty = true;
        bindEvent(event, expanded);
    }

    public void release() {
        released = true;
        GhostIslandConfig.removeListener(this);
        cancelPendingLongPress();
        equalizer.release();
        ringProgress.release();
        lineProgress.release();
        expandedSection.animate().cancel();
        if (expandedAnimator != null) {
            expandedAnimator.cancel();
            expandedAnimator = null;
        }
        cancelPendingTap();
        bitmapIconView.animate().cancel();
        musicSeekBar.setOnSeekBarChangeListener(null);
        if (glass != null) {
            glass.release();
            glass = null;
        }
        if (customBackground != null) {
            GhostIslandMedia.setAnimatedRunning(customBackground, false);
            customBackground = null;
        }
        customBackgroundPath = null;
        customBackgroundStamp = 0L;
        customBackgroundBlur = -1;
        backgroundGeneration++;
        customIconGeneration++;
        avatarView.clearImage();
        bitmapIconView.setImageDrawable(null);
        avatarDrawable = null;
        avatarSubject = null;
        customIconBitmap = null;
        customIconPath = null;
        customIconStamp = 0L;
        musicPaletteSource = null;
        event = null;
        callback = null;
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        removeAllViews();
    }

    // ======================================================= размеры из конфига

    public void applyConfig() {
        float scale = GhostIslandConfig.scalePercent / 100f;
        float textScale = (GhostIslandConfig.textScalePercent / 100f)
                * (GhostIslandConfig.textSizeScalePercent / 100f);
        cornerRadius = AndroidUtilities.dp(GhostIslandConfig.cornerRadiusDp);
        configRevision = GhostIslandConfig.getRevision();
        configDirty = true;

        int iconSize = AndroidUtilities.dp(Math.round(ICON_DP * scale));
        int coverSize = AndroidUtilities.dp(Math.round(ICON_DP * scale
                * GhostIslandConfig.coverSizePercent / 100f));
        setSize(iconView, iconSize, iconSize);
        setSize(avatarView, coverSize, coverSize);
        setSize(bitmapIconView, coverSize, coverSize);
        avatarView.setRoundRadius(AndroidUtilities.dp(GhostIslandConfig.coverRadiusDp));
        android.graphics.drawable.GradientDrawable coverBg = new android.graphics.drawable.GradientDrawable();
        coverBg.setColor(0x20FFFFFF);
        coverBg.setCornerRadius(AndroidUtilities.dp(GhostIslandConfig.coverRadiusDp));
        bitmapIconView.setBackground(coverBg);
        FrameLayout.LayoutParams ringLp = (FrameLayout.LayoutParams) ringProgress.getLayoutParams();
        ringLp.width = iconSize + AndroidUtilities.dp(8);
        ringLp.height = ringLp.width;
        ringProgress.setLayoutParams(ringLp);
        ringProgress.setThicknessDp(2.5f * scale);
        ringProgress.setCornerRadius(cornerRadius);

        column.setPadding(
                AndroidUtilities.dp(Math.round(12 * scale)),
                AndroidUtilities.dp(Math.round(9 * scale)),
                AndroidUtilities.dp(Math.round(12 * scale)),
                AndroidUtilities.dp(Math.round(9 * scale)));

        Typeface typeface = loadCustomTypeface();
        if (typeface != null) {
            titleView.setTypeface(typeface);
            subtitleView.setTypeface(typeface);
            elapsedView.setTypeface(typeface);
            detailsView.setTypeface(typeface);
            seekTimeView.setTypeface(typeface);
        } else {
            titleView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
            subtitleView.setTypeface(Typeface.DEFAULT);
            elapsedView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
            detailsView.setTypeface(Typeface.DEFAULT);
            seekTimeView.setTypeface(Typeface.DEFAULT);
        }
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * textScale);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * textScale);
        elapsedView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * textScale);
        detailsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * textScale);
        seekTimeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * textScale);

        LinearLayout.LayoutParams textLp = (LinearLayout.LayoutParams) textColumn.getLayoutParams();
        textLp.leftMargin = AndroidUtilities.dp(Math.round(10 * scale));
        textLp.rightMargin = AndroidUtilities.dp(6);
        textColumn.setLayoutParams(textLp);

        LinearLayout.LayoutParams elapsedLp = (LinearLayout.LayoutParams) elapsedView.getLayoutParams();
        elapsedLp.leftMargin = AndroidUtilities.dp(8);
        elapsedLp.rightMargin = AndroidUtilities.dp(2);
        elapsedView.setLayoutParams(elapsedLp);

        LinearLayout.LayoutParams eqLp = (LinearLayout.LayoutParams) equalizer.getLayoutParams();
        eqLp.width = AndroidUtilities.dp(Math.round(22 * scale));
        eqLp.height = AndroidUtilities.dp(Math.round(18 * scale));
        eqLp.leftMargin = AndroidUtilities.dp(8);
        equalizer.setLayoutParams(eqLp);

        LinearLayout.LayoutParams controlsLp = (LinearLayout.LayoutParams) controlsRow.getLayoutParams();
        controlsLp.leftMargin = AndroidUtilities.dp(6);
        controlsRow.setLayoutParams(controlsLp);
        int controlSize = AndroidUtilities.dp(Math.round(34 * scale));
        for (GhostUI.GhostIconButton button : controlButtons) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) button.getLayoutParams();
            lp.width = controlSize;
            lp.height = controlSize;
            lp.leftMargin = AndroidUtilities.dp(2);
            button.setLayoutParams(lp);
        }

        int actionHeight = AndroidUtilities.dp(Math.round(40 * scale));
        for (GhostUI.GhostButton button : actionButtons) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) button.getLayoutParams();
            lp.height = actionHeight;
            lp.leftMargin = AndroidUtilities.dp(3);
            lp.rightMargin = AndroidUtilities.dp(3);
            button.setLayoutParams(lp);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * textScale);
        }
        LinearLayout.LayoutParams expandedLp = (LinearLayout.LayoutParams) expandedSection.getLayoutParams();
        expandedLp.topMargin = AndroidUtilities.dp(Math.round(8 * scale));
        expandedLp.height = expanded ? actionHeight : 0;
        expandedSection.setLayoutParams(expandedLp);

        LinearLayout.LayoutParams lineLp = (LinearLayout.LayoutParams) lineProgress.getLayoutParams();
        lineLp.height = Math.max(2, AndroidUtilities.dp(Math.round(3 * scale)));
        lineLp.topMargin = AndroidUtilities.dp(6);
        lineProgress.setLayoutParams(lineLp);
        lineProgress.setThicknessDp(3f * scale);
        lineProgress.setCornerRadius(cornerRadius);

        textColor = resolveTextColor();
        int secondary = GhostIslandConfig.secondaryTextColor;
        titleView.setTextColor(textColor);
        subtitleView.setTextColor(Theme.multAlpha(secondary, 0.9f));
        elapsedView.setTextColor(Theme.multAlpha(secondary, 0.9f));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dp(Math.max(0f, GhostIslandConfig.borderWidthDp)));

        int elevationDp = 0;
        if (GhostIslandConfig.glow && !GhostIslandConfig.powerSaving()) {
            elevationDp = Math.round(10 + GhostIslandConfig.glowStrengthPercent * 0.14f);
        } else if (GhostIslandConfig.shadow) {
            elevationDp = GhostIslandConfig.shadowSizeDp;
        }
        setElevation(AndroidUtilities.dp(elevationDp));
        reloadCustomBackground();
        reloadCustomIcon();
        if (glass != null) {
            glass.invalidate();
        }
        requestLayout();
        invalidate();
    }

    private int resolveTextColor() {
        int configured = GhostIslandConfig.textColor;
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_PURE_BLACK) {
            return configured;
        }
        // На светлой теме и светлой подложке не даём белому тексту пропасть.
        int fill = GhostIslandConfig.fillColor | 0xFF000000;
        int alpha = Math.round(GhostIslandConfig.fillPercent * 2.55f);
        int flat = Color.argb(255, Color.red(fill), Color.green(fill), Color.blue(fill));
        double luminance = (0.299 * Color.red(flat) + 0.587 * Color.green(flat)
                + 0.114 * Color.blue(flat)) / 255d;
        if (luminance > 0.62 && configured == 0xFFF5F4FA && alpha > 180) {
            return 0xFF15161F;
        }
        return configured;
    }

    @Nullable
    private Typeface loadCustomTypeface() {
        String path = GhostIslandConfig.customFontUri;
        if (TextUtils.isEmpty(path)) {
            customFontPath = null;
            customTypeface = null;
            return null;
        }
        if (customTypeface != null && path.equals(customFontPath)) {
            return customTypeface;
        }
        final String requested = path;
        customFontPath = requested;
        Utilities.globalQueue.postRunnable(() -> {
            final Typeface typeface = GhostIslandMedia.loadTypeface(ctx, requested);
            AndroidUtilities.runOnUIThread(() -> {
                if (releasedView()) return;
                if (requested.equals(customFontPath)) {
                    customTypeface = typeface;
                    if (typeface != null) {
                        titleView.setTypeface(typeface);
                        subtitleView.setTypeface(typeface);
                        elapsedView.setTypeface(typeface);
                        detailsView.setTypeface(typeface);
                        seekTimeView.setTypeface(typeface);
                    }
                }
            });
        });
        return customTypeface;
    }

    private boolean releasedView() {
        return released;
    }

    private void reloadCustomBackground() {
        String path = GhostIslandConfig.backgroundUri;
        if (TextUtils.isEmpty(path)) {
            if (customBackground != null) {
                GhostIslandMedia.setAnimatedRunning(customBackground, false);
            }
            customBackground = null;
            customBackgroundPath = null;
            customBackgroundStamp = 0L;
            customBackgroundBlur = -1;
            backgroundGeneration++;
            return;
        }
        java.io.File file = new java.io.File(path);
        long stamp = file.lastModified();
        int blur = GhostIslandConfig.backgroundBlurPercent;
        if (customBackground != null && path.equals(customBackgroundPath)
                && stamp == customBackgroundStamp && blur == customBackgroundBlur) {
            return;
        }
        customBackgroundPath = path;
        customBackgroundStamp = stamp;
        customBackgroundBlur = blur;
        final int generation = ++backgroundGeneration;
        final String requested = path;
        final long requestedStamp = stamp;
        final int requestedBlur = blur;
        Utilities.globalQueue.postRunnable(() -> {
            Drawable drawable = GhostIslandMedia.loadDrawable(ctx, requested, 720);
            if (drawable instanceof android.graphics.drawable.BitmapDrawable && requestedBlur > 0) {
                try {
                    Bitmap bitmap = ((android.graphics.drawable.BitmapDrawable) drawable).getBitmap();
                    if (bitmap != null && !bitmap.isRecycled()) {
                        Bitmap mutable = bitmap.copy(Bitmap.Config.ARGB_8888, true);
                        if (mutable != null) {
                            Utilities.stackBlurBitmap(mutable, Math.max(1, Math.round(requestedBlur * 0.08f)));
                            drawable = new android.graphics.drawable.BitmapDrawable(ctx.getResources(), mutable);
                        }
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            final Drawable ready = drawable;
            AndroidUtilities.runOnUIThread(() -> {
                if (releasedView()) return;
                if (generation == backgroundGeneration && requested.equals(customBackgroundPath)
                        && requestedStamp == customBackgroundStamp && requestedBlur == customBackgroundBlur) {
                    if (customBackground != null && customBackground != ready) {
                        GhostIslandMedia.setAnimatedRunning(customBackground, false);
                    }
                    customBackground = ready;
                    // Новый баннер мог быть выбран после прошлой ошибки отрисовки.
                    backgroundFailed = false;
                    updateAnimatedDrawableState();
                    invalidate();
                }
            });
        });
    }

    private void reloadCustomIcon() {
        GhostIslandEvent current = event;
        String key = current == null ? null : GhostIslandConfig.categoryKey(current.group);
        String path = key == null ? null : GhostIslandConfig.getIconOverride(key);
        if (TextUtils.isEmpty(path)) {
            if (customIconBitmap != null) {
                customIconBitmap = null;
                customIconPath = null;
                customIconStamp = 0L;
                customIconGeneration++;
                refreshVisibility();
            }
            return;
        }
        long stamp = new java.io.File(path).lastModified();
        if (customIconBitmap != null && path.equals(customIconPath) && stamp == customIconStamp) {
            return;
        }
        customIconPath = path;
        customIconStamp = stamp;
        final int generation = ++customIconGeneration;
        final String requested = path;
        final long requestedStamp = stamp;
        Utilities.globalQueue.postRunnable(() -> {
            final Bitmap bitmap = GhostIslandMedia.loadBitmap(ctx, requested, 128);
            AndroidUtilities.runOnUIThread(() -> {
                if (releasedView()) return;
                if (generation == customIconGeneration && requested.equals(customIconPath)
                        && requestedStamp == customIconStamp) {
                    customIconBitmap = bitmap;
                    refreshVisibility();
                }
            });
        });
    }

    private void updateAnimatedDrawableState() {
        boolean run = showing && isAttachedToWindow() && getWindowVisibility() == VISIBLE
                && !GhostIslandConfig.powerSaving();
        if (customBackground != null) {
            // Статичный баннер не зависит от powerSaving: он и так не анимируется,
            // setAnimatedRunning для BitmapDrawable — no-op.
            GhostIslandMedia.setAnimatedRunning(customBackground, run);
        }
    }

    private int coverAdaptiveColor(int fallback) {
        if (!GhostIslandConfig.adaptiveMusicColor || event == null
                || event.group != GhostIslandEvent.GROUP_MUSIC || event.avatar == null) {
            return fallback;
        }
        Bitmap bitmap = event.avatar;
        if (bitmap.isRecycled()) return fallback;
        if (musicPaletteSource == bitmap) {
            return musicPaletteColor;
        }
        musicPaletteSource = bitmap;
        musicPaletteColor = extractDominantColor(bitmap);
        return musicPaletteColor;
    }

    private static int extractDominantColor(Bitmap bitmap) {
        try {
            int size = 16;
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, size, size, true);
            long r = 0, g = 0, b = 0;
            int count = 0;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int pixel = scaled.getPixel(x, y);
                    int alpha = Color.alpha(pixel);
                    if (alpha < 80) continue;
                    r += Color.red(pixel);
                    g += Color.green(pixel);
                    b += Color.blue(pixel);
                    count++;
                }
            }
            if (scaled != bitmap) scaled.recycle();
            if (count == 0) return 0xFFB6A5FF;
            int red = (int) (r / count);
            int green = (int) (g / count);
            int blue = (int) (b / count);
            // Поднимаем яркость, чтобы цвет читался на тёмной капсуле.
            float[] hsv = new float[3];
            Color.RGBToHSV(red, green, blue, hsv);
            hsv[1] = Math.max(0.35f, Math.min(0.85f, hsv[1]));
            hsv[2] = Math.max(0.72f, hsv[2]);
            return Color.HSVToColor(hsv);
        } catch (Throwable t) {
            return 0xFFB6A5FF;
        }
    }

    private void setSize(View view, int width, int height) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp == null) {
            return;
        }
        lp.width = width;
        lp.height = height;
        view.setLayoutParams(lp);
    }

    private int pickTextColor() {
        int background = GhostIslandConfig.fillColor | 0xFF000000;
        double luminance = (0.299 * Color.red(background) + 0.587 * Color.green(background)
                + 0.114 * Color.blue(background)) / 255d;
        return luminance > 0.62 ? 0xFF15161F : 0xFFF4F5FA;
    }

    private void applyExpandedHeight(boolean animate) {
        boolean hasActions = event != null && event.actions != null && !event.actions.isEmpty()
                && GhostIslandConfig.style != GhostIslandConfig.STYLE_MINIMAL;
        int target = expanded && hasActions ? AndroidUtilities.dp(Math.round(40
                * GhostIslandConfig.scalePercent / 100f
                * GhostIslandConfig.popupHeightPercent / 100f)) : 0;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) expandedSection.getLayoutParams();
        // A single tracked animator: rapid toggles restart from the current height instead of
        // two ValueAnimators fighting over the same LayoutParams.
        if (expandedAnimator != null) {
            expandedAnimator.cancel();
            expandedAnimator = null;
        }
        expandedSection.animate().cancel();
        if (animate && GhostIslandConfig.animationsEnabled() && lp.height != target) {
            final int from = lp.height;
            expandedSection.setVisibility(VISIBLE);
            expandedAnimator = ValueAnimator.ofInt(from, target);
            expandedAnimator.setDuration(Math.max(1, GhostIslandConfig.animDuration()));
            expandedAnimator.addUpdateListener(animation -> {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) expandedSection.getLayoutParams();
                params.height = (int) animation.getAnimatedValue();
                expandedSection.setLayoutParams(params);
            });
            expandedAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    expandedAnimator = null;
                    boolean show = expanded && event != null && event.actions != null
                            && !event.actions.isEmpty()
                            && GhostIslandConfig.style != GhostIslandConfig.STYLE_MINIMAL;
                    expandedSection.setVisibility(show ? VISIBLE : GONE);
                }
            });
            expandedAnimator.start();
        } else {
            lp.height = target;
            expandedSection.setLayoutParams(lp);
            expandedSection.setVisibility(hasActions && expanded ? VISIBLE : GONE);
        }
        updateExpandedPanels();
    }

    private void updateExpandedPanels() {
        GhostIslandEvent current = event;
        boolean hasSeek = expanded && current != null && current.onSeek != null
                && GhostIslandConfig.showProgress && current.progress != GhostIslandEvent.PROGRESS_NONE;
        seekLayout.setVisibility(hasSeek ? VISIBLE : GONE);
        seekTimeView.setText(current == null || current.detailText == null ? "" : current.detailText);
        seekTimeView.setTextColor(Theme.multAlpha(GhostIslandConfig.secondaryTextColor, 0.9f));
        boolean hasDetails = expanded && current != null && current.onSeek == null
                && !TextUtils.isEmpty(current.detailText);
        detailsView.setText(hasDetails ? current.detailText : "");
        detailsView.setTextColor(Theme.multAlpha(GhostIslandConfig.secondaryTextColor, 0.9f));
        detailsView.setVisibility(hasDetails ? VISIBLE : GONE);
    }

    private void syncActiveState() {
        boolean animateAudio = event == null || event.playing || event.audioLevel > 0.01f;
        equalizer.setActive(showing && animateAudio && equalizer.getVisibility() == VISIBLE);
        ringProgress.setActive(showing && ringProgress.getVisibility() == VISIBLE);
        lineProgress.setActive(showing && lineProgress.getVisibility() == VISIBLE);
    }

    // ======================================================= содержимое

    private void rebuildContent() {
        GhostIslandEvent current = event;
        if (current == null) {
            titleView.setText("");
            subtitleView.setText("");
            elapsedView.setText("");
            avatarSubject = null;
            avatarView.clearImage();
            bitmapIconView.setImageDrawable(null);
            for (GhostUI.GhostIconButton button : controlButtons) {
                button.setVisibility(GONE);
            }
            for (GhostUI.GhostButton button : actionButtons) {
                button.setVisibility(GONE);
            }
            controlsRow.setVisibility(GONE);
            expandedSection.setVisibility(GONE);
            return;
        }
        accent = resolveAccent(current);
        iconTint = GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_CUSTOM
                ? GhostIslandConfig.iconColor : accent;
        progressTint = GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_CUSTOM
                ? GhostIslandConfig.progressColor : accent;
        equalizerTint = GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_CUSTOM
                ? GhostIslandConfig.equalizerColor : accent;
        int adaptiveCover = coverAdaptiveColor(accent);
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_ADAPTIVE
                || GhostIslandConfig.adaptiveMusicColor) {
            if (current.group == GhostIslandEvent.GROUP_MUSIC && GhostIslandConfig.adaptiveMusicColor) {
                accent = adaptiveCover;
                iconTint = progressTint = equalizerTint = accent;
            }
        }
        iconView.setIcon(current.icon == null ? GhostIconView.Icon.GHOST : current.icon, showing);
        iconView.setIconColor(iconTint);
        equalizer.setAccentColor(equalizerTint);
        ringProgress.setAccentColor(progressTint);
        lineProgress.setAccentColor(progressTint);
        equalizer.setSimulated(current.group == GhostIslandEvent.GROUP_MUSIC
                && current.playing && !GhostIslandConfig.minimalMode);
        updateSeekAppearance();

        boolean metadataPrivate = GhostIslandConfig.maskSensitive && current.sensitive;
        boolean hideTrack = GhostIslandConfig.privacyHideTrack && current.group == GhostIslandEvent.GROUP_MUSIC;
        boolean hideFile = GhostIslandConfig.privacyHideFileName
                && (current.group == GhostIslandEvent.GROUP_DOWNLOAD
                || current.group == GhostIslandEvent.GROUP_UPLOAD
                || current.group == GhostIslandEvent.GROUP_UPDATE
                || current.group == GhostIslandEvent.GROUP_APK_DOWNLOAD);
        boolean hideName = GhostIslandConfig.privacyHideName
                && (current.group == GhostIslandEvent.GROUP_CALL || current.group == GhostIslandEvent.GROUP_RECORDING);
        boolean masked = metadataPrivate || hideTrack || hideFile || hideName;
        CharSequence fallback = GhostIslandEvent.groupName(current.group);
        if (GhostIslandConfig.minimalMode || (current.group == GhostIslandEvent.GROUP_MUSIC && !GhostIslandConfig.showTrackTitle)) {
            if (!masked && current.group == GhostIslandEvent.GROUP_MUSIC) {
                titleView.setText(TextUtils.isEmpty(fallback) ? "Музыка" : fallback);
                subtitleView.setText(TextUtils.isEmpty(current.subtitle) ? "" : current.subtitle);
            } else {
                titleView.setText(masked ? "Скрыто" : (TextUtils.isEmpty(current.title) ? fallback : current.title));
                subtitleView.setText(masked || TextUtils.isEmpty(current.subtitle) ? "" : current.subtitle);
            }
        } else {
            titleView.setText(masked ? "Скрыто" : (TextUtils.isEmpty(current.title) ? fallback : current.title));
            subtitleView.setText(masked || TextUtils.isEmpty(current.subtitle) ? "" : current.subtitle);
        }
        if (GhostIslandConfig.minimalMode) {
            subtitleView.setText("");
        }
        subtitleView.setTextColor(Theme.multAlpha(GhostIslandConfig.secondaryTextColor, 0.9f));
        elapsedView.setTextColor(Theme.multAlpha(GhostIslandConfig.secondaryTextColor, 0.9f));
        titleView.setTextColor(textColor);

        bindAvatar(current);
        bindControls(current);
        bindActions(current);
        refreshVisibility();
    }

    private void updateSeekAppearance() {
        int trackHeight = Math.max(2, AndroidUtilities.dp(3));
        android.graphics.drawable.GradientDrawable track = new android.graphics.drawable.GradientDrawable();
        track.setColor(Theme.multAlpha(GhostIslandConfig.secondaryTextColor, 0.18f));
        track.setCornerRadius(trackHeight / 2f);
        track.setSize(-1, trackHeight);
        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
        fill.setColor(progressTint);
        fill.setCornerRadius(trackHeight / 2f);
        fill.setSize(-1, trackHeight);
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[]{track, fill});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        musicSeekBar.setProgressDrawable(layers);
        android.graphics.drawable.GradientDrawable thumb = new android.graphics.drawable.GradientDrawable();
        thumb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        thumb.setColor(progressTint);
        int thumbSize = AndroidUtilities.dp(10);
        thumb.setSize(thumbSize, thumbSize);
        musicSeekBar.setThumb(thumb);
    }

    private void bindAvatar(GhostIslandEvent current) {
        if (GhostIslandConfig.privacyHideAvatar) {
            avatarSubject = null;
            avatarView.clearImage();
            bitmapIconView.setImageDrawable(null);
            return;
        }
        if (customIconBitmap != null && !customIconBitmap.isRecycled()) {
            avatarSubject = null;
            avatarView.clearImage();
            bitmapIconView.setImageBitmap(customIconBitmap);
            return;
        }
        TLObject subject = current.avatarEntity instanceof TLObject ? (TLObject) current.avatarEntity : null;
        if (subject != null) {
            bitmapIconView.setImageDrawable(null);
            if (subject == avatarSubject) {
                return;
            }
            avatarSubject = subject;
            if (avatarDrawable == null) {
                avatarDrawable = new AvatarDrawable();
            }
            avatarDrawable.setInfo(UserConfig.selectedAccount, subject);
            avatarView.setForUserOrChat(subject, avatarDrawable);
            return;
        }
        if (avatarSubject != null) {
            avatarSubject = null;
            avatarView.clearImage();
        }
        if (current.avatar != null && !current.avatar.isRecycled()) {
            bitmapIconView.setImageBitmap(current.avatar);
            if (showing && GhostIslandConfig.coverAnimation && GhostIslandConfig.animationsEnabled()) {
                bitmapIconView.animate().cancel();
                bitmapIconView.setAlpha(0f);
                bitmapIconView.animate().alpha(1f).setDuration(220).start();
            } else {
                bitmapIconView.setAlpha(1f);
            }
        } else if (bitmapIconView.getDrawable() != null) {
            bitmapIconView.setImageDrawable(null);
        }
    }

    private void bindControls(GhostIslandEvent current) {
        ArrayList<GhostIslandEvent.Action> controls = current.controls;
        int used = 0;
        if (controls != null && GhostIslandConfig.showControls) {
            for (int i = 0; i < controls.size() && used < MAX_CONTROLS; i++) {
                GhostIslandEvent.Action action = controls.get(i);
                if (action == null) {
                    continue;
                }
                GhostUI.GhostIconButton button = controlButtons[used++];
                button.setIcon(action.icon == null ? GhostIconView.Icon.PLAY : action.icon, showing);
                button.setColor(accent);
                button.setActive(action.selected);
                button.setContentDescription(action.label);
                button.setVisibility(VISIBLE);
            }
        }
        for (int i = used; i < MAX_CONTROLS; i++) {
            controlButtons[i].setVisibility(GONE);
        }
        controlsRow.setVisibility(used > 0 ? VISIBLE : GONE);
    }

    private void bindActions(GhostIslandEvent current) {
        ArrayList<GhostIslandEvent.Action> actions = current.actions;
        int used = 0;
        if (actions != null && GhostIslandConfig.showControls) {
            for (int i = 0; i < actions.size() && used < MAX_ACTIONS; i++) {
                GhostIslandEvent.Action action = actions.get(i);
                if (action == null) {
                    continue;
                }
                GhostUI.GhostButton button = actionButtons[used++];
                button.setText(TextUtils.isEmpty(action.label) ? "" : action.label);
                button.setColor(accent);
                button.setActive(action.selected);
                button.setVisibility(VISIBLE);
            }
        }
        for (int i = used; i < MAX_ACTIONS; i++) {
            actionButtons[i].setVisibility(GONE);
        }
        applyExpandedHeight(false);
    }

    private void applyProgress(@Nullable GhostIslandEvent current) {
        boolean wants = current != null && GhostIslandConfig.showProgress && current.hasProgress();
        if (!wants) {
            ringProgress.reset();
            lineProgress.reset();
            updateExpandedPanels();
            syncActiveState();
            return;
        }
        if (current.indeterminate || current.progress == GhostIslandEvent.PROGRESS_NONE) {
            ringProgress.setProgress(GhostProgressView.PROGRESS_NONE, false);
            lineProgress.setProgress(GhostProgressView.PROGRESS_NONE, false);
            ringProgress.setIndeterminate(true);
            lineProgress.setIndeterminate(true);
        } else {
            ringProgress.setIndeterminate(false);
            lineProgress.setIndeterminate(false);
            boolean smooth = showing && GhostIslandConfig.progressSmoothing;
            ringProgress.setProgress(current.progress, smooth);
            lineProgress.setProgress(current.progress, smooth);
        }
        if (current.onSeek != null && !seekDragging && current.progress >= 0f) {
            musicSeekBar.setProgress(Math.round(current.progress * 1000f));
        }
        updateExpandedPanels();
        syncActiveState();
    }

    private void applyElapsed(@Nullable GhostIslandEvent current) {
        String text = current == null || !GhostIslandConfig.showElapsed ? null : current.elapsedText;
        if (TextUtils.isEmpty(text)) {
            elapsedView.setVisibility(GONE);
            return;
        }
        if (!text.equals(elapsedView.getText())) {
            elapsedView.setText(text);
        }
        elapsedView.setVisibility(VISIBLE);
    }

    private void refreshVisibility() {
        boolean minimal = GhostIslandConfig.style == GhostIslandConfig.STYLE_MINIMAL;
        boolean hasText = event != null && !minimal;
        textColumn.setVisibility(hasText ? VISIBLE : GONE);
        subtitleView.setVisibility(hasText && !GhostIslandConfig.minimalMode && !TextUtils.isEmpty(subtitleView.getText()) ? VISIBLE : GONE);
        boolean privacyAvatar = GhostIslandConfig.privacyHideAvatar;
        boolean avatarShown = hasText && GhostIslandConfig.showAvatar && !privacyAvatar && avatarSubject != null;
        avatarView.setVisibility(avatarShown ? VISIBLE : GONE);
        boolean bitmapShown = hasText && GhostIslandConfig.showAvatar && !privacyAvatar && !avatarShown && bitmapIconView.getDrawable() != null;
        bitmapIconView.setVisibility(bitmapShown ? VISIBLE : GONE);
        iconView.setVisibility(hasText && GhostIslandConfig.showIcon && !avatarShown && !bitmapShown ? VISIBLE : GONE);
        iconSlot.setVisibility(hasText && (GhostIslandConfig.showIcon || GhostIslandConfig.showAvatar) ? VISIBLE : GONE);
        boolean progressShown = hasText && GhostIslandConfig.showProgress && event != null && event.hasProgress();
        ringProgress.setVisibility(progressShown ? VISIBLE : GONE);
        lineProgress.setVisibility(progressShown ? VISIBLE : GONE);
        boolean eqShown = hasText && GhostIslandConfig.showEqualizer && !GhostIslandConfig.minimalMode
                && event != null && event.showEqualizer;
        equalizer.setVisibility(eqShown ? VISIBLE : GONE);
        boolean controlsShown = hasText && GhostIslandConfig.showControls && event != null
                && event.controls != null && !event.controls.isEmpty();
        controlsRow.setVisibility(controlsShown ? VISIBLE : GONE);
        syncActiveState();
        setAudioLevel(pendingLevel);
    }

    private boolean isSameContent(@Nullable GhostIslandEvent a, @Nullable GhostIslandEvent b) {
        if (a == null || b == null) {
            return a == b;
        }
        return configRevision == GhostIslandConfig.getRevision() && a.sameContent(b);
    }

    private int resolveAccent(GhostIslandEvent current) {
        int eventColor = current.accentColor == 0
                ? GhostIslandEvent.defaultAccent(current.group) : current.accentColor;
        int customColor = GhostIslandConfig.getEventColor(current.group);
        if (eventColor == GhostIslandEvent.defaultAccent(current.group)) {
            eventColor = customColor;
        }
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_CUSTOM
                || GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_PURE_BLACK
                || GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_GLASS) {
            if (!GhostIslandConfig.adaptiveColors) {
                return GhostIslandConfig.accentColor | 0xFF000000;
            }
        }
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_ADAPTIVE
                || GhostIslandConfig.adaptiveColors
                || GhostIslandConfig.accentMode == GhostIslandConfig.ACCENT_CATEGORY) {
            return eventColor | 0xFF000000;
        }
        return GhostIslandConfig.accentColor | 0xFF000000;
    }

    // ======================================================= рисование стекла

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            if (glass == null) {
                glass = new ModGlassBackground(this);
            }
            glass.invalidate();
            updateAnimatedDrawableState();
            syncActiveState();
        } catch (Throwable t) {
            FileLog.e("GhostIsland attach error", t);
            glass = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelPendingLongPress();
        cancelPendingTap();
        equalizer.setActive(false);
        ringProgress.setActive(false);
        lineProgress.setActive(false);
        if (customBackground != null) {
            GhostIslandMedia.setAnimatedRunning(customBackground, false);
        }
        if (glass != null) {
            glass.release();
            glass = null;
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        // Анимированный баннер (GIF/WebP) сам по себе не инвалидирует view:
        // планируем следующий кадр, пока анимация запущена.
        if (customBackground instanceof android.graphics.drawable.Animatable
                && ((android.graphics.drawable.Animatable) customBackground).isRunning()) {
            postInvalidateOnAnimation();
        }
        if (!backgroundFailed) {
            try {
                drawIslandBackground(canvas);
            } catch (Throwable t) {
                backgroundFailed = true;
                FileLog.e("GhostIsland draw error", t);
            }
        }
        super.dispatchDraw(canvas);
    }

    private void drawIslandBackground(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        if (width <= 0f || height <= 0f) {
            return;
        }
        float radius = Math.min(cornerRadius, Math.min(width, height) / 2f);
        glassRect.set(0f, 0f, width, height);
        boolean glassStyle = GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_GLASS;
        boolean glassActive = glassStyle && ModConfig.isGlassActive() && glass != null;
        int fill = GhostIslandConfig.fillColor | 0xFF000000;
        float fillAlpha = Math.max(0.15f, GhostIslandConfig.fillPercent / 100f);
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_PURE_BLACK) {
            fill = Color.BLACK;
            fillAlpha = GhostIslandConfig.fillPercent / 100f;
        }
        if (customBackground != null) {
            // Свой баннер — базовый слой капсулы: стекло и заливка не рисуются поверх,
            // иначе картинка полностью перекрывается обоями/белой заливкой.
            drawCustomBackground(canvas, width, height, radius);
        } else if (glassActive) {
            // Fgram glass: blur wallpaper underneath, a light frost veil, then a deep-dark
            // tint so the capsule stays readable. (Passing fillPercent straight into the
            // white veil painted the island ~90% white — the old bug.)
            int frost = Math.max(4, Math.round(GhostIslandConfig.fillPercent * 0.12f));
            glass.draw(canvas, glassRect, radius, radius, 1f, this, column,
                    GhostIslandConfig.powerSaving() ? 0 : GhostIslandConfig.blurPercent, frost);
            fillPaint.setShader(null);
            fillPaint.setColor(Theme.multAlpha(fill, Math.min(0.94f, fillAlpha)));
            canvas.drawRoundRect(glassRect, radius, radius, fillPaint);
        } else {
            fillPaint.setShader(null);
            fillPaint.setColor(Theme.multAlpha(fill, fillAlpha));
            canvas.drawRoundRect(glassRect, radius, radius, fillPaint);
        }
        if (!glassActive) {
            if (customBackground == null && GhostIslandConfig.highlight) {
                drawSurfaceSheen(canvas, width, height, radius);
            }
            drawHairline(canvas, width, height, radius);
        }
    }

    /**
     * Мягкий блик сверху внутри скруглённого контура (раньше это был прямоугольник
     * во всю ширину, который вылезал за скруглённые углы капсулы).
     */
    private void drawSurfaceSheen(Canvas canvas, float width, float height, float radius) {
        int h = Math.round(height);
        if (sheenGradient == null || sheenHeight != h) {
            sheenGradient = new LinearGradient(0f, 0f, 0f, height,
                    new int[]{0x24FFFFFF, 0x0AFFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            sheenHeight = h;
        }
        sheenPaint.setShader(sheenGradient);
        clipPath.rewind();
        clipPath.addRoundRect(glassRect, radius, radius, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRect(0f, 0f, width, height, sheenPaint);
        canvas.restoreToCount(save);
        sheenPaint.setShader(null);
    }

    /** Тонкая 0.75dp обводка-стекло: чуть светлее поверхности, без неона. */
    private void drawHairline(Canvas canvas, float width, float height, float radius) {
        if (!GhostIslandConfig.border || GhostIslandConfig.borderWidthDp <= 0) {
            return;
        }
        float stroke = Math.max(1f, AndroidUtilities.dpf2(0.75f) * GhostIslandConfig.borderWidthDp);
        int alpha = Math.round(255f * GhostIslandConfig.borderAlpha / 100f);
        int base;
        if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_NEON) {
            base = accent;
            alpha = Math.max(alpha, 150);
        } else if (GhostIslandConfig.visualStyle == GhostIslandConfig.VISUAL_PURE_BLACK) {
            base = 0xFFFFFFFF;
            alpha = Math.max(16, alpha);
        } else {
            base = GhostIslandConfig.borderColor;
        }
        borderPaint.setColor(Theme.multAlpha(base, alpha / 255f));
        borderPaint.setStrokeWidth(stroke);
        float inset = stroke / 2f;
        glassRect.set(inset, inset, width - inset, height - inset);
        canvas.drawRoundRect(glassRect, Math.max(0f, radius - inset), Math.max(0f, radius - inset), borderPaint);
        glassRect.set(0f, 0f, width, height);
    }

    private void drawCustomBackground(Canvas canvas, float width, float height, float radius) {
        Drawable drawable = customBackground;
        if (drawable == null) return;
        int intrinsicW = Math.max(1, drawable.getIntrinsicWidth());
        int intrinsicH = Math.max(1, drawable.getIntrinsicHeight());
        float scale = Math.max(width / intrinsicW, height / intrinsicH)
                * Math.max(1f, GhostIslandConfig.backgroundScalePercent / 100f);
        float drawW = intrinsicW * scale;
        float drawH = intrinsicH * scale;
        float left = (width - drawW) * (GhostIslandConfig.backgroundFocusX / 100f);
        float top = (height - drawH) * (GhostIslandConfig.backgroundFocusY / 100f);
        int saved = canvas.save();
        if (backgroundPath == null) backgroundPath = new Path();
        backgroundPath.rewind();
        backgroundPath.addRoundRect(glassRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(backgroundPath);
        canvas.translate(left, top);
        drawable.setBounds(0, 0, Math.round(drawW), Math.round(drawH));
        drawable.setAlpha(Math.round(255f * GhostIslandConfig.backgroundAlphaPercent / 100f));
        drawable.draw(canvas);
        canvas.restoreToCount(saved);
        int dim = GhostIslandConfig.backgroundDimPercent;
        if (dim > 0) {
            fillPaint.setColor(0xFF000000);
            fillPaint.setAlpha(Math.round(255f * dim / 100f));
            canvas.drawRoundRect(glassRect, radius, radius, fillPaint);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (glass != null && (w != oldw || h != oldh)) {
            glass.invalidate();
        }
    }

    // ======================================================= жесты

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!showing) {
            return false;
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = lastY = ev.getY();
                dragging = false;
                longPressFired = false;
                cancelPendingTap();
                scheduleLongPress();
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                    dragging = true;
                    cancelPendingLongPress();
                    cancelPendingTap();
                    if (GhostIslandConfig.dragToMove && callback != null) {
                        callback.onIslandDragStart();
                    }
                }
                if (dragging && GhostIslandConfig.dragToMove && callback != null) {
                    float mdx = ev.getX() - lastX;
                    float mdy = ev.getY() - lastY;
                    lastX = ev.getX();
                    lastY = ev.getY();
                    callback.onIslandDragMove(mdx, mdy);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                cancelPendingLongPress();
                boolean wasDragging = dragging;
                dragging = false;
                if (wasDragging && GhostIslandConfig.dragToMove) {
                    if (callback != null) {
                        callback.onIslandDragEnd();
                    }
                    return true;
                }
                if (longPressFired) {
                    // Long press already handled this gesture — don't fire a tap on release.
                    longPressFired = false;
                    performClick();
                    return true;
                }
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.abs(dx) > touchSlop * 2 || Math.abs(dy) > touchSlop * 2) {
                    if (callback != null) {
                        callback.onIslandSwipe(Math.abs(dx) > Math.abs(dy)
                                ? (dx < 0 ? SWIPE_LEFT : SWIPE_RIGHT)
                                : (dy < 0 ? SWIPE_UP : SWIPE_DOWN));
                    }
                    return true;
                }
                performClick();
                long now = android.os.SystemClock.uptimeMillis();
                long timeout = ViewConfiguration.getDoubleTapTimeout();
                if (GhostIslandConfig.doubleTapAction != GhostIslandConfig.ACTION_NONE) {
                    if (now - lastTapUpTime < timeout) {
                        lastTapUpTime = 0L;
                        cancelPendingTap();
                        if (callback != null) {
                            callback.onIslandDoubleTap();
                        }
                    } else {
                        lastTapUpTime = now;
                        pendingTap = () -> {
                            pendingTap = null;
                            if (showing && callback != null) {
                                callback.onIslandTap();
                            }
                        };
                        postDelayed(pendingTap, timeout);
                    }
                } else {
                    if (callback != null) {
                        callback.onIslandTap();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                cancelPendingLongPress();
                cancelPendingTap();
                longPressFired = false;
                if (dragging && GhostIslandConfig.dragToMove && callback != null) {
                    callback.onIslandDragEnd();
                }
                dragging = false;
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    private void cancelPendingTap() {
        if (pendingTap != null) {
            removeCallbacks(pendingTap);
            pendingTap = null;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void scheduleLongPress() {
        cancelPendingLongPress();
        longPressPending = () -> {
            longPressPending = null;
            if (dragging || !showing) {
                return;
            }
            longPressFired = true;
            cancelPendingTap();
            if (GhostIslandConfig.haptics) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
            if (callback != null) {
                callback.onIslandLongPress();
            }
        };
        postDelayed(longPressPending, ViewConfiguration.getLongPressTimeout());
    }

    private void cancelPendingLongPress() {
        if (longPressPending != null) {
            removeCallbacks(longPressPending);
            longPressPending = null;
        }
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.Button.class.getName();
    }

    @Override
    public boolean dispatchHoverEvent(MotionEvent event) {
        return showing && super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return showing && super.dispatchGenericMotionEvent(event);
    }

    // ======================================================= кнопки

    private void fireControl(int index) {
        GhostIslandEvent current = event;
        if (current == null || current.controls == null || index >= current.controls.size()) {
            return;
        }
        fire(current.controls.get(index));
    }

    private void fireActionButton(int index) {
        GhostIslandEvent current = event;
        if (current == null || current.actions == null || index >= current.actions.size()) {
            return;
        }
        fire(current.actions.get(index));
    }

    private void fire(@Nullable GhostIslandEvent.Action action) {
        if (action == null) {
            return;
        }
        if (GhostIslandConfig.haptics) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        }
        if (callback != null) {
            callback.onIslandAction(action);
        }
    }
}
