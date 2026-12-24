package org.telegram.ui.ghost;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.FileLog;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

/**
 * Fgram launch reveal: the ghost assembles out of particles, charges, bursts into a
 * hole over the deep-dark backdrop and flies into the corner. Shown once per cold
 * start (full variant at most once a day, the short one afterwards).
 *
 * The old code kept translating rows with an OvershootInterpolator and never reset
 * them; this version uses a decelerating fly-in with an explicit property reset.
 */
public class GhostLaunchView extends View {

    public static final String PREFS = "ghost_launch";
    public static final String KEY_ENABLED = "enabled";

    private static final int END = 3200, SHORT_START = 1150, COUNT = 700;
    private static boolean shown;

    public static boolean isEnabled(Context context) {
        if (context == null) {
            return false;
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ENABLED, true);
    }

    public static void showOnce(Activity a, Runnable onReveal) {
        if (shown || a == null || a.isFinishing()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 17 && a.isDestroyed()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        if (!isEnabled(a)) {
            return;
        }
        shown = true;
        try {
            SharedPreferences prefs = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
            boolean full = !today.equals(prefs.getString("last_full", ""));
            if (full) {
                prefs.edit().putString("last_full", today).apply();
            }
            a.addContentView(new GhostLaunchView(a, full, onReveal),
                    new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            FileLog.e("GhostLaunch addContentView error", t);
        }
    }

    /**
     * Chat rows glide in from a slight offset. Only rows already laid out are touched;
     * every property is reset after the run so recycling can never leave a row shifted
     * or transparent.
     */
    public static void flyIn(ViewGroup list) {
        if (list == null || !list.isAttachedToWindow() || list.getWidth() <= 0
                || list.getChildCount() == 0) {
            return;
        }
        if (list instanceof RecyclerView) {
            // Never fight a fling or an item-animator pass in progress.
            RecyclerView rv = (RecyclerView) list;
            if (rv.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
                return;
            }
            RecyclerView.ItemAnimator animator = rv.getItemAnimator();
            if (animator != null && animator.isRunning()) {
                return;
            }
        }
        final int count = Math.min(list.getChildCount(), 12);
        final int duration = 360;
        final int stagger = 28;
        final View[] rows = new View[count];
        for (int i = 0; i < count; i++) {
            View row = list.getChildAt(i);
            if (row == null) {
                continue;
            }
            rows[i] = row;
            row.animate().cancel();
            float side = i % 2 == 0 ? -1f : 1f;
            row.setTranslationX(side * list.getWidth() * 0.06f);
            row.setTranslationY(list.getHeight() * 0.05f);
            row.setScaleX(0.97f);
            row.setScaleY(0.97f);
            row.setAlpha(0f);
            row.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setStartDelay(60L + i * stagger)
                    .setDuration(duration)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }
        final long total = 60L + (long) stagger * count + duration + 80L;
        list.postDelayed(() -> {
            for (View row : rows) {
                if (row == null) {
                    continue;
                }
                row.animate().cancel();
                row.setTranslationX(0f);
                row.setTranslationY(0f);
                row.setScaleX(1f);
                row.setScaleY(1f);
                row.setAlpha(1f);
            }
        }, total);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ghost = new Path(), back = new Path();
    private final float[][] dots = new float[COUNT][6];
    private final float[][] stars = new float[90][3];
    private final boolean full;
    @Nullable
    private final Runnable onReveal;
    @Nullable
    private ValueAnimator animator;
    private float t;
    private boolean boomed;

    private GhostLaunchView(Context c, boolean full, @Nullable Runnable onReveal) {
        super(c);
        this.full = full;
        this.onReveal = onReveal;

        ghost.moveTo(-60, 66);
        ghost.lineTo(-60, -6);
        ghost.cubicTo(-60, -86, 60, -86, 60, -6);
        ghost.lineTo(60, 66);
        ghost.quadTo(40, 42, 20, 66);
        ghost.quadTo(0, 42, -20, 66);
        ghost.quadTo(-40, 42, -60, 66);
        ghost.close();

        body.setShader(new LinearGradient(0, -70, 0, 66, 0xFFFFFFFF, 0xFF8D74FF, Shader.TileMode.CLAMP));
        glow.setShader(new RadialGradient(0, 0, 1, 0x998C6EFF, 0x008C6EFF, Shader.TileMode.CLAMP));

        Region region = new Region();
        region.setPath(ghost, new Region(-60, -86, 60, 66));
        Random r = new Random();
        for (int i = 0; i < COUNT; ) {
            int x = r.nextInt(121) - 60, y = r.nextInt(135) - 68;
            if (!region.contains(x, y)) continue;
            dots[i++] = new float[]{x, y, r.nextFloat() * 6.283f,
                    250 + r.nextFloat() * 300, r.nextFloat() * 350, 1 + r.nextFloat() * 2};
        }
        for (float[] s : stars) {
            s[0] = r.nextFloat() * 6.283f;
            s[1] = 100 + r.nextFloat() * 500;
            s[2] = 1 + r.nextFloat() * 3;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator != null) {
            return;
        }
        animator = ValueAnimator.ofFloat(full ? 0 : SHORT_START, END);
        animator.setDuration(full ? END : 1000);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(v -> {
            t = (float) v.getAnimatedValue();
            if (!boomed && t >= 1500) {
                boomed = true;
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                } catch (Throwable ignore) {
                }
                if (onReveal != null) {
                    try {
                        onReveal.run();
                    } catch (Throwable e) {
                        FileLog.e("GhostLaunch onReveal error", e);
                    }
                }
            }
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                post(() -> {
                    ViewParent parent = getParent();
                    if (parent instanceof ViewGroup) {
                        ((ViewGroup) parent).removeView(GhostLaunchView.this);
                    }
                });
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN && animator != null) {
            animator.end();
            return true;
        }
        // Swallow the rest of the gesture while the overlay is on screen.
        return true;
    }

    private float seg(float a, float b) {
        return Math.max(0, Math.min(1, (t - a) / (b - a)));
    }

    private static float out(float v) {
        return 1 - (1 - v) * (1 - v) * (1 - v);
    }

    @Override
    protected void onDraw(Canvas c) {
        float k = getWidth() / 360f;
        if (k <= 0) return;
        float h = getHeight() / k, cx = 180, cy = h * .45f;
        float charge = seg(1000, 1500), boom = seg(1500, 2300);
        float fly = seg(1550, 2700), land = seg(2700, 3200);
        c.save();
        c.scale(k, k);
        if (t > 1500 && t < 1850) {
            float a = (1 - seg(1500, 1850)) * 14;
            c.translate((float) (Math.random() - .5) * a, (float) (Math.random() - .5) * a);
        }

        // фон с расширяющейся дырой
        float radius = out(seg(1500, 2100)) * (float) Math.hypot(cx, h);
        back.rewind();
        back.setFillType(Path.FillType.EVEN_ODD);
        back.addRect(-40, -40, 400, h + 40, Path.Direction.CW);
        if (radius > 0) back.addCircle(cx, cy, radius, Path.Direction.CW);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF07070B);
        c.drawPath(back, p);

        if (boom < 1) {
            c.save();
            c.translate(cx, cy);
            c.scale(130 + charge * 200, 130 + charge * 200);
            glow.setAlpha((int) (255 * (.3f + charge * .7f) * (1 - boom)));
            c.drawCircle(0, 0, 1, glow);
            c.restore();
        }

        // сборка из частиц
        if (t < 1150) {
            p.setColor(0xFFB6A5FF);
            for (float[] d : dots) {
                float q = out(seg(d[4], d[4] + 650));
                float a = d[2] + (1 - q) * 4, dist = d[3] * (1 - q);
                float x = cx + d[0] * q + (float) Math.cos(a) * dist;
                float y = cy + d[1] * q + (float) Math.sin(a) * dist;
                p.setAlpha((int) (255 * q * (1 - seg(900, 1150))));
                c.drawRect(x, y, x + d[5], y + d[5], p);
            }
        }

        // ударные волны
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float q = seg(1500 + i * 120, 2200 + i * 120);
            if (q <= 0 || q >= 1) continue;
            p.setColor(0xFFC8B9FF);
            p.setAlpha((int) (255 * (1 - q)));
            p.setStrokeWidth(14 * (1 - q) + 1);
            c.drawCircle(cx, cy, out(q) * 480, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (boom > 0 && boom < 1) {
            p.setColor(0xFFD5CCFF);
            p.setAlpha((int) (255 * (1 - boom)));
            for (float[] s : stars) {
                float dist = s[1] * out(boom);
                float x = cx + (float) Math.cos(s[0]) * dist;
                float y = cy + (float) Math.sin(s[0]) * dist + boom * boom * 120;
                c.drawRect(x, y, x + s[2], y + s[2], p);
            }
        }

        float tx = 300, ty = h - 44;
        if (fly <= 0) {
            if (t > 850) {
                float j = charge * charge * 6;
                float blink = 1 - (float) Math.sin(seg(1150, 1300) * Math.PI) * .9f;
                drawGhost(c, cx + (float) (Math.random() - .5) * j, cy + (float) (Math.random() - .5) * j,
                        1 + charge * .25f, 0, full ? seg(850, 1100) : 1, blink);
            }
        } else {
            float fade = 1 - seg(3000, 3200);
            for (int i = 10; i >= 0; i--) {
                if (i > 0 && fly >= 1) continue;
                float q = Math.max(0, Math.min(1, fly - i * .022f));
                float u = q * q * (3 - 2 * q), a = 1 - u;
                float x = a * a * a * cx + 3 * a * a * u * 500 + 3 * a * u * u * -220 + u * u * u * tx;
                float y = a * a * a * cy + 3 * a * a * u * -80 + 3 * a * u * u * 20 + u * u * u * ty;
                float s = (1.25f - u) * (1 + (float) Math.sin(land * Math.PI) * .5f);
                float alpha = i == 0 ? fade : .14f * (1 - i / 11f);
                drawGhost(c, x, y, s, (float) Math.sin(u * 2 * Math.PI) * 29, alpha, 1);
            }
        }

        if (land > 0 && land < 1) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            p.setColor(0xFFB6A5FF);
            p.setAlpha((int) (255 * (1 - land)));
            c.drawCircle(tx, ty, 15 + land * 55, p);
            p.setStyle(Paint.Style.FILL);
        }

        // вспышка
        float flash = seg(1480, 1520) * (1 - seg(1520, 1800));
        if (flash > 0 && full) {
            p.setColor(0xFFE6DEFF);
            p.setAlpha((int) (180 * flash));
            c.drawRect(-40, -40, 400, h + 40, p);
        }
        c.restore();
    }

    private void drawGhost(Canvas c, float x, float y, float s, float degrees, float alpha, float blink) {
        c.save();
        c.translate(x, y);
        c.rotate(degrees);
        c.scale(s, s);
        body.setAlpha((int) (255 * alpha));
        c.drawPath(ghost, body);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF101116);
        p.setAlpha((int) (255 * alpha));
        c.drawOval(-29, -10 - 13 * blink, -13, -10 + 13 * blink, p);
        c.drawOval(13, -10 - 13 * blink, 29, -10 + 13 * blink, p);
        c.restore();
    }
}
