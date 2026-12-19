package org.telegram.ui.ghost.design;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Checkable;

/** Custom Ghostgram switch: 46x27dp, lavender when checked, 220ms animation. */
public class GhostSwitch extends View implements Checkable {

    public interface OnChangedListener {
        void onChanged(boolean checked);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private final ArgbEvaluator colorEvaluator = new ArgbEvaluator();
    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private OnChangedListener listener;

    public GhostSwitch(Context context, boolean initialValue) {
        super(context);
        checked = initialValue;
        progress = checked ? 1f : 0f;
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> toggle());
    }

    public void setOnChangedListener(OnChangedListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean isChecked() {
        return checked;
    }

    @Override
    public void setChecked(boolean value) {
        setChecked(value, false, false);
    }

    public void setChecked(boolean value, boolean animated, boolean notify) {
        if (checked == value) {
            if (!animated) {
                progress = value ? 1f : 0f;
            }
            invalidate();
            return;
        }
        checked = value;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        float target = checked ? 1f : 0f;
        if (animated && GhostUI.animationsEnabled()) {
            animator = ValueAnimator.ofFloat(progress, target);
            animator.setDuration(220);
            animator.setInterpolator(new AccelerateDecelerateInterpolator());
            animator.addUpdateListener(animation -> {
                progress = (float) animation.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            progress = target;
            invalidate();
        }
        if (notify && listener != null) {
            listener.onChanged(checked);
        }
    }

    @Override
    public void toggle() {
        setChecked(!checked, true, true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = GhostUI.dp(getContext(), 48);
        int height = GhostUI.dp(getContext(), 48);
        setMeasuredDimension(
                resolveSize(width, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec)
        );
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Context context = getContext();
        float width = GhostUI.dp(context, 46);
        float height = GhostUI.dp(context, 27);
        float left = (getWidth() - width) / 2f;
        float top = (getHeight() - height) / 2f;
        track.set(left, top, left + width, top + height);

        int color = (Integer) colorEvaluator.evaluate(progress, GhostUI.SWITCH_OFF, GhostUI.ACCENT);
        paint.setColor(color);
        canvas.drawRoundRect(track, height / 2f, height / 2f, paint);

        float radius = GhostUI.dp(context, 10.5f);
        float start = left + height / 2f;
        float end = left + width - height / 2f;
        float position = start + (end - start) * progress;
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
            position = end - (end - start) * progress;
        }
        float centerY = top + height / 2f;
        paint.setColor(0x22000000);
        canvas.drawCircle(position, centerY + GhostUI.dp(context, 1), radius, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(position, centerY, radius, paint);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        progress = checked ? 1f : 0f;
        super.onDetachedFromWindow();
    }
}
