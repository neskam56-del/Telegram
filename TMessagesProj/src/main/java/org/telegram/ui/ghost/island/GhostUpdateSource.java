package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.text.TextUtils;

import org.telegram.ghostgram.GhostConfig;
import org.telegram.ghostgram.update.GhostUpdate;
import org.telegram.ghostgram.update.GhostUpdateManager;
import org.telegram.ghostgram.ui.GhostUpdateDialog;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ghost.design.GhostIconView;

/** Существующий OTA-апдейтер Ghostgram: доступное обновление и скачивание APK. */
public class GhostUpdateSource extends IslandAdapter {

    private static final String KEY_UPDATE = "update:available";
    private static final String KEY_APK = "update:apk";

    private static int suppressInstallVersion;

    public GhostUpdateSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "UpdateSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_UPDATE;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        globalGroup
                .add(NotificationCenter.ghostUpdateStateChanged)
                .add(NotificationCenter.ghostUpdateDownloadProgress)
                .add(NotificationCenter.appUpdateAvailable);
    }

    @Override
    protected void onRequestCurrentState() {
        sync();
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        sync();
    }

    @Override
    public void onTick() {
        sync();
    }

    private void sync() {
        GhostUpdate update = GhostUpdateManager.getPending();
        int installed = GhostUpdateManager.installedVersionCode();
        int state = GhostUpdateManager.getState();

        if (state == GhostUpdateManager.UPDATE_STATE_DOWNLOADING
                || state == GhostUpdateManager.UPDATE_STATE_VERIFYING
                || state == GhostUpdateManager.UPDATE_STATE_READY
                || state == GhostUpdateManager.UPDATE_STATE_ERROR) {
            if (GhostIslandConfig.isCategoryEnabled(GhostIslandConfig.CAT_APK_DOWNLOAD)) {
                controller.remove(KEY_UPDATE);
                postApkEvent(update, state);
            } else {
                controller.remove(KEY_APK);
                if (update != null && update.versionCode > installed && !TextUtils.isEmpty(update.apkUrl)) {
                    postAvailableEvent(update, installed);
                }
            }
            return;
        }
        controller.remove(KEY_APK);

        if (update == null || update.versionCode <= installed || TextUtils.isEmpty(update.apkUrl)) {
            controller.remove(KEY_UPDATE);
            return;
        }
        if (update.versionCode == suppressInstallVersion) {
            controller.remove(KEY_UPDATE);
            return;
        }
        if (!update.mandatory && update.versionCode == GhostConfig.ignoredUpdateVersionCode) {
            controller.remove(KEY_UPDATE);
            return;
        }
        postAvailableEvent(update, installed);
    }

    private void postAvailableEvent(final GhostUpdate update, int installed) {
        GhostIslandEvent event = new GhostIslandEvent(KEY_UPDATE, GhostIslandEvent.GROUP_UPDATE);
        event.account = -1;
        event.priority = 30;
        event.title = "Доступна новая версия";
        String version = TextUtils.isEmpty(update.versionName) ? "?" : update.versionName;
        event.subtitle = "Ghostgram " + version + " (" + update.versionCode + ")";
        event.icon = GhostIconView.Icon.GHOST;
        event.persistent = true;
        event.sensitive = false;
        event.detailText = update.changelog;
        long size = GhostUpdateManager.getTotalBytes();
        if (size > 0) {
            event.subtitle = event.subtitle + " · " + GhostIslandFormat.size(size);
        }

        Runnable download = () -> {
            try {
                GhostUpdateDialog.startDownloadFlow(controller.getActivity(), false);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            sync();
        };
        Runnable later = () -> {
            try {
                GhostConfig.ignoredUpdateVersionCode = update.versionCode;
                GhostConfig.saveConfig();
            } catch (Throwable t) {
                FileLog.e(t);
            }
            controller.remove(KEY_UPDATE);
        };
        Runnable open = () -> {
            Activity activity = controller.getActivity();
            if (activity == null || activity.isFinishing()) return;
            try {
                if (!TextUtils.isEmpty(update.apkUrl)) {
                    Browser.openUrl(activity, update.apkUrl);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };

        event.onPrimary = download;
        event.onOpen = open;
        event.addAction("update_download", GhostIconView.Icon.DOWNLOAD, "Скачать",
                GhostIslandConfig.ACTION_PRIMARY, download);
        if (!update.mandatory) {
            event.addAction("update_later", GhostIconView.Icon.CLOCK, "Позже",
                    GhostIslandConfig.ACTION_DISMISS, later);
        }
        event.addAction("update_open", GhostIconView.Icon.LINK, "Открыть",
                GhostIslandConfig.ACTION_OPEN, open);
        controller.post(event);
    }

    private void postApkEvent(final GhostUpdate update, int state) {
        float progress = GhostUpdateManager.getProgress();
        long downloaded = GhostUpdateManager.getDownloadedBytes();
        long total = GhostUpdateManager.getTotalBytes();
        long speed = GhostUpdateManager.getDownloadSpeed();
        boolean ready = state == GhostUpdateManager.UPDATE_STATE_READY;
        boolean error = state == GhostUpdateManager.UPDATE_STATE_ERROR;
        boolean verifying = state == GhostUpdateManager.UPDATE_STATE_VERIFYING;

        GhostIslandEvent event = new GhostIslandEvent(KEY_APK, GhostIslandEvent.GROUP_APK_DOWNLOAD);
        event.account = -1;
        event.priority = 60;
        event.icon = ready ? GhostIconView.Icon.CHECK : (error ? GhostIconView.Icon.ALERT : GhostIconView.Icon.DOWNLOAD);
        event.progress = ready ? 1f : Math.max(0f, Math.min(1f, progress));
        event.indeterminate = verifying || (!ready && !error && total <= 0);
        event.persistent = true;

        if (ready) {
            event.title = "Обновление готово";
            event.subtitle = "Проверка SHA-256 пройдена · можно установить"
                    + (total > 0 ? " · " + GhostIslandFormat.size(total) : "");
        } else if (verifying) {
            event.title = "Проверка обновления";
            event.subtitle = "Проверка целостности SHA-256…";
            event.detailText = update != null && !TextUtils.isEmpty(update.changelog) ? update.changelog : "";
        } else if (error) {
            event.title = "Ошибка обновления";
            String err = GhostUpdateManager.getError();
            event.subtitle = TextUtils.isEmpty(err) ? "Не удалось скачать APK" : err;
        } else {
            event.title = update != null && !TextUtils.isEmpty(update.versionName)
                    ? "Скачивание " + update.versionName : "Скачивание обновления";
            StringBuilder details = new StringBuilder();
            if (GhostIslandConfig.showPercent) {
                details.append(Math.round(progress * 100f)).append('%');
            }
            if (GhostIslandConfig.showSpeed && speed > 0) {
                if (details.length() > 0) details.append(" · ");
                details.append(GhostIslandFormat.speed(speed));
            }
            if (total > 0) {
                if (details.length() > 0) details.append(" · ");
                details.append(GhostIslandFormat.size(downloaded))
                        .append(" / ").append(GhostIslandFormat.size(total));
            }
            if (GhostIslandConfig.showRemaining && speed > 0 && total > downloaded) {
                if (details.length() > 0) details.append(" · ");
                details.append(GhostIslandFormat.eta((total - downloaded) / speed));
            }
            event.subtitle = details.length() == 0 ? "Загрузка…" : details.toString();
        }

        Runnable cancel = () -> {
            GhostUpdateManager.cancelDownload();
            sync();
        };
        Runnable retry = () -> {
            GhostUpdateManager.deleteDownloadedFile();
            GhostUpdateDialog.startDownloadFlow(controller.getActivity(), false);
            sync();
        };
        Runnable install = () -> {
            Activity activity = controller.getActivity();
            try {
                boolean ok = GhostUpdateManager.install(activity);
                if (ok && update != null) {
                    suppressInstallVersion = update.versionCode;
                    controller.remove(KEY_APK);
                    controller.remove(KEY_UPDATE);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            sync();
        };
        Runnable dismiss = () -> {
            GhostUpdateManager.deleteDownloadedFile();
            controller.remove(KEY_APK);
        };

        if (ready) {
            event.onOpen = install;
            event.onPrimary = install;
            event.addAction("apk_install", GhostIconView.Icon.CHECK, "Установить",
                    GhostIslandConfig.ACTION_INSTALL, install);
            event.addAction("apk_delete", GhostIconView.Icon.CLOSE, "Удалить",
                    GhostIslandConfig.ACTION_CANCEL, dismiss);
        } else if (error) {
            event.onPrimary = retry;
            event.addAction("apk_retry", GhostIconView.Icon.REFRESH, "Повторить",
                    GhostIslandConfig.ACTION_PRIMARY, retry);
            event.addAction("apk_close", GhostIconView.Icon.CLOSE, "Закрыть",
                    GhostIslandConfig.ACTION_CANCEL, dismiss);
        } else {
            event.onPrimary = cancel;
            event.addAction("apk_cancel", GhostIconView.Icon.CLOSE, "Отменить",
                    GhostIslandConfig.ACTION_CANCEL, cancel);
        }
        controller.post(event);
    }

    @Override
    public boolean isActive() {
        return GhostIslandConfig.isCategoryEnabled(GhostIslandConfig.CAT_UPDATE)
                || GhostIslandConfig.isCategoryEnabled(GhostIslandConfig.CAT_APK_DOWNLOAD);
    }

    @Override
    protected void onReset() {
        controller.remove(KEY_APK);
        // suppressInstallVersion намеренно сохраняется между переподключениями адаптера:
        // после запуска установщика не показываем то же обновление снова.
        super.onReset();
    }
}
