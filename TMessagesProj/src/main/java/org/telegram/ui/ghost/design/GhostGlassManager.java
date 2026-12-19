package org.telegram.ui.ghost.design;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import org.telegram.ghostgram.ModConfig;
import org.telegram.ghostgram.ui.ModGlassBackground;

/** Shared Liquid Glass renderer: one cached blurred wallpaper for all cards on a screen. */
public final class GhostGlassManager implements GhostComponents.GlassRenderer {

    private final View root;
    private final ModGlassBackground background;
    private final Paint flatFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flatBorder = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GhostGlassManager(View root) {
        this.root = root;
        this.background = new ModGlassBackground(root);
        flatFill.setStyle(Paint.Style.FILL);
        flatBorder.setStyle(Paint.Style.STROKE);
        flatBorder.setStrokeWidth(Math.max(1f, GhostUI.dp(root.getContext(), 0.7f)));
    }

    @Override
    public void draw(Canvas canvas, View target, RectF bounds, float radiusDp, float alpha) {
        float radiusPx = GhostUI.dp(target.getContext(), radiusDp);
        if (ModConfig.isGlassActive()) {
            background.draw(canvas, bounds, radiusPx, radiusPx, alpha, root, target);
        } else {
            flatFill.setColor(GhostUI.SURFACE);
            flatFill.setAlpha(Math.round(235 * alpha));
            canvas.drawRoundRect(bounds, radiusPx, radiusPx, flatFill);
            flatBorder.setColor(GhostUI.GLASS_BORDER);
            flatBorder.setAlpha(Math.round(255 * alpha));
            float inset = flatBorder.getStrokeWidth() / 2f;
            RectF borderRect = new RectF(bounds);
            borderRect.inset(inset, inset);
            canvas.drawRoundRect(borderRect, radiusPx, radiusPx, flatBorder);
        }
    }

    public void invalidate() {
        background.invalidate();
        root.invalidate();
    }

    public void release() {
        background.release();
    }
}
