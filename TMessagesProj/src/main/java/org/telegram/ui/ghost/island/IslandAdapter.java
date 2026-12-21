package org.telegram.ui.ghost.island;

import androidx.annotation.CallSuper;

import org.telegram.messenger.NotificationCenter;

/**
 * Базовый класс адаптера источников событий. Держит ObserversGroup на свой аккаунт
 * (плюс глобальные уведомления) и сбрасывает всё при смене аккаунта/уничтожении,
 * так что подписки не переживают Activity.
 */
public abstract class IslandAdapter {

    protected final GhostIslandController controller;
    protected int account;

    @androidx.annotation.Nullable
    private NotificationCenter.ObserversGroup accountGroup;
    @androidx.annotation.Nullable
    private NotificationCenter.ObserversGroup globalGroup;

    public IslandAdapter(GhostIslandController controller) {
        this.controller = controller;
    }

    /** Имя для логов и диагностики. */
    public abstract String getName();

    /** Категория из GhostIslandConfig, которую обслуживает адаптер. */
    public abstract int getCategory();

    /** Регистрация подписок. Вызывается при старте и при смене аккаунта. */
    protected abstract void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup);

    /** Сброс внутреннего состояния и снятие всех активных событий. */
    @CallSuper
    protected void onReset() {
        controller.cancelGroup(getCategory());
    }

    /** Перечитать текущее состояние источника (после включения/смены настроек). */
    protected void onRequestCurrentState() {
    }

    public void requestCurrentState() {
        if (!isRegistered()) return;
        try {
            onRequestCurrentState();
        } catch (Throwable t) {
            org.telegram.messenger.FileLog.e(t);
        }
    }

    @CallSuper
    protected void onDestroy() {
        unregister();
    }

    public void start(int accountNum) {
        this.account = accountNum;
        unregister();
        NotificationCenter.ObserversGroup acc = NotificationCenter.getInstance(accountNum).createWeakObserversGroup(receiver);
        NotificationCenter.ObserversGroup glob = NotificationCenter.getGlobalInstance().createWeakObserversGroup(receiver);
        accountGroup = acc;
        globalGroup = glob;
        onRegister(acc, glob);
    }

    public void restart(int accountNum) {
        onReset();
        start(accountNum);
    }

    public void unregister() {
        if (accountGroup != null) {
            accountGroup.removeAllObservers();
            accountGroup = null;
        }
        if (globalGroup != null) {
            globalGroup.removeAllObservers();
            globalGroup = null;
        }
    }

    public void destroy() {
        onReset();
        onDestroy();
    }

    /** Удобен для диагностики: сколько подписок сейчас активно. */
    public boolean isRegistered() {
        return accountGroup != null || globalGroup != null;
    }

    public boolean isActive() {
        return GhostIslandConfig.isCategoryEnabled(getCategory());
    }

    private final NotificationCenter.NotificationCenterDelegate receiver = new NotificationCenter.NotificationCenterDelegate() {
        @Override
        public void didReceivedNotification(int id, int accountNum, Object... args) {
            if (!isActive()) {
                return;
            }
            try {
                IslandAdapter.this.onNotification(id, accountNum, args);
            } catch (Throwable throwable) {
                org.telegram.messenger.FileLog.e(throwable);
            }
        }
    };

    protected void onNotification(int id, int accountNum, Object[] args) {
    }

    /** Тик раз в секунду для событий, которым нужно живое время. */
    public void onTick() {
    }
}
