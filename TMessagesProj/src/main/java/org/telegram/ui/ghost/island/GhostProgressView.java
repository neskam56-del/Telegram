package org.telegram.ui.ghost.island;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

import org.telegram.ui.ghost.design.GhostUI;

/**
 * Прогресс Ghost Island в двух формах: тонкая линия снизу капсулы и кольцо вокруг иконки.
 * Значение применяется без пересоздания объектов; неопределённый режим рисует
 * бегущий сегмент одним переиспользуемым animator и останавливается на detach.
 */
public class GhostProgressView extends View {

    public static final int MODE_LINE = 0;
    public static final int MODE_RING = 1;

    public static final float PROGRESS_NONE = GhostIslandEvent.PROGRESS_NONE;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();

    private int mode = MODE_LINE;
    private float progress;
    private float animatedProgress;
    private boolean indeterminate;
    private boolean active;
    private int accentColor = GhostUI.ACCENT;
    private int trackColor = 0x22FFFFFF;
    private float thicknessDp = 3f;
    private float cornerRadius = 0f;

    @Nullable
    private ValueAnimator sweepAnimator;
    @Nullable
    private ValueAnimator progressAnimator;
    private float sweepPhase;

    public GhostProgressView(Context context) {
        super(context);
        trackPaint.setStyle(Paint.Style.FILL);
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        applyThickness(context);
    }

    public void setMode(int mode) {
        if (this.mode == mode) {
            return;
        }
        this.mode = mode;
        progressPaint.setStyle(mode == MODE_RING ? Paint.Style.STROKE : Paint.Style.FILL);
        applyThickness(getContext());
        invalidate();
    }

    public int getMode() {
        return mode;
    }

    public void setThicknessDp(float thicknessDp) {
        if (Math.abs(this.thicknessDp - thicknessDp) < 0.01f) {
            return;
        }
        this.thicknessDp = thicknessDp;
        applyThickness(getContext());
        invalidate();
    }

    public void setCornerRadius(float radiusPx) {
        if (Math.abs(cornerRadius - radiusPx) < 0.01f) {
            return;
        }
        cornerRadius = radiusPx;
        invalidate();
    }

    private void applyThickness(Context context) {
        if (context == null) {
            return;
        }
        float px = Math.max(1f, GhostUI.dp(context, thicknessDp));
        progressPaint.setStrokeWidth(mode == MODE_RING ? px : 0f);
    }

    public void setColors(int accent, int track) {
        if (accentColor == accent && trackColor == track) {
            return;
        }
        accentColor = accent;
        trackColor = track;
        invalidate();
    }

    public void setAccentColor(int accent) {
        setColors(accent, trackColor);
    }

    /** @param progress 0..1, либо {@link #PROGRESS_NONE}, чтобы сбросить вхолостую. */
    public void setProgress(float progress, boolean animated) {
        float value = Math.max(PROGRESS_NONE, Math.min(1f, progress));
        if (value != PROGRESS_NONE && Float.compare(this.progress, value) == 0) {
            return;
        }
        this.progress = value;
        this.indeterminate = false;
        stopSweep();
        if (animated && GhostIslandConfig.animationsEnabled()) {
            animateTo(value);
        } else {
            cancelProgressAnimator();
            animatedProgress = value == PROGRESS_NONE ? 0f : value;
            invalidate();
        }
        updateActive();
    }

    public void setIndeterminate(boolean indeterminate) {
        if (this.indeterminate == indeterminate) {
            return;
        }
        this.indeterminate = indeterminate;
        if (indeterminate) {
            this.progress = PROGRESS_NONE;
            cancelProgressAnimator();
            ensureSweep();
        } else {
            stopSweep();
        }
        updateActive();
        invalidate();
    }

    public void reset() {
        progress = PROGRESS_NONE;
        indeterminate = false;
        cancelProgressAnimator();
        stopSweep();
        animatedProgress = 0f;
        updateActive();
        invalidate();
    }

    public void setActive(boolean active) {
        if (this.active == active) {
            return;
        }
        this.active = active;
        if (!active) {
            cancelProgressAnimator();
            stopSweep();
        } else {
            if (indeterminate) {
                ensureSweep();
            }
            invalidate();
        }
    }

    private void updateActive() {
        boolean visible = progress != PROGRESS_NONE || indeterminate;
        if (visible != active) {
            setActive(visible);
        }
    }

    private void animateTo(float target) {
        float to = target == PROGRESS_NONE ? 0f : target;
        if (progressAnimator != null) {
            progressAnimator.cancel();
            progressAnimator = null;
        }
        if (Math.abs(animatedProgress - to) < 0.005f) {
            animatedProgress = to;
            invalidate();
            return;
        }
        progressAnimator = ValueAnimator.ofFloat(animatedProgress, to);
        progressAnimator.setDuration(Math.min(420L, Math.max(120L, GhostIslandConfig.animDuration())));
        progressAnimator.addUpdateListener(animation -> {
            animatedProgress = (float) animation.getAnimatedValue();
            invalidate();
        });
        progressAnimator.start();
    }

    private void cancelProgressAnimator() {
        if (progressAnimator != null) {
            progressAnimator.cancel();
            progressAnimator = null;
        }
    }

    private void ensureSweep() {
        if (!GhostIslandConfig.animationsEnabled()) {
            // Без анимаций неопределённый режим — статическая половина диапазона.
            sweepPhase = 0f;
            animatedProgress = 0.5f;
            invalidate();
            return;
        }
        if (sweepAnimator != null) {
            return;
        }
        sweepAnimator = ValueAnimator.ofFloat(0f, 1f);
        sweepAnimator.setDuration(1200L);
        sweepAnimator.setRepeatCount(ValueAnimator.INFINITE);
        sweepAnimator.setInterpolator(new LinearInterpolator());
        sweepAnimator.addUpdateListener(animation -> {
            sweepPhase = (float) animation.getAnimatedValue();
            invalidate();
        });
        sweepAnimator.start();
    }

    private void stopSweep() {
        if (sweepAnimator != null) {
            sweepAnimator.cancel();
            sweepAnimator = null;
        }
        sweepPhase = 0f;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (active && indeterminate) {
            ensureSweep();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelProgressAnimator();
        stopSweep();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!active) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float value;
        if (indeterminate) {
            value = sweepPhase;
        } else {
            value = animatedProgress;
        }
        if (value <= 0f && !indeterminate) {
            return;
        }
        if (mode == MODE_RING) {
            drawRing(canvas, width, height, value);
        } else {
            drawLine(canvas, width, height, value);
        }
    }

    private void drawLine(Canvas canvas, int width, int height, float value) {
        float radius = Math.min(cornerRadius, height / 2f);
        bounds.set(0f, 0f, width, height);
        trackPaint.setColor(trackColor);
        canvas.drawRoundRect(bounds, radius, radius, trackPaint);
        float filled;
        float start;
        if (indeterminate) {
            float span = width * 0.35f;
            start = -span + (width + span) * value;
            filled = span;
        } else {
            start = 0f;
            filled = width * value;
        }
        if (filled <= 0f) {
            return;
        }
        float left = Math.max(0f, start);
        float right = Math.min(width, start + filled);
        if (right <= left) {
            return;
        }
        progressPaint.setColor(accentColor);
        bounds.set(left, 0f, right, height);
        canvas.drawRoundRect(bounds, radius, radius, progressPaint);
    }

    private void drawRing(Canvas canvas, int width, int height, float value) {
        float stroke = progressPaint.getStrokeWidth();
        float size = Math.min(width, height);
        float cx = width / 2f;
        float cy = height / 2f;
        float radius = (size - stroke) / 2f;
        if (radius <= 0f) {
            return;
        }
        bounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        progressPaint.setColor(trackColor);
        canvas.drawArc(bounds, 0f, 360f, false, progressPaint);
        progressPaint.setColor(accentColor);
        if (indeterminate) {
            float start = -90f + value * 360f;
            canvas.drawArc(bounds, start, 110f, false, progressPaint);
        } else {
            canvas.drawArc(bounds, -90f, 360f * value, false, progressPaint);
        }
    }

    public void release() {
        cancelProgressAnimator();
        stopSweep();
        active = false;
    }
}
