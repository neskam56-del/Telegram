package org.telegram.ui.ghost.wallpaper;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Привязывает слой своих обоев Ghostgram к корневому контейнеру экрана как самый
 * нижний слой. Если для target обои выключены — ничего не добавляет и не заменяет
 * существующий фон.
 *
 * Использование:
 *   binder = GhostWallpaperBinder.attach(contentFrameLayout, GhostWallpaperConfig.TARGET_SETTINGS);
 *   ...
 *   binder.release();
 */
public final class GhostWallpaperBinder {

    private final GhostWallpaperConfig config;
    private final FrameLayout root;
    private final String target;
    private GhostDepthWallpaperView view;
    private boolean released;

    private GhostWallpaperBinder(GhostWallpaperConfig config, FrameLayout root, String target) {
        this.config = config;
        this.root = root;
        this.target = target;
    }

    /**
     * Прикрепляет обои к root, если они включены для target. Возвращает binder
     * или null, если обои выключены либо контейнер не FrameLayout.
     */
    public static GhostWallpaperBinder attach(FrameLayout root, String target) {
        if (root == null || !GhostWallpaperConfig.isValidTarget(target)) {
            return null;
        }
        GhostWallpaperConfig config = new GhostWallpaperConfig(root.getContext());
        if (!config.wallpaperEnabled(target) && !config.depthEnabled(target)) {
            return null;
        }
        if (!GhostWallpaperStore.hasAnyImage(target)) {
            return null;
        }
        GhostWallpaperBinder binder = new GhostWallpaperBinder(config, root, target);
        binder.ensureView(root.getContext());
        return binder;
    }

    private void ensureView(Context context) {
        if (view != null || released) {
            return;
        }
        view = new GhostDepthWallpaperView(context, config, target);
        // Самый нижний слой: индекс 0, растягивается на весь контейнер.
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(view, 0, params);
    }

    /** Настройки изменились: пересобрать слой (включение/выключение/смена картинки). */
    public void apply(boolean enabledNow) {
        if (released) {
            return;
        }
        if (!enabledNow) {
            removeView();
            return;
        }
        ensureView(root.getContext());
        if (view != null) {
            view.reload();
        }
    }

    public void onScreenVisible() {
        if (view != null && !released) {
            view.onScreenVisible();
        }
    }

    public void onScreenHidden() {
        if (view != null && !released) {
            view.onScreenHidden();
        }
    }

    public GhostDepthWallpaperView getView() {
        return view;
    }

    private void removeView() {
        if (view != null) {
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) {
                parent.removeView(view);
            }
            view = null;
        }
    }

    /** Освобождает ресурсы и убирает слой. Ссылок на Activity/Fragment не держит. */
    public void release() {
        if (released) {
            return;
        }
        released = true;
        removeView();
    }
}
