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
 * Аудиовизуализация Ghost Island. Для записи/звонка использует реальный уровень
 * микрофона, для музыки — мягкую волну. Перерисовывается только пока виджет
 * активен и прикреплён к окну; один переиспользуемый animator, снимается на detach.
 */
public class GhostEqualizerView extends View {

    private static final int MAX_BARS = 24;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] targets = new float[MAX_BARS];
    private final float[] levels = new float[MAX_BARS];
    private final RectF bounds = new RectF();

    private int accentColor = GhostUI.ACCENT;
    private boolean active;
    private boolean simulated;
    private float simulationPhase;
    private long lastFrameNs;
    private long lastPulseFrameMs;
    private int bars = 5;
    private float speed = 1f;
    private float heightScale = 1f;

    @Nullable
    private ValueAnimator pulseAnimator;

    public GhostEqualizerView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setWillNotDraw(false);
        syncConfig();
    }

    private void syncConfig() {
        bars = Math.max(3, Math.min(MAX_BARS, GhostIslandConfig.equalizerBars));
        speed = Math.max(0.25f, Math.min(3f, GhostIslandConfig.equalizerSpeedPercent / 100f));
        heightScale = Math.max(0.5f, Math.min(1.5f, GhostIslandConfig.equalizerHeightPercent / 100f));
    }

    /** Уровень 0..1 из реального источника. */
    public void setLevel(float level) {
        syncConfig();
        float value = Math.max(0f, Math.min(1f, level));
        for (int i = 0; i < bars; i++) {
            float center = (bars - 1) / 2f;
            float weight = 1f - Math.abs(i - center) / (float) Math.max(1, bars);
            targets[i] = value * (0.55f + 0.45f * weight);
        }
        simulated = false;
        invalidateIfNeeded();
    }

    /** Мягкая синтетическая волна, когда реальный уровень недоступен (музыка). */
    public void setSimulated(boolean simulated) {
        if (this.simulated == simulated) {
            return;
        }
        this.simulated = simulated;
        invalidateIfNeeded();
    }

    public void setAccentColor(int color) {
        if (accentColor == color) {
            return;
        }
        accentColor = color;
        invalidate();
    }

    /** Активен только когда остров виден. */
    public void setActive(boolean active) {
        if (this.active == active) {
            return;
        }
        this.active = active;
        if (!active) {
            cancelAnimator();
            for (int i = 0; i < MAX_BARS; i++) {
                levels[i] = 0f;
                targets[i] = 0f;
            }
        }
        invalidateIfNeeded();
    }

    public boolean isActive() {
        return active;
    }

    private void invalidateIfNeeded() {
        if (!active || !isAttachedToWindow() || getVisibility() != VISIBLE) {
            return;
        }
        if (simulated) {
            ensureAnimator();
        } else {
            cancelAnimator();
            invalidate();
        }
    }

    private void ensureAnimator() {
        syncConfig();
        if (!GhostIslandConfig.animationsEnabled()) {
            for (int i = 0; i < bars; i++) {
                float center = (bars - 1) / 2f;
                targets[i] = 0.35f + 0.25f * (1f - Math.abs(i - center) / (float) Math.max(1, bars));
                levels[i] = targets[i];
            }
            cancelAnimator();
            invalidate();
            return;
        }
        if (pulseAnimator != null) {
            return;
        }
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        pulseAnimator.setDuration(Math.max(400L, Math.round(1400L / speed)));
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setInterpolator(new LinearInterpolator());
        pulseAnimator.addUpdateListener(animation -> {
            long now = android.os.SystemClock.uptimeMillis();
            if (GhostIslandConfig.powerSaving() && now - lastPulseFrameMs < 66L) {
                return;
            }
            lastPulseFrameMs = now;
            float phase = (float) animation.getAnimatedValue();
            simulationPhase = phase * (float) (Math.PI * 2d);
            stepLevels(1f / 30f);
            invalidate();
        });
        pulseAnimator.start();
    }

    private void cancelAnimator() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
    }

    private void stepLevels(float dtSeconds) {
        for (int i = 0; i < bars; i++) {
            float target = targets[i];
            if (simulated) {
                float amp = 0.32f + 0.28f * (float) Math.sin(simulationPhase + i * 0.9f);
                amp += 0.12f * (float) Math.sin(simulationPhase * 1.7f + i * 1.3f);
                target = Math.max(0.08f, Math.min(1f, amp));
            }
            float current = levels[i];
            float next;
            if (target > current) {
                next = current + (target - current) * Math.min(1f, dtSeconds * 18f);
            } else {
                next = current + (target - current) * Math.min(1f, dtSeconds * 6f);
            }
            levels[i] = next;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameNs = 0L;
        invalidateIfNeeded();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelAnimator();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!active) {
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrameNs == 0L ? 1f / 60f : Math.min(0.1f, (now - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = now;
        if (!simulated) {
            stepLevels(dt);
        }

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int count = Math.max(3, Math.min(MAX_BARS, bars));
        float gap = Math.max(1.2f, GhostUI.dp(getContext(), count > 10 ? 1.2f : 2f));
        float barWidth = (width - gap * (count - 1)) / count;
        if (barWidth <= 0f) {
            return;
        }
        float radius = barWidth / 2f;
        paint.setColor(accentColor);
        float usableHeight = height * heightScale;
        for (int i = 0; i < count; i++) {
            float min = usableHeight * 0.22f;
            float barHeight = Math.max(min, usableHeight * Math.max(0.05f, Math.min(1f, levels[i])));
            float left = i * (barWidth + gap);
            bounds.set(left, (height - barHeight) / 2f, left + barWidth, (height + barHeight) / 2f);
            canvas.drawRoundRect(bounds, radius, radius, paint);
        }
        if (!simulated) {
            float peak = 0f;
            for (int i = 0; i < count; i++) {
                peak = Math.max(peak, levels[i]);
            }
            if (peak > 0.01f) {
                invalidate();
            }
        }
    }

    public void release() {
        cancelAnimator();
        active = false;
    }
}
