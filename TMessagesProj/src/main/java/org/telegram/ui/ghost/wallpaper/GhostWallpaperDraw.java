package org.telegram.ui.ghost.wallpaper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import androidx.annotation.Nullable;

/**
 * Отрисовка своих обоев Ghostgram для нижней панели (Dock): картинка рисуется
 * нижним слоем внутри панели, поверх неё уже ложится стекло. Без сенсора —
 * статичный фон, чтобы не мешать прокрутке.
 */
public final class GhostWallpaperDraw {

    private final GhostWallpaperConfig config;
    private final String target;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private Bitmap bitmap;
    private boolean loadRequested;
    private int loadedRevision = -1;
    private Runnable repaint;

    public GhostWallpaperDraw(Context context, String target) {
        this.config = new GhostWallpaperConfig(context.getApplicationContext());
        this.target = target;
    }

    /** Куда сообщить о необходимости перерисовать (например, tabsViewWrapper::invalidate). */
    public void setRepaint(Runnable repaint) {
        this.repaint = repaint;
    }

    public boolean isEnabled() {
        return config.wallpaperEnabled(target) && GhostWallpaperStore.hasImage(target, false);
    }

    /** Обновить картинку, если настройки/файл изменились. Вызывать перед отрисовкой. */
    public void ensure() {
        int rev = config.revision(target);
        Bitmap cached = GhostWallpaperStore.getCached(config, target, false);
        if (cached != null) {
            bitmap = cached;
            loadedRevision = rev;
            return;
        }
        if (!isEnabled()) {
            bitmap = null;
            loadedRevision = rev;
            return;
        }
        if (loadRequested && loadedRevision == rev) {
            return;
        }
        loadRequested = true;
        final int requested = rev;
        GhostWallpaperStore.load(config, target, false, () -> {
            loadedRevision = requested;
            bitmap = GhostWallpaperStore.getCached(config, target, false);
            if (repaint != null) {
                repaint.run();
            }
        });
    }

    public void draw(Canvas canvas, RectF bounds) {
        if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) {
            return;
        }
        ensure();
        if (bitmap == null || bitmap.isRecycled()) {
            return;
        }
        drawCover(canvas, bitmap, bounds);
        int dim = config.dim(target);
        if (dim > 0) {
            dimPaint.setColor(0xFF000000);
            dimPaint.setAlpha(Math.round(255f * dim / 100f));
            canvas.drawRect(bounds, dimPaint);
        }
    }

    private void drawCover(Canvas canvas, @Nullable Bitmap bmp, RectF bounds) {
        if (bmp == null) {
            return;
        }
        paint.setColor(0xFFFFFFFF);
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        float scale = Math.max(bounds.width() / bw, bounds.height() / bh);
        int srcW = Math.max(1, Math.min(bw, Math.round(bounds.width() / scale)));
        int srcH = Math.max(1, Math.min(bh, Math.round(bounds.height() / scale)));
        int left = (bw - srcW) / 2;
        int top = (bh - srcH) / 2;
        src.set(left, top, left + srcW, top + srcH);
        dst.set(bounds);
        canvas.drawBitmap(bmp, src, dst, paint);
    }
}
