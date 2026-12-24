package org.telegram.ui.ghost.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import org.telegram.ghostgram.ModConfig;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Единственный экземпляр на окно Activity. Держит view капсулы, очередь событий,
 * адаптеры источников и позиционирование. При отключении в настройках полностью
 * снимает подписки и удаляет view, но сохраняет возможность включить обратно
 * без перезапуска клиента.
 */
public final class GhostIslandController implements GhostIslandView.Callback, GhostIslandConfig.Listener, ModConfig.Listener {

    public interface VisibilityPolicy {
        boolean isSuppressed();
    }

    private static final long TICK_MS = 1000L;

    private FrameLayout host;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<String, GhostIslandEvent> events = new LinkedHashMap<>();
    private final Set<String> dismissed = new HashSet<>();
    private final HashMap<String, Runnable> expiryTasks = new HashMap<>();
    private final ArrayList<IslandAdapter> adapters = new ArrayList<>();

    @Nullable
    private GhostIslandView island;
    @Nullable
    private TextView queueBadge;
    @Nullable
    private View expansionScrim;
    @Nullable
    private VisibilityPolicy visibilityPolicy;

    private int account;
    private boolean started;
    private boolean released;
    private boolean appActive = true;
    private boolean policySuppressed;
    private boolean keyboardSuppressed;
    private boolean platformViewHidden;

    private int safeTop;
    private int safeBottom;
    private int safeLeft;
    private int safeRight;
    private int imeHeight;

    private int availableWidth;
    private String selectedKey;
    private String lastRenderedKey;
    private boolean switchingEvent;

    private float dragOffsetX;
    private float dragOffsetY;
    private float dragStartX;
    private float dragStartY;

    @Nullable
    private ValueAnimator appearAnimator;
    @Nullable
    private ValueAnimator widthAnimator;
    private boolean tickerRunning;
    private int visibilityGeneration;

    private final Runnable collapseRunnable = () -> {
        if (island != null && island.isExpanded() && GhostIslandConfig.collapseWhenIdle) {
            island.setExpanded(false, true);
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tickerRunning = false;
            try {
                if (!started || released) return;
                refreshPolicy();
                int activeCategories = activeTickerCategories();
                for (int i = 0; i < adapters.size(); i++) {
                    IslandAdapter adapter = adapters.get(i);
                    if ((activeCategories & adapter.getCategory()) == 0) continue;
                    try {
                        adapter.onTick();
                    } catch (Throwable t) {
                        FileLog.e(t);
                    }
                }
                startTickerIfNeeded();
            } catch (Throwable t) {
                FileLog.e("GhostIsland ticker error", t);
            }
        }
    };

    private final View.OnLayoutChangeListener islandLayoutListener = (v, left, top, right, bottom,
                                                                   oldLeft, oldTop, oldRight, oldBottom) -> {
        try {
            if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
                positionQueueBadge();
            }
        } catch (Throwable t) {
            FileLog.e("GhostIsland layout error", t);
        }
    };

    private final View.OnLayoutChangeListener hostLayoutListener = (v, left, top, right, bottom,
                                                                  oldLeft, oldTop, oldRight, oldBottom) -> {
        try {
            int width = right - left;
            int height = bottom - top;
            if (width != availableWidth) {
                availableWidth = width;
                if (island != null) {
                    applySizeAndPosition();
                }
            }
            positionQueueBadge();
        } catch (Throwable t) {
            FileLog.e("GhostIsland layout error", t);
        }
    };

    public GhostIslandController(FrameLayout host, int account) {
        this.host = host;
        this.context = host.getContext().getApplicationContext();
        this.account = account;
        GhostIslandConfig.init(context);
        safeTop = AndroidUtilities.statusBarHeight;
        safeBottom = AndroidUtilities.navigationBarHeight;
        availableWidth = host.getWidth() > 0 ? host.getWidth()
                : context.getResources().getDisplayMetrics().widthPixels;

        GhostIslandConfig.addListener(this);
        ModConfig.addListener(this);
        host.addOnLayoutChangeListener(hostLayoutListener);
        registerAdapters();
        if (GhostIslandConfig.enabled) {
            startInternal();
        }
    }

    private void registerAdapters() {
        adapters.clear();
        adapters.add(new GhostCallSource(this));
        adapters.add(new GhostRecordingSource(this));
        adapters.add(new GhostMusicSource(this));
        adapters.add(new GhostUploadSource(this));
        adapters.add(new GhostDownloadSource(this));
        adapters.add(new GhostUpdateSource(this));
        adapters.add(new GhostConnectionSource(this));
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public Context getContext() {
        return context;
    }

    public int getAccount() {
        return account;
    }

    @Nullable
    public android.app.Activity getActivity() {
        if (released || host == null) return null;
        Context hostContext = host.getContext();
        return hostContext instanceof android.app.Activity ? (android.app.Activity) hostContext : null;
    }

    public int getSafeTop() {
        return safeTop;
    }

    public int getSafeBottom() {
        return safeBottom;
    }

    public int getImeHeight() {
        return imeHeight;
    }

    public boolean isAppActive() {
        return appActive && !released;
    }

    public void setVisibilityPolicy(@Nullable VisibilityPolicy policy) {
        visibilityPolicy = policy;
        refreshPolicy();
    }

    public void setInsets(int top, int bottom, int left, int right, int ime) {
        boolean changed = safeTop != top || safeBottom != bottom
                || safeLeft != left || safeRight != right || imeHeight != ime;
        safeTop = Math.max(0, top);
        safeBottom = Math.max(0, bottom);
        safeLeft = Math.max(0, left);
        safeRight = Math.max(0, right);
        imeHeight = Math.max(0, ime);
        keyboardSuppressed = GhostIslandConfig.hideWithKeyboard
                && !GhostIslandConfig.liftWithKeyboard && imeHeight > 0;
        if (changed) {
            refreshPolicy();
            if (island != null) {
                applySizeAndPosition();
            }
        }
    }

    public void setAppActive(boolean active) {
        if (appActive == active) {
            return;
        }
        appActive = active;
        if (island != null) {
            if (active) {
                refreshPolicy();
                render(true);
            } else {
                hideIsland(false);
                stopTicker();
            }
        }
    }

    /** Вызывается при смене фрагмента/экрана; политика пересчитывается по запросу ticker'а. */
    public void onScreenChanged() {
        try {
            refreshPolicy();
        } catch (Throwable t) {
            FileLog.e("GhostIsland screen error", t);
        }
    }

    public void onPowerSaver() {
        try {
            if (island != null) {
                island.onGhostIslandConfigChanged();
                render(false);
            }
        } catch (Throwable t) {
            FileLog.e("GhostIsland powerSaver error", t);
        }
    }

    public void onConfigurationChanged() {
        try {
            availableWidth = host.getWidth() > 0 ? host.getWidth()
                    : context.getResources().getDisplayMetrics().widthPixels;
            safeTop = Math.max(safeTop, AndroidUtilities.statusBarHeight);
            if (island != null) {
                applySizeAndPosition();
            }
        } catch (Throwable t) {
            FileLog.e("GhostIsland configuration error", t);
        }
    }

    public void switchAccount(int newAccount) {
        if (newAccount == account) return;
        account = newAccount;
        cancelAllExpiryTasks();
        events.clear();
        dismissed.clear();
        selectedKey = null;
        lastRenderedKey = null;
        if (started) {
            for (IslandAdapter adapter : adapters) {
                try {
                    adapter.restart(account);
                    // restart() only re-subscribes; pull the new account's current state too.
                    adapter.requestCurrentState();
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            render(true);
        }
    }

    // ======================================================= запуск/остановка

    private void startInternal() {
        if (started || released || !GhostIslandConfig.enabled) return;
        try {
            started = true;
            expansionScrim = new View(context);
            expansionScrim.setBackgroundColor(0x10000000);
            expansionScrim.setVisibility(View.GONE);
            expansionScrim.setOnClickListener(v -> {
                if (island != null && island.isExpanded()) {
                    island.setExpanded(false, true);
                }
            });
            host.addView(expansionScrim, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            island = new GhostIslandView(context);
            island.setCallback(this);
            island.setVisibility(View.GONE);
            island.setAlpha(0f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            host.addView(island, lp);
            island.addOnLayoutChangeListener(islandLayoutListener);
            queueBadge = createQueueBadge();
            queueBadge.setVisibility(View.GONE);
            host.addView(queueBadge);
            for (IslandAdapter adapter : adapters) {
                try {
                    adapter.start(account);
                    adapter.requestCurrentState();
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            adjustTelegramPanels();
            refreshPolicy();
            render(false);
        } catch (Throwable t) {
            FileLog.e("GhostIsland start error", t);
            try {
                stopInternal();
            } catch (Throwable cleanupError) {
                FileLog.e("GhostIsland cleanup error", cleanupError);
            }
        }
    }

    private void stopInternal() {
        started = false;
        visibilityGeneration++;
        stopTicker();
        main.removeCallbacks(collapseRunnable);
        cancelAllExpiryTasks();
        main.removeCallbacksAndMessages(null);
        if (appearAnimator != null) {
            appearAnimator.cancel();
            appearAnimator = null;
        }
        if (widthAnimator != null) {
            widthAnimator.cancel();
            widthAnimator = null;
        }
        for (IslandAdapter adapter : adapters) {
            try {
                adapter.destroy();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        events.clear();
        dismissed.clear();
        selectedKey = null;
        lastRenderedKey = null;
        if (expansionScrim != null) {
            if (expansionScrim.getParent() == host) {
                host.removeView(expansionScrim);
            }
            expansionScrim.setOnClickListener(null);
            expansionScrim = null;
        }
        if (queueBadge != null) {
            if (queueBadge.getParent() == host) {
                host.removeView(queueBadge);
            }
            queueBadge = null;
        }
        if (island != null) {
            island.removeOnLayoutChangeListener(islandLayoutListener);
            island.setCallback(null);
            island.setShowing(false);
            island.release();
            if (island.getParent() == host) {
                host.removeView(island);
            }
            island = null;
        }
        restoreTelegramPanels();
    }

    public void release() {
        if (released) return;
        released = true;
        stopInternal();
        GhostIslandConfig.removeListener(this);
        ModConfig.removeListener(this);
        host.removeOnLayoutChangeListener(hostLayoutListener);
        adapters.clear();
        visibilityPolicy = null;
        host = null;
    }

    /**
     * Зарезервировано: капсула не скрывает штатные панели Telegram, только при
     * необходимости подстраивает отступы. Метод оставлен для симметрии с restore.
     */
    private void adjustTelegramPanels() {
        platformViewHidden = false;
    }

    private void restoreTelegramPanels() {
        platformViewHidden = false;
    }

    // ======================================================= конфигурация

    @Override
    public void onModConfigChanged() {
        // Liquid Glass включили/выключили в настройках мода — перерисовать капсулу.
        if (released || island == null) return;
        island.applyConfig();
    }

    @Override
    public void onGhostIslandConfigChanged() {
        if (released) return;
        if (!GhostIslandConfig.enabled) {
            if (started) {
                stopInternal();
            }
            return;
        }
        if (!started) {
            startInternal();
            return;
        }
        for (IslandAdapter adapter : adapters) {
            if (!adapter.isActive()) {
                adapter.onReset();
            } else {
                try {
                    adapter.requestCurrentState();
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
        }
        refreshPolicy();
        if (island != null) {
            island.setCallback(this);
            applySizeAndPosition();
            render(true);
        }
    }

    // ======================================================= события

    public void post(GhostIslandEvent event) {
        if (event == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> post(event));
            return;
        }
        if (released || !started || !GhostIslandConfig.enabled) return;
        if (event.account >= 0 && event.account != account) return;
        if (!GhostIslandConfig.isCategoryEnabled(event.group)) {
            remove(event.key);
            return;
        }
        GhostIslandEvent previous = events.get(event.key);
        boolean isNew = previous == null;
        events.put(event.key, event);
        scheduleExpiry(event);
        if (selectedKey == null || !events.containsKey(selectedKey)) {
            selectedKey = event.key;
        } else if (isNew) {
            GhostIslandEvent current = events.get(selectedKey);
            if (current != null && compareEvents(event, current) > 0) {
                selectedKey = event.key;
            }
        }
        render(false);
        startTickerIfNeeded();
    }

    private void scheduleExpiry(GhostIslandEvent event) {
        cancelExpiry(event.key);
        if (event.persistent) return;
        long delay = event.durationMs > 0 ? event.durationMs : GhostIslandConfig.transientDurationMs;
        Runnable task = () -> {
            expiryTasks.remove(event.key);
            if (events.get(event.key) == event) {
                remove(event.key);
            }
        };
        expiryTasks.put(event.key, task);
        main.postDelayed(task, Math.max(1L, delay));
    }

    private void cancelExpiry(String key) {
        Runnable task = expiryTasks.remove(key);
        if (task != null) {
            main.removeCallbacks(task);
        }
    }

    private void cancelAllExpiryTasks() {
        for (Runnable task : expiryTasks.values()) {
            main.removeCallbacks(task);
        }
        expiryTasks.clear();
    }

    public void remove(String key) {
        if (key == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> remove(key));
            return;
        }
        if (released) return;
        cancelExpiry(key);
        boolean existed = events.remove(key) != null || dismissed.remove(key);
        if (key.equals(selectedKey)) {
            selectedKey = null;
        }
        if (existed) {
            render(false);
        }
    }

    public void cancelGroup(int group) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> cancelGroup(group));
            return;
        }
        ArrayList<String> keys = new ArrayList<>();
        for (GhostIslandEvent event : events.values()) {
            if (event.group == group) keys.add(event.key);
        }
        if (keys.isEmpty()) return;
        for (String key : keys) {
            cancelExpiry(key);
            events.remove(key);
            dismissed.remove(key);
            if (key.equals(selectedKey)) selectedKey = null;
        }
        render(false);
    }

    public void removeAccount(int account) {
        ArrayList<String> keys = new ArrayList<>();
        for (GhostIslandEvent event : events.values()) {
            if (event.account == account) keys.add(event.key);
        }
        for (String key : keys) remove(key);
    }

    public boolean hasEvent(String key) {
        return key != null && events.containsKey(key);
    }

    private int compareEvents(GhostIslandEvent a, GhostIslandEvent b) {
        int rankA = GhostIslandConfig.priorityRank(a.group);
        int rankB = GhostIslandConfig.priorityRank(b.group);
        if (rankA != rankB) return Integer.compare(rankA, rankB);
        int prio = Integer.compare(a.priority, b.priority);
        if (prio != 0) return prio;
        return Long.compare(a.createdSort, b.createdSort);
    }

    private List<GhostIslandEvent> sortedEvents() {
        ArrayList<GhostIslandEvent> list = new ArrayList<>();
        for (GhostIslandEvent event : events.values()) {
            if (!dismissed.contains(event.key) && GhostIslandConfig.isCategoryEnabled(event.group)) {
                list.add(event);
            }
        }
        Collections.sort(list, (a, b) -> compareEvents(b, a));
        return list;
    }

    private GhostIslandEvent selectedEvent() {
        if (selectedKey != null) {
            GhostIslandEvent event = events.get(selectedKey);
            if (event != null && !dismissed.contains(selectedKey)
                    && GhostIslandConfig.isCategoryEnabled(event.group)) {
                return event;
            }
        }
        List<GhostIslandEvent> sorted = sortedEvents();
        return sorted.isEmpty() ? null : sorted.get(0);
    }

    private void switchEvent(int direction) {
        if (!GhostIslandConfig.multipleEvents) return;
        List<GhostIslandEvent> sorted = sortedEvents();
        if (sorted.size() < 2) return;
        int index = 0;
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).key.equals(selectedKey)) {
                index = i;
                break;
            }
        }
        int next = ((index + direction) % sorted.size() + sorted.size()) % sorted.size();
        selectedKey = sorted.get(next).key;
        switchingEvent = true;
        render(true);
        switchingEvent = false;
    }

    private void dismissSelected() {
        GhostIslandEvent current = selectedEvent();
        if (current == null) return;
        dismissed.add(current.key);
        selectedKey = null;
        render(true);
    }

    // ======================================================= политика показа

    private void refreshPolicy() {
        if (released) return;
        boolean suppressed = false;
        if (!GhostIslandConfig.enabled) {
            suppressed = true;
        } else if (keyboardSuppressed) {
            suppressed = true;
        } else if (visibilityPolicy != null) {
            try {
                suppressed = visibilityPolicy.isSuppressed();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        if (policySuppressed != suppressed) {
            policySuppressed = suppressed;
            if (island != null) {
                render(true);
            }
        }
    }

    private boolean shouldShowAny() {
        return GhostIslandConfig.enabled && appActive && !policySuppressed
                && !dismissedAll() && selectedEvent() != null;
    }

    private boolean dismissedAll() {
        if (events.isEmpty()) return true;
        for (GhostIslandEvent event : events.values()) {
            if (!dismissed.contains(event.key) && GhostIslandConfig.isCategoryEnabled(event.group)) {
                return false;
            }
        }
        return true;
    }

    // ======================================================= отрисовка

    private void render(boolean animated) {
        if (island == null || !started || released) return;
        if (!GhostIslandConfig.enabled || policySuppressed || !appActive) {
            hideIsland(false);
            return;
        }
        GhostIslandEvent current = selectedEvent();
        if (current == null) {
            if (selectedKey != null) selectedKey = null;
            hideIsland(animated);
            return;
        }
        if (selectedKey == null) selectedKey = current.key;

        boolean wasHidden = !island.isShowing();
        boolean differentEvent = lastRenderedKey != null && !lastRenderedKey.equals(current.key);
        boolean autoExpand = current.forceExpand && (lastRenderedKey == null || differentEvent);
        lastRenderedKey = current.key;

        if (island.isExpanded() && differentEvent) {
            island.setExpanded(false, false);
        }
        boolean expandHint = island.isExpanded() || autoExpand;
        island.bindEvent(current, expandHint);
        applySizeAndPosition();
        if (wasHidden) {
            showIsland(animated && GhostIslandConfig.animateAppear);
        } else if (differentEvent && animated && GhostIslandConfig.animateEventSwitch) {
            pulseEventSwitch();
        }
        updateQueueBadge();
        startTickerIfNeeded();
    }

    private void showIsland(boolean animated) {
        if (island == null) return;
        final int generation = ++visibilityGeneration;
        if (appearAnimator != null) {
            appearAnimator.cancel();
            appearAnimator = null;
        }
        island.setShowing(true);
        if (expansionScrim != null) {
            expansionScrim.setVisibility(island.isExpanded() ? View.VISIBLE : View.GONE);
        }
        if (island.getAlpha() >= 1f && !animated) {
            island.setAlpha(1f);
            island.setScaleX(1f);
            island.setScaleY(1f);
            return;
        }
        if (!animated || !GhostIslandConfig.animationsEnabled()) {
            island.setAlpha(1f);
            island.setScaleX(1f);
            island.setScaleY(1f);
            return;
        }
        island.setAlpha(0f);
        island.setScaleX(0.88f);
        island.setScaleY(0.88f);
        long duration = Math.max(120L, Math.min(320L, GhostIslandConfig.animDuration()));
        appearAnimator = ValueAnimator.ofFloat(0f, 1f);
        appearAnimator.setDuration(duration);
        appearAnimator.setInterpolator(animationInterpolator());
        appearAnimator.addUpdateListener(a -> {
            if (generation != visibilityGeneration || island == null) return;
            float v = (float) a.getAnimatedValue();
            island.setAlpha(v);
            float s = 0.88f + 0.12f * v;
            island.setScaleX(s);
            island.setScaleY(s);
        });
        appearAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (generation == visibilityGeneration && island != null) {
                    island.setAlpha(1f);
                    island.setScaleX(1f);
                    island.setScaleY(1f);
                }
            }
        });
        appearAnimator.start();
    }

    private void hideIsland(boolean animated) {
        if (island == null) return;
        final int generation = ++visibilityGeneration;
        if (appearAnimator != null) {
            appearAnimator.cancel();
            appearAnimator = null;
        }
        if (queueBadge != null) queueBadge.setVisibility(View.GONE);
        if (expansionScrim != null) expansionScrim.setVisibility(View.GONE);
        if (!island.isShowing() && island.getAlpha() == 0f) return;
        if (!animated || !GhostIslandConfig.animationsEnabled() || !GhostIslandConfig.animateDisappear) {
            island.setShowing(false);
            island.setAlpha(0f);
            return;
        }
        long duration = Math.max(120L, Math.min(240L, GhostIslandConfig.animDuration() * 4 / 5));
        appearAnimator = ValueAnimator.ofFloat(island.getAlpha(), 0f);
        appearAnimator.setDuration(duration);
        appearAnimator.setInterpolator(new DecelerateInterpolator());
        appearAnimator.addUpdateListener(a -> {
            if (generation == visibilityGeneration && island != null) {
                island.setAlpha((float) a.getAnimatedValue());
            }
        });
        appearAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (generation == visibilityGeneration && island != null && island.getAlpha() <= 0.01f) {
                    island.setShowing(false);
                }
            }
        });
        appearAnimator.start();
    }

    private void pulseEventSwitch() {
        if (island == null || !GhostIslandConfig.animationsEnabled()) return;
        float styleScale = GhostIslandConfig.animationStyle == GhostIslandConfig.ANIM_SCALE ? 0.94f : 0.97f;
        island.animate().cancel();
        island.animate()
                .alpha(0.72f)
                .scaleX(styleScale)
                .scaleY(styleScale)
                .setDuration(Math.max(60L, GhostIslandConfig.animDuration() / 3))
                .withEndAction(() -> {
                    if (island == null) return;
                    island.animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(Math.max(80L, GhostIslandConfig.animDuration() * 2 / 3))
                            .start();
                })
                .start();
    }

    // ======================================================= размеры и позиция

    private int compactWidthFor(@Nullable GhostIslandEvent event) {
        if (GhostIslandConfig.style == GhostIslandConfig.STYLE_MINIMAL) {
            return dp(64);
        }
        int base = 220;
        if (event != null) {
            switch (event.group) {
                case GhostIslandEvent.GROUP_MUSIC:
                    base = 260;
                    break;
                case GhostIslandEvent.GROUP_CALL:
                    base = 235;
                    break;
                case GhostIslandEvent.GROUP_RECORDING:
                    base = 220;
                    break;
                case GhostIslandEvent.GROUP_DOWNLOAD:
                case GhostIslandEvent.GROUP_UPLOAD:
                    base = 245;
                    break;
                case GhostIslandEvent.GROUP_CONNECTION:
                    base = 210;
                    break;
                case GhostIslandEvent.GROUP_UPDATE:
                case GhostIslandEvent.GROUP_APK_DOWNLOAD:
                    base = 235;
                    break;
                default:
                    base = 220;
            }
        }
        float scale = GhostIslandConfig.scalePercent / 100f;
        int width = Math.round(dp(base * scale) * GhostIslandConfig.widthPercent / 100f);
        int maxAvailable = Math.max(dp(120), availableWidth - safeLeft - safeRight
                - dp(GhostIslandConfig.sideMarginDp * 2));
        return Math.min(width, Math.min(maxAvailable, dp(420)));
    }

    private int expandedWidth() {
        int available = availableWidth - safeLeft - safeRight - dp(28);
        int max = dp(GhostIslandConfig.popupWidthDp);
        return Math.max(dp(160), Math.min(available, max));
    }

    private void applySizeAndPosition() {
        if (island == null) return;
        GhostIslandEvent current = selectedEvent();
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) island.getLayoutParams();
        if (params == null) return;
        int width = island.isExpanded() ? expandedWidth() : compactWidthFor(current);
        if (params.width != width) {
            setIslandWidth(params, width);
        }
        applyPosition();
    }

    private void setIslandWidth(FrameLayout.LayoutParams params, int targetWidth) {
        if (island == null) return;
        int oldWidth = params.width;
        if (widthAnimator != null) {
            widthAnimator.cancel();
            widthAnimator = null;
        }
        boolean animate = oldWidth > 0 && island.isShowing() && GhostIslandConfig.animationsEnabled()
                && GhostIslandConfig.animationStyle != GhostIslandConfig.ANIM_FADE;
        if (!animate) {
            params.width = targetWidth;
            island.setLayoutParams(params);
            return;
        }
        widthAnimator = ValueAnimator.ofInt(oldWidth, targetWidth);
        boolean expanding = targetWidth > oldWidth;
        long duration = expanding
                ? Math.max(320L, Math.min(420L, GhostIslandConfig.animDuration()))
                : Math.max(220L, Math.min(300L, GhostIslandConfig.animDuration()));
        widthAnimator.setDuration(duration);
        widthAnimator.setInterpolator(animationInterpolator());
        widthAnimator.addUpdateListener(animation -> {
            if (island == null) return;
            FrameLayout.LayoutParams current = (FrameLayout.LayoutParams) island.getLayoutParams();
            if (current == null) return;
            current.width = (int) animation.getAnimatedValue();
            island.setLayoutParams(current);
            applyPosition();
        });
        widthAnimator.start();
    }

    private android.animation.TimeInterpolator animationInterpolator() {
        if (GhostIslandConfig.animationStyle == GhostIslandConfig.ANIM_SPRING) {
            return new android.view.animation.OvershootInterpolator(
                    0.25f + GhostIslandConfig.springStrengthPercent * 0.008f);
        }
        if (GhostIslandConfig.animationStyle == GhostIslandConfig.ANIM_ELASTIC) {
            return new android.view.animation.OvershootInterpolator(
                    0.8f + GhostIslandConfig.springStrengthPercent * 0.012f);
        }
        if (GhostIslandConfig.animationStyle == GhostIslandConfig.ANIM_FADE) {
            return new android.view.animation.LinearInterpolator();
        }
        return new DecelerateInterpolator(1.5f);
    }

    private void applyPosition() {
        if (island == null) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) island.getLayoutParams();
        if (params == null) return;
        int hostW = availableWidth > 0 ? availableWidth : host.getWidth();
        int hostH = host.getHeight();
        int islandW = Math.max(island.getWidth(), island.getLayoutParams().width > 0 ? island.getLayoutParams().width : dp(200));
        int islandH = Math.max(island.getHeight(), dp(42));
        int marginSide = dp(GhostIslandConfig.sideMarginDp);

        if (GhostIslandConfig.position == GhostIslandConfig.POSITION_CUSTOM && hostW > 0 && hostH > 0) {
            int maxX = Math.max(0, hostW - islandW);
            int maxY = Math.max(0, hostH - islandH);
            int targetX = safeLeft + Math.round(maxX * GhostIslandConfig.customPositionX / 100f);
            int targetY = Math.round(maxY * GhostIslandConfig.customPositionY / 100f);
            targetX = Math.max(safeLeft, Math.min(hostW - islandW - safeRight, targetX));
            targetY = Math.max(safeTop, Math.min(hostH - islandH - safeBottom, targetY));
            params.gravity = Gravity.TOP | Gravity.START;
            params.leftMargin = targetX;
            params.topMargin = targetY;
            params.rightMargin = 0;
            params.bottomMargin = 0;
            island.setTranslationX(0f);
            island.setTranslationY(0f);
        } else if (GhostIslandConfig.position == GhostIslandConfig.POSITION_BOTTOM) {
            params.gravity = Gravity.BOTTOM | gravityHorizontal();
            int imeOffset = GhostIslandConfig.liftWithKeyboard ? Math.max(0, imeHeight - safeBottom) : 0;
            params.bottomMargin = safeBottom + imeOffset + dp(GhostIslandConfig.marginBottomDp) + dockBottomOffset();
            params.topMargin = 0;
            int offset = dp(GhostIslandConfig.horizontalOffsetDp);
            if (GhostIslandConfig.gravity == GhostIslandConfig.GRAVITY_START) {
                params.leftMargin = safeLeft + marginSide + offset;
                params.rightMargin = 0;
                island.setTranslationX(0f);
            } else if (GhostIslandConfig.gravity == GhostIslandConfig.GRAVITY_END) {
                params.leftMargin = 0;
                params.rightMargin = safeRight + marginSide + offset;
                island.setTranslationX(0f);
            } else {
                params.leftMargin = 0;
                params.rightMargin = 0;
                int room = Math.max(0, (hostW - islandW) / 2 - safeLeft - dp(4));
                island.setTranslationX(Math.max(-room, Math.min(room, offset)));
            }
        } else {
            params.gravity = Gravity.TOP | gravityHorizontal();
            params.topMargin = safeTop + dp(56 + GhostIslandConfig.marginTopDp);
            params.bottomMargin = 0;
            int offset = dp(GhostIslandConfig.horizontalOffsetDp);
            if (GhostIslandConfig.gravity == GhostIslandConfig.GRAVITY_START) {
                params.leftMargin = safeLeft + marginSide + offset;
                params.rightMargin = 0;
                island.setTranslationX(0f);
            } else if (GhostIslandConfig.gravity == GhostIslandConfig.GRAVITY_END) {
                params.leftMargin = 0;
                params.rightMargin = safeRight + marginSide + offset;
                island.setTranslationX(0f);
            } else {
                params.leftMargin = 0;
                params.rightMargin = 0;
                int room = Math.max(0, (hostW - islandW) / 2 - safeLeft - dp(4));
                island.setTranslationX(Math.max(-room, Math.min(room, offset)));
            }
        }
        if (GhostIslandConfig.dragToMove) {
            island.setTranslationX(params.leftMargin > 0 ? dragOffsetX : island.getTranslationX() + dragOffsetX);
            island.setTranslationY(dragOffsetY);
        }
        island.setLayoutParams(params);
    }

    private int gravityHorizontal() {
        switch (GhostIslandConfig.gravity) {
            case GhostIslandConfig.GRAVITY_START:
                return Gravity.START;
            case GhostIslandConfig.GRAVITY_END:
                return Gravity.END;
            case GhostIslandConfig.GRAVITY_CENTER:
            default:
                return Gravity.CENTER_HORIZONTAL;
        }
    }

    private int dockBottomOffset() {
        try {
            if (LaunchActivity.getLastFragment() instanceof org.telegram.ui.MainTabsActivity) {
                return dp(org.telegram.ghostgram.ui.ModGlassStyle.BAR_HEIGHT_DP
                        + org.telegram.ghostgram.ui.ModGlassStyle.BAR_BOTTOM_MARGIN_DP + 8);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return 0;
    }

    // ======================================================= бейдж очереди

    private TextView createQueueBadge() {
        TextView badge = new TextView(context);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        badge.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        badge.setTextColor(0xFFF5F4FA);
        badge.setGravity(Gravity.CENTER);
        badge.setMinWidth(dp(28));
        badge.setMinHeight(dp(28));
        badge.setPadding(dp(7), 0, dp(7), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(14));
        bg.setColor(0xF013131C);
        bg.setStroke(Math.max(1, dp(0.7f)), 0x40B6A5FF);
        badge.setBackground(bg);
        badge.setTextColor(0xFFEDE9FF);
        badge.setElevation(dp(4));
        badge.setClickable(true);
        badge.setOnClickListener(v -> {
            if (GhostIslandConfig.haptics) {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                        android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
            switchEvent(1);
        });
        return badge;
    }

    private void updateQueueBadge() {
        if (queueBadge == null || island == null) return;
        List<GhostIslandEvent> sorted = sortedEvents();
        int count = sorted.size();
        if (!GhostIslandConfig.multipleEvents || count < 2 || !island.isShowing() || !GhostIslandConfig.enabled) {
            queueBadge.setVisibility(View.GONE);
            return;
        }
        // Badge shows the size of the queue; count > 99 must clamp too.
        String text = count > 99 ? "99+" : String.valueOf(count);
        if (!text.contentEquals(queueBadge.getText())) {
            queueBadge.setText(text);
        }
        queueBadge.setVisibility(View.VISIBLE);
        positionQueueBadge();
    }

    private void positionQueueBadge() {
        if (queueBadge == null || island == null || queueBadge.getVisibility() != View.VISIBLE) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) queueBadge.getLayoutParams();
        if (lp == null) lp = new FrameLayout.LayoutParams(dp(30), dp(30));
        int badgeSize = dp(30);
        lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.height = badgeSize;
        lp.gravity = Gravity.TOP | Gravity.START;
        int hostW = availableWidth > 0 ? availableWidth : host.getWidth();
        int islandLeft = Math.round(island.getLeft() + island.getTranslationX());
        int islandTop = Math.round(island.getTop() + island.getTranslationY());
        int left = islandLeft + island.getWidth() + dp(6);
        int top = islandTop + Math.max(0, (island.getHeight() - badgeSize) / 2);
        if (left + dp(34) > hostW - safeRight) {
            // Не помещается справа — ставим над/под капсулой.
            left = Math.max(safeLeft, Math.min(hostW - dp(34) - safeRight, islandLeft + island.getWidth() - dp(34)));
            top = Math.max(safeTop, islandTop - badgeSize - dp(4));
            if (top < safeTop + dp(2)) {
                top = islandTop + island.getHeight() + dp(4);
            }
        }
        lp.leftMargin = Math.max(safeLeft, left);
        lp.topMargin = Math.max(safeTop, top);
        queueBadge.setLayoutParams(lp);
    }

    // ======================================================= ticker

    private int activeTickerCategories() {
        int categories = 0;
        for (GhostIslandEvent event : events.values()) {
            if (event.group == GhostIslandEvent.GROUP_MUSIC
                    || event.group == GhostIslandEvent.GROUP_CALL
                    || event.group == GhostIslandEvent.GROUP_RECORDING) {
                categories |= event.group;
            }
        }
        return categories;
    }

    private void startTickerIfNeeded() {
        if (!started || released || !appActive || activeTickerCategories() == 0) {
            stopTicker();
            return;
        }
        if (tickerRunning) return;
        tickerRunning = true;
        main.postDelayed(ticker, TICK_MS);
    }

    private void stopTicker() {
        tickerRunning = false;
        main.removeCallbacks(ticker);
    }

    // ======================================================= жесты/кнопки

    private void performGestureAction(int action) {
        if (action == GhostIslandConfig.ACTION_NONE || island == null) return;
        GhostIslandEvent event = selectedEvent();
        switch (action) {
            case GhostIslandConfig.ACTION_TOGGLE:
                island.toggleExpanded();
                break;
            case GhostIslandConfig.ACTION_EXPAND:
                island.setExpanded(true, true);
                break;
            case GhostIslandConfig.ACTION_COLLAPSE:
                island.setExpanded(false, true);
                break;
            case GhostIslandConfig.ACTION_DISMISS:
                dismissSelected();
                break;
            case GhostIslandConfig.ACTION_NEXT_EVENT:
                switchEvent(1);
                break;
            case GhostIslandConfig.ACTION_PREV_EVENT:
                switchEvent(-1);
                break;
            case GhostIslandConfig.ACTION_OPEN:
                runSafely(event == null ? null : event.onOpen);
                break;
            case GhostIslandConfig.ACTION_PRIMARY:
                runSafely(event == null ? null : event.onPrimary);
                if (event != null && event.onPrimary == null) {
                    GhostIslandEvent.Action primary = event.findActionByConfig(GhostIslandConfig.ACTION_PRIMARY);
                    if (primary == null && event.actions != null && event.actions.size() == 1) {
                        primary = event.actions.get(0);
                    }
                    if (primary != null) runSafely(primary.onClick);
                }
                break;
            case GhostIslandConfig.ACTION_SETTINGS:
                openSettings();
                break;
            default: {
                GhostIslandEvent.Action mapped = event == null ? null : event.findActionByConfig(action);
                if (mapped != null) {
                    runSafely(mapped.onClick);
                }
                break;
            }
        }
    }

    private void openSettings() {
        try {
            android.app.Activity activity = getActivity();
            if (activity instanceof LaunchActivity) {
                ((LaunchActivity) activity).presentFragment(new GhostIslandSettingsFragment());
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void runSafely(@Nullable Runnable action) {
        if (action == null) return;
        try {
            action.run();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    public void onIslandTap() {
        performGestureAction(GhostIslandConfig.tapAction);
    }

    @Override
    public void onIslandDoubleTap() {
        performGestureAction(GhostIslandConfig.doubleTapAction);
    }

    @Override
    public void onIslandLongPress() {
        performGestureAction(GhostIslandConfig.longPressAction);
    }

    @Override
    public void onIslandSwipe(int direction) {
        int action;
        switch (direction) {
            case GhostIslandView.SWIPE_LEFT:
                action = GhostIslandConfig.swipeLeftAction;
                break;
            case GhostIslandView.SWIPE_RIGHT:
                action = GhostIslandConfig.swipeRightAction;
                break;
            case GhostIslandView.SWIPE_UP:
                action = GhostIslandConfig.swipeUpAction;
                break;
            case GhostIslandView.SWIPE_DOWN:
            default:
                action = GhostIslandConfig.swipeDownAction;
                break;
        }
        performGestureAction(action);
    }

    @Override
    public void onIslandDragStart() {
        if (island == null) return;
        dragStartX = island.getTranslationX();
        dragStartY = island.getTranslationY();
        dragOffsetX = 0f;
        dragOffsetY = 0f;
    }

    @Override
    public void onIslandDragMove(float dx, float dy) {
        if (island == null || !GhostIslandConfig.dragToMove) return;
        dragOffsetX += dx;
        dragOffsetY += dy;
        island.setTranslationX(dragStartX + dragOffsetX);
        island.setTranslationY(dragStartY + dragOffsetY);
    }

    @Override
    public void onIslandDragEnd() {
        if (island == null || !GhostIslandConfig.dragToMove) {
            dragOffsetX = 0f;
            dragOffsetY = 0f;
            return;
        }
        int hostW = availableWidth > 0 ? availableWidth : host.getWidth();
        int hostH = host.getHeight();
        int left = Math.round(island.getLeft() + island.getTranslationX());
        int top = Math.round(island.getTop() + island.getTranslationY());
        int maxX = Math.max(1, hostW - island.getWidth());
        int maxY = Math.max(1, hostH - island.getHeight());
        int px = Math.max(0, Math.min(100, Math.round(left * 100f / maxX)));
        int py = Math.max(0, Math.min(100, Math.round(top * 100f / maxY)));
        if (GhostIslandConfig.snapToEdges) {
            if (px < 12) px = 0;
            else if (px > 88) px = 100;
            if (py < 6) py = 0;
            else if (py > 94) py = 100;
        }
        GhostIslandConfig.position = GhostIslandConfig.POSITION_CUSTOM;
        GhostIslandConfig.customPositionX = px;
        GhostIslandConfig.customPositionY = py;
        dragOffsetX = 0f;
        dragOffsetY = 0f;
        if (island != null) {
            island.setTranslationX(0f);
            island.setTranslationY(0f);
        }
        GhostIslandConfig.save();
        applySizeAndPosition();
    }

    @Override
    public void onIslandExpandedChanged(boolean expanded) {
        if (island != null) {
            if (expansionScrim != null) {
                expansionScrim.setVisibility(expanded && island.isShowing() ? View.VISIBLE : View.GONE);
            }
            main.removeCallbacks(collapseRunnable);
            if (expanded && GhostIslandConfig.collapseWhenIdle) {
                main.postDelayed(collapseRunnable, GhostIslandConfig.collapseDelayMs);
            }
            applySizeAndPosition();
            updateQueueBadge();
        }
    }

    @Override
    public void onIslandAction(GhostIslandEvent.Action action) {
        if (action == null) return;
        if (action.configAction == GhostIslandConfig.ACTION_SETTINGS) {
            openSettings();
            return;
        }
        if (action.onClick != null) {
            runSafely(action.onClick);
            return;
        }
        if (action.configAction != GhostIslandConfig.ACTION_NONE) {
            performGestureAction(action.configAction);
        }
    }

    public boolean handleBackPressed() {
        if (island != null && island.isShowing() && island.isExpanded()) {
            island.setExpanded(false, true);
            return true;
        }
        return false;
    }
}
