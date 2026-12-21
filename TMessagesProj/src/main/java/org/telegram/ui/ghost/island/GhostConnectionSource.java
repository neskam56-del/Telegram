package org.telegram.ui.ghost.island;

import android.os.Handler;
import android.os.Looper;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.ghost.design.GhostIconView;

/** Состояние соединения из ConnectionsManager без вмешательства в сеть. */
public class GhostConnectionSource extends IslandAdapter {

    private static final String KEY = "connection:";
    private static final long SHOW_DELAY_MS = 2200L;
    private static final long RESTORED_MS = 1700L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean pendingShow;
    private boolean shown;
    private boolean restoredVisible;
    private int pendingToken;

    private final Runnable showRunnable = () -> {
        pendingShow = false;
        ConnectionsManager cm = ConnectionsManager.getInstance(account);
        int state = cm.getConnectionState();
        if (state == ConnectionsManager.ConnectionStateConnected
                || state == ConnectionsManager.ConnectionStateUpdating) {
            return;
        }
        postState(state, false);
    };

    private final Runnable hideRestoredRunnable = () -> {
        if (restoredVisible) {
            restoredVisible = false;
            controller.remove(KEY + account);
        }
    };

    public GhostConnectionSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "ConnectionSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_CONNECTION;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup.add(NotificationCenter.didUpdateConnectionState);
        globalGroup.add(NotificationCenter.proxySettingsChanged);
    }

    @Override
    protected void onRequestCurrentState() {
        sync(true);
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        sync(false);
    }

    @Override
    public void onTick() {
        sync(false);
    }

    private void sync(boolean initial) {
        ConnectionsManager cm;
        try {
            cm = ConnectionsManager.getInstance(account);
        } catch (Throwable t) {
            return;
        }
        int state = cm.getConnectionState();
        boolean connected = state == ConnectionsManager.ConnectionStateConnected
                || state == ConnectionsManager.ConnectionStateUpdating;
        if (connected) {
            handler.removeCallbacks(showRunnable);
            pendingShow = false;
            if (shown) {
                shown = false;
                // Показываем короткий зелёный индикатор восстановления.
                restoredVisible = true;
                postState(state, true);
                handler.removeCallbacks(hideRestoredRunnable);
                handler.postDelayed(hideRestoredRunnable, RESTORED_MS);
            }
            return;
        }
        if (restoredVisible) {
            restoredVisible = false;
            handler.removeCallbacks(hideRestoredRunnable);
            controller.remove(KEY + account);
        }
        if (initial) {
            // Не показываем состояние сразу после запуска: ждём стабильного отсутствия сети.
            controller.remove(KEY + account);
            return;
        }
        if (!pendingShow && !shown) {
            pendingShow = true;
            final int token = ++pendingToken;
            handler.removeCallbacks(showRunnable);
            handler.postDelayed(showRunnable, SHOW_DELAY_MS);
        } else if (shown) {
            postState(state, false);
        }
    }

    private void postState(int state, boolean restored) {
        String text;
        GhostIconView.Icon icon;
        if (restored) {
            text = "Соединение восстановлено";
            icon = GhostIconView.Icon.ONLINE;
        } else {
            switch (state) {
                case ConnectionsManager.ConnectionStateWaitingForNetwork:
                    text = "Ожидание сети";
                    icon = GhostIconView.Icon.WIFI;
                    break;
                case ConnectionsManager.ConnectionStateConnectingToProxy:
                    text = "Подключение через прокси";
                    icon = GhostIconView.Icon.LINK;
                    break;
                case ConnectionsManager.ConnectionStateConnecting:
                    if (SharedConfig.isProxyEnabled()) {
                        text = "Подключение через прокси";
                        icon = GhostIconView.Icon.LINK;
                    } else {
                        text = "Подключение…";
                        icon = GhostIconView.Icon.REFRESH;
                    }
                    break;
                default:
                    text = "Подключение…";
                    icon = GhostIconView.Icon.WIFI;
                    break;
            }
        }
        GhostIslandEvent event = new GhostIslandEvent(KEY + account, GhostIslandEvent.GROUP_CONNECTION);
        event.account = account;
        event.priority = 50;
        event.title = "Соединение";
        event.subtitle = text;
        event.icon = icon;
        event.persistent = !restored;
        event.accentColor = restored ? 0xFF54DCA0 : 0xFFF2BE78;
        event.showEqualizer = false;
        event.addAction("connection_settings", GhostIconView.Icon.SETTINGS, "Прокси",
                GhostIslandConfig.ACTION_OPEN, () -> {
                    try {
                        if (org.telegram.ui.LaunchActivity.instance != null) {
                            org.telegram.ui.LaunchActivity.instance.presentFragment(new org.telegram.ui.ProxyListActivity());
                        }
                    } catch (Throwable ignore) {
                    }
                });
        controller.post(event);
        shown = !restored;
    }

    @Override
    protected void onReset() {
        handler.removeCallbacks(showRunnable);
        handler.removeCallbacks(hideRestoredRunnable);
        pendingShow = false;
        shown = false;
        restoredVisible = false;
        super.onReset();
    }
}
