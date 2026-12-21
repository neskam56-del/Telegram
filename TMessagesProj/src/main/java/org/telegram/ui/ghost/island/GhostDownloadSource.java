package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.DownloadsInfoBottomSheet;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ghost.design.GhostIconView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Пользовательские загрузки файлов из DownloadController/FileLoader. */
public class GhostDownloadSource extends IslandAdapter {

    private static final String KEY_PREFIX = "download:";

    private final HashMap<String, MessageObject> tracked = new HashMap<>();
    private final HashMap<String, long[]> speedState = new HashMap<>();
    private final HashMap<String, Long> totalsLoaded = new HashMap<>();
    private final HashMap<String, Long> totalsSize = new HashMap<>();

    public GhostDownloadSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "DownloadSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_DOWNLOAD;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup
                .add(NotificationCenter.onDownloadingFilesChanged)
                .add(NotificationCenter.fileLoadProgressChanged)
                .add(NotificationCenter.fileLoaded)
                .add(NotificationCenter.fileLoadFailed);
    }

    @Override
    protected void onRequestCurrentState() {
        syncDownloadingList();
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        if (id == NotificationCenter.onDownloadingFilesChanged) {
            syncDownloadingList();
        } else if (id == NotificationCenter.fileLoadProgressChanged) {
            if (args.length >= 3 && args[0] instanceof String) {
                String fileName = (String) args[0];
                long loaded = args[1] instanceof Number ? ((Number) args[1]).longValue() : 0L;
                long total = args[2] instanceof Number ? ((Number) args[2]).longValue() : 0L;
                onProgress(fileName, loaded, total);
            }
        } else if (id == NotificationCenter.fileLoaded || id == NotificationCenter.fileLoadFailed) {
            if (args.length >= 1 && args[0] instanceof String) {
                String fileName = (String) args[0];
                MessageObject object = tracked.get(fileName);
                if (object != null) {
                    finishDownload(fileName, object);
                }
            }
        }
    }

    private void syncDownloadingList() {
        try {
            DownloadController dc = DownloadController.getInstance(account);
            ArrayList<MessageObject> list = new ArrayList<>(dc.downloadingFiles);
            HashSet<String> alive = new HashSet<>();
            for (MessageObject object : list) {
                if (object == null || object.getDocument() == null) continue;
                String fileName = FileLoader.getAttachFileName(object.getDocument());
                if (TextUtils.isEmpty(fileName)) continue;
                alive.add(fileName);
                tracked.put(fileName, object);
                postFor(object, fileName, false);
            }
            ArrayList<String> stale = new ArrayList<>();
            for (Map.Entry<String, MessageObject> entry : tracked.entrySet()) {
                if (!alive.contains(entry.getKey())) {
                    stale.add(entry.getKey());
                }
            }
            for (String fileName : stale) {
                MessageObject object = tracked.remove(fileName);
                speedState.remove(fileName);
                totalsLoaded.remove(fileName);
                totalsSize.remove(fileName);
                if (object != null) {
                    controller.remove(eventKey(object));
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void onProgress(String fileName, long loaded, long total) {
        MessageObject object = tracked.get(fileName);
        if (object == null) {
            try {
                ArrayList<MessageObject> list = new ArrayList<>(DownloadController.getInstance(account).downloadingFiles);
                for (MessageObject item : list) {
                    if (item != null && item.getDocument() != null
                            && fileName.equals(FileLoader.getAttachFileName(item.getDocument()))) {
                        tracked.put(fileName, item);
                        object = item;
                        break;
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (object == null) {
            // Автозагрузка аватарок/превью/миниатюр игнорируется.
            return;
        }
        totalsLoaded.put(fileName, loaded);
        if (total > 0) totalsSize.put(fileName, total);
        updateSpeed(fileName, loaded);
        postFor(object, fileName, true);
    }

    private long updateSpeed(String fileName, long loaded) {
        long now = android.os.SystemClock.elapsedRealtime();
        long[] state = speedState.get(fileName);
        if (state == null) {
            state = new long[]{now, loaded, 0L};
            speedState.put(fileName, state);
            return 0L;
        }
        long dt = now - state[0];
        if (dt < 200L) {
            return state[2];
        }
        long delta = loaded - state[1];
        long instant = delta > 0 ? Math.round(delta * 1000d / dt) : 0L;
        long smoothed = state[2] == 0L ? instant : Math.round(state[2] * 0.65d + instant * 0.35d);
        state[0] = now;
        state[1] = loaded;
        state[2] = Math.max(0L, smoothed);
        return state[2];
    }

    private String eventKey(MessageObject object) {
        long docId = object.getDocument() != null ? object.getDocument().id : object.getId();
        return KEY_PREFIX + account + ":" + docId;
    }

    private void postFor(MessageObject object, String fileName, boolean fromProgress) {
        TLRPC.Document document = object.getDocument();
        if (document == null) return;
        long minBytes = GhostIslandConfig.minDownloadSizeMb * 1024L * 1024L;
        if (minBytes > 0 && document.size > 0 && document.size < minBytes) {
            controller.remove(eventKey(object));
            return;
        }
        long total = totalsSize.containsKey(fileName) && totalsSize.get(fileName) > 0
                ? totalsSize.get(fileName) : document.size;
        long loaded = totalsLoaded.containsKey(fileName) ? totalsLoaded.get(fileName) : 0L;
        if (loaded <= 0) {
            try {
                long[] progress = org.telegram.messenger.ImageLoader.getInstance().getFileProgressSizes(fileName);
                if (progress != null && progress.length >= 2) {
                    loaded = progress[0];
                    if (total <= 0) total = progress[1];
                    totalsLoaded.put(fileName, loaded);
                    if (total > 0) totalsSize.put(fileName, total);
                }
            } catch (Throwable ignore) {
            }
        }
        float progress = total > 0 ? Math.max(0f, Math.min(1f, loaded / (float) total)) : GhostIslandEvent.PROGRESS_NONE;
        boolean indeterminate = total <= 0;
        long speed = speedState.containsKey(fileName) ? speedState.get(fileName)[2] : 0L;
        long remainSeconds = speed > 0 && total > loaded ? (total - loaded) / speed : 0L;

        String fileNameDisplay = FileLoader.getDocumentFileName(document);
        if (TextUtils.isEmpty(fileNameDisplay)) fileNameDisplay = "Файл";
        StringBuilder details = new StringBuilder();
        if (GhostIslandConfig.showPercent && total > 0) {
            details.append(Math.round(progress * 100f)).append('%');
        } else if (indeterminate) {
            details.append("Загрузка");
        }
        if (GhostIslandConfig.showSpeed && speed > 0) {
            if (details.length() > 0) details.append(" · ");
            details.append(GhostIslandFormat.speed(speed));
        }
        if (total > 0) {
            if (details.length() > 0) details.append(" · ");
            details.append(GhostIslandFormat.size(loaded)).append(" / ").append(GhostIslandFormat.size(total));
        }
        if (GhostIslandConfig.showRemaining && remainSeconds > 0) {
            if (details.length() > 0) details.append(" · ");
            details.append(GhostIslandFormat.eta(remainSeconds));
        }

        GhostIslandEvent event = new GhostIslandEvent(eventKey(object), GhostIslandEvent.GROUP_DOWNLOAD);
        event.account = account;
        event.priority = 60;
        event.title = GhostIslandConfig.showFileNames ? fileNameDisplay : "Загрузка файла";
        event.subtitle = details.toString();
        event.icon = GhostIconView.Icon.DOWNLOAD;
        event.progress = progress;
        event.indeterminate = indeterminate;
        event.persistent = true;
        event.sensitive = true;

        final MessageObject target = object;
        final String fName = fileName;
        Runnable cancel = () -> cancelDownload(target, fName);
        Runnable open = () -> openDownloads();
        event.onOpen = open;
        event.onPrimary = cancel;
        event.addAction("download_cancel", GhostIconView.Icon.CLOSE, "Отменить",
                GhostIslandConfig.ACTION_CANCEL, cancel);
        event.addAction("download_open", GhostIconView.Icon.FOLDER, "Загрузки",
                GhostIslandConfig.ACTION_OPEN, open);
        controller.post(event);
    }

    private void cancelDownload(MessageObject object, String fileName) {
        try {
            TLRPC.Document document = object.getDocument();
            if (document != null) {
                FileLoader.getInstance(account).cancelLoadFile(document, true);
            }
            DownloadController.getInstance(account).onDownloadFail(object, 1);
        } catch (Throwable t) {
            FileLog.e(t);
        }
        finishDownload(fileName, object);
    }

    private void finishDownload(String fileName, MessageObject object) {
        tracked.remove(fileName);
        speedState.remove(fileName);
        totalsLoaded.remove(fileName);
        totalsSize.remove(fileName);
        controller.remove(eventKey(object));
    }

    private void openDownloads() {
        Activity activity = controller.getActivity();
        if (activity == null || activity.isFinishing()) return;
        try {
            if (LaunchActivity.getLastFragment() != null) {
                DownloadsInfoBottomSheet.show(activity, LaunchActivity.getLastFragment());
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    protected void onReset() {
        tracked.clear();
        speedState.clear();
        totalsLoaded.clear();
        totalsSize.clear();
        super.onReset();
    }
}
