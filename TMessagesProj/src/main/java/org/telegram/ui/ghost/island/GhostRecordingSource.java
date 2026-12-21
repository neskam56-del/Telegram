package org.telegram.ui.ghost.island;

import android.text.TextUtils;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ghost.design.GhostIconView;

/** Запись голосового сообщения через настоящий MediaController. */
public class GhostRecordingSource extends IslandAdapter {

    private static final String KEY_PREFIX = "recording:";

    private int guid = -1;
    private boolean active;
    private float amplitude;
    private long lastPostTime;

    public GhostRecordingSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "RecordingSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_RECORDING;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup
                .add(NotificationCenter.recordStarted)
                .add(NotificationCenter.recordProgressChanged)
                .add(NotificationCenter.recordStopped)
                .add(NotificationCenter.recordPaused)
                .add(NotificationCenter.recordResumed)
                .add(NotificationCenter.recordStartError)
                .add(NotificationCenter.audioDidSent)
                .add(NotificationCenter.audioRecordTooShort);
    }

    @Override
    protected void onRequestCurrentState() {
        MediaController mc = MediaController.getInstance();
        if ((mc.isRecordingAudio() || mc.isRecordingPaused()) && mc.getRecordingAccount() == account) {
            guid = mc.getRecordingGuid();
            active = true;
            postEvent(false);
        } else {
            clear();
        }
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        if (id == NotificationCenter.recordStarted) {
            if (args.length > 0 && args[0] instanceof Number) {
                guid = ((Number) args[0]).intValue();
            }
            active = true;
            amplitude = 0f;
            postEvent(false);
        } else if (id == NotificationCenter.recordProgressChanged) {
            if (args.length > 1 && args[1] instanceof Number) {
                float raw = ((Number) args[1]).floatValue();
                amplitude = Math.max(0f, Math.min(1f, raw / 1800f));
            }
            if (!active) {
                MediaController mc = MediaController.getInstance();
                if (mc.isRecordingAudio()) {
                    active = true;
                    if (guid < 0) guid = mc.getRecordingGuid();
                }
            }
            if (active) postEvent(true);
        } else if (id == NotificationCenter.recordPaused || id == NotificationCenter.recordResumed
                || id == NotificationCenter.recordStopped || id == NotificationCenter.audioDidSent
                || id == NotificationCenter.audioRecordTooShort) {
            if (id == NotificationCenter.recordStopped && args.length > 1 && args[1] instanceof Number
                    && ((Number) args[1]).intValue() == 0) {
                // send == 0: отмена/слишком короткая запись
                clear();
                return;
            }
            MediaController mc = MediaController.getInstance();
            if (mc.isRecordingAudio() || mc.isRecordingPaused()) {
                postEvent(false);
            } else {
                clear();
            }
        } else if (id == NotificationCenter.recordStartError) {
            clear();
        }
    }

    @Override
    public void onTick() {
        if (active) {
            postEvent(false);
        }
    }

    private void postEvent(boolean throttle) {
        MediaController mc = MediaController.getInstance();
        if ((!mc.isRecordingAudio() && !mc.isRecordingPaused()) || mc.getRecordingAccount() != account) {
            if (active) clear();
            return;
        }
        long now = System.currentTimeMillis();
        if (throttle && now - lastPostTime < 90L) {
            return;
        }
        lastPostTime = now;
        if (guid < 0) guid = mc.getRecordingGuid();
        boolean paused = mc.isRecordingPaused();
        long duration = Math.max(0L, mc.recordTimeCount);
        String status = paused ? "Пауза" : "Идёт запись";

        GhostIslandEvent event = new GhostIslandEvent(KEY_PREFIX + account + ":" + guid,
                GhostIslandEvent.GROUP_RECORDING);
        event.account = account;
        event.priority = 95;
        event.title = "Голосовое сообщение";
        event.subtitle = status;
        event.icon = GhostIconView.Icon.MIC;
        event.elapsedText = GhostIslandFormat.duration(duration);
        event.showEqualizer = true;
        event.audioLevel = paused ? 0f : amplitude;
        event.playing = !paused;
        event.persistent = true;
        event.forceExpand = GhostIslandConfig.autoExpandOnCritical;
        event.sensitive = true;

        final int activeGuid = guid;
        Runnable pause = () -> {
            if (!isActiveRecording(activeGuid)) return;
            try {
                MediaController.getInstance().toggleRecordingPause(false);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            postEvent(false);
        };
        Runnable send = () -> {
            if (!isActiveRecording(activeGuid)) return;
            try {
                MediaController.getInstance().stopRecording(2, false, 0, false, 0);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable cancel = () -> {
            if (!isActiveRecording(activeGuid)) return;
            try {
                MediaController.getInstance().stopRecording(0, false, 0, false, 0);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable open = () -> {
            try {
                long dialogId = MediaController.getInstance().getRecordingDialogId();
                if (dialogId != 0 && LaunchActivity.instance != null) {
                    LaunchActivity.instance.presentFragment(ChatActivity.of(dialogId));
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        event.onOpen = open;
        event.onPrimary = send;

        event.addControl("rec_pause", paused ? GhostIconView.Icon.PLAY : GhostIconView.Icon.PAUSE,
                paused ? "Продолжить запись" : "Пауза записи",
                GhostIslandConfig.ACTION_PAUSE_RECORD, pause, paused);
        event.addControl("rec_cancel", GhostIconView.Icon.CLOSE, "Отменить запись",
                GhostIslandConfig.ACTION_CANCEL, cancel);
        event.addControl("rec_send", GhostIconView.Icon.CHECK, "Отправить",
                GhostIslandConfig.ACTION_PRIMARY, send);
        event.addAction("rec_cancel", GhostIconView.Icon.CLOSE, "Отменить",
                GhostIslandConfig.ACTION_CANCEL, cancel);
        event.addAction("rec_send", GhostIconView.Icon.CHECK, "Отправить",
                GhostIslandConfig.ACTION_PRIMARY, send);
        event.addAction("rec_open", GhostIconView.Icon.CHAT, "Открыть чат",
                GhostIslandConfig.ACTION_OPEN, open);

        controller.post(event);
    }

    private boolean isActiveRecording(int expectedGuid) {
        MediaController mc = MediaController.getInstance();
        return mc.getRecordingAccount() == account && mc.getRecordingGuid() == expectedGuid
                && (mc.isRecordingAudio() || mc.isRecordingPaused());
    }

    private void clear() {
        active = false;
        guid = -1;
        amplitude = 0f;
        controller.cancelGroup(GhostIslandEvent.GROUP_RECORDING);
    }

    @Override
    protected void onReset() {
        active = false;
        guid = -1;
        amplitude = 0f;
        super.onReset();
    }
}
