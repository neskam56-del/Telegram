package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.text.TextUtils;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ghost.design.GhostIconView;

import java.util.ArrayList;
import java.util.HashMap;

/** Отправка файлов и видео на сервер (SendMessagesHelper delayed uploads). */
public class GhostUploadSource extends IslandAdapter {

    private static final String KEY_PREFIX = "upload:";

    private final HashMap<String, SendMessagesHelper.IslandUploadInfo> tracked = new HashMap<>();
    private final HashMap<String, long[]> progressState = new HashMap<>();

    public GhostUploadSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "UploadSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_UPLOAD;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup
                .add(NotificationCenter.fileUploadProgressChanged)
                .add(NotificationCenter.fileUploaded)
                .add(NotificationCenter.fileUploadFailed)
                .add(NotificationCenter.sendingMessagesChanged);
    }

    @Override
    protected void onRequestCurrentState() {
        syncUploads();
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        if (id == NotificationCenter.fileUploadProgressChanged) {
            if (args.length >= 4 && args[0] instanceof String) {
                String location = (String) args[0];
                long loaded = args[1] instanceof Number ? ((Number) args[1]).longValue() : 0L;
                long total = args[2] instanceof Number ? ((Number) args[2]).longValue() : 0L;
                onProgress(location, loaded, total);
            }
        } else {
            syncUploads();
        }
    }

    private String eventKey(SendMessagesHelper.IslandUploadInfo info) {
        return KEY_PREFIX + account + ":" + info.key;
    }

    private void syncUploads() {
        try {
            ArrayList<SendMessagesHelper.IslandUploadInfo> list =
                    SendMessagesHelper.getInstance(account).getIslandUploads();
            HashMap<String, SendMessagesHelper.IslandUploadInfo> alive = new HashMap<>();
            for (SendMessagesHelper.IslandUploadInfo info : list) {
                if (info == null || info.messageObject == null) continue;
                String key = eventKey(info);
                alive.put(key, info);
                tracked.put(key, info);
                postFor(info, key, false);
            }
            ArrayList<String> stale = new ArrayList<>();
            for (String key : tracked.keySet()) {
                if (!alive.containsKey(key)) stale.add(key);
            }
            for (String key : stale) {
                tracked.remove(key);
                progressState.remove(key);
                controller.remove(key);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void onProgress(String location, long loaded, long total) {
        if (loaded < 0 || total < 0) return;
        SendMessagesHelper.IslandUploadInfo info = null;
        String key = null;
        try {
            SendMessagesHelper.IslandUploadInfo found = SendMessagesHelper.getInstance(account).findIslandUpload(location);
            if (found == null) return;
            key = eventKey(found);
            info = tracked.get(key);
            if (info == null) {
                tracked.put(key, found);
                info = found;
            }
        } catch (Throwable t) {
            FileLog.e(t);
            return;
        }
        if (info == null || key == null) return;
        long[] state = progressState.get(key);
        long now = android.os.SystemClock.elapsedRealtime();
        if (state == null) {
            state = new long[]{now, loaded, Math.max(total, info.totalSize), 0L};
            progressState.put(key, state);
        } else {
            long dt = now - state[0];
            if (dt >= 200L) {
                long delta = loaded - state[1];
                long instant = delta > 0 ? Math.round(delta * 1000d / dt) : 0L;
                long smoothed = state[3] == 0L ? instant : Math.round(state[3] * 0.65d + instant * 0.35d);
                state[0] = now;
                state[1] = loaded;
                state[3] = Math.max(0L, smoothed);
            }
            if (total > 0) state[2] = total;
        }
        postFor(info, key, true);
    }

    private void postFor(SendMessagesHelper.IslandUploadInfo info, String key, boolean fromProgress) {
        long loaded = 0L;
        long total = info.totalSize;
        long speed = 0L;
        long[] state = progressState.get(key);
        if (state != null) {
            loaded = state[1];
            if (state[2] > 0) total = state[2];
            speed = state[3];
        }
        float progress = total > 0 ? Math.max(0f, Math.min(1f, loaded / (float) total)) : GhostIslandEvent.PROGRESS_NONE;
        boolean indeterminate = total <= 0;
        long remainSeconds = speed > 0 && total > loaded ? (total - loaded) / speed : 0L;

        String chatName = "";
        try {
            chatName = MessagesController.getInstance(account).getPeerName(info.dialogId);
        } catch (Throwable ignore) {
        }
        if (TextUtils.isEmpty(chatName)) chatName = "Отправка в чат";

        StringBuilder details = new StringBuilder();
        details.append(chatName);
        if (GhostIslandConfig.showPercent && total > 0) {
            details.append(" · ").append(Math.round(progress * 100f)).append('%');
        }
        if (GhostIslandConfig.showSpeed && speed > 0) {
            details.append(" · ").append(GhostIslandFormat.speed(speed));
        }
        if (total > 0) {
            details.append(" · ").append(GhostIslandFormat.size(loaded))
                    .append(" / ").append(GhostIslandFormat.size(total));
        }
        if (GhostIslandConfig.showRemaining && remainSeconds > 0) {
            details.append(" · ").append(GhostIslandFormat.eta(remainSeconds));
        }

        GhostIslandEvent event = new GhostIslandEvent(key, GhostIslandEvent.GROUP_UPLOAD);
        event.account = account;
        event.priority = 70;
        event.title = GhostIslandConfig.showFileNames
                ? (TextUtils.isEmpty(info.fileName) ? "Отправка файла" : info.fileName)
                : (info.video ? "Отправка видео" : "Отправка файла");
        event.subtitle = details.toString();
        event.icon = info.video ? GhostIconView.Icon.VIDEO : GhostIconView.Icon.UPLOAD;
        event.progress = progress;
        event.indeterminate = indeterminate;
        event.persistent = true;
        event.sensitive = true;

        final SendMessagesHelper.IslandUploadInfo target = info;
        Runnable cancel = () -> cancelUpload(target);
        Runnable open = () -> openChat(target);
        event.onOpen = open;
        event.onPrimary = cancel;
        event.addAction("upload_cancel", GhostIconView.Icon.CLOSE, "Отменить",
                GhostIslandConfig.ACTION_CANCEL, cancel);
        event.addAction("upload_open", GhostIconView.Icon.CHAT, "Открыть чат",
                GhostIslandConfig.ACTION_OPEN, open);
        controller.post(event);
    }

    private void cancelUpload(SendMessagesHelper.IslandUploadInfo info) {
        if (info == null || info.messageObject == null) return;
        try {
            SendMessagesHelper.getInstance(account).cancelSendingMessage(info.messageObject);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void openChat(SendMessagesHelper.IslandUploadInfo info) {
        if (info == null) return;
        Activity activity = controller.getActivity();
        if (activity == null || activity.isFinishing()) return;
        try {
            if (LaunchActivity.instance != null) {
                LaunchActivity.instance.presentFragment(ChatActivity.of(info.dialogId, info.messageObject.getId()));
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    protected void onReset() {
        tracked.clear();
        progressState.clear();
        super.onReset();
    }
}
