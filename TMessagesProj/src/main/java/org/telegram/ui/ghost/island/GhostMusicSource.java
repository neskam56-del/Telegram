package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.graphics.Bitmap;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.ui.Components.AudioPlayerAlert;
import org.telegram.ui.ghost.design.GhostIconView;

/** Музыка из настоящего MediaController Telegram. */
public class GhostMusicSource extends IslandAdapter {

    private static final String KEY_PREFIX = "music:";
    private static long lastPlayerOpenTime;

    private MessageObject lastMessage;
    private Bitmap lastCover;
    private long lastPostTime;

    public GhostMusicSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "MusicSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_MUSIC;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup
                .add(NotificationCenter.messagePlayingDidReset)
                .add(NotificationCenter.messagePlayingPlayStateChanged)
                .add(NotificationCenter.messagePlayingDidStart)
                .add(NotificationCenter.messagePlayingProgressDidChanged)
                .add(NotificationCenter.messagePlayingDidSeek)
                .add(NotificationCenter.messagePlayingSpeedChanged)
                .add(NotificationCenter.fileLoaded);
        globalGroup.add(NotificationCenter.playerDidStartPlaying);
    }

    @Override
    protected void onRequestCurrentState() {
        syncCurrent(true);
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            syncCurrent(false);
            return;
        }
        syncCurrent(true);
    }

    @Override
    public void onTick() {
        syncCurrent(false);
    }

    private void syncCurrent(boolean force) {
        MediaController media = MediaController.getInstance();
        MessageObject playing;
        try {
            playing = media.getPlayingMessageObject();
        } catch (Throwable t) {
            FileLog.e(t);
            return;
        }
        if (playing == null || !playing.isMusic() || playing.currentAccount != account) {
            if (lastMessage != null) {
                lastMessage = null;
                lastCover = null;
                controller.remove(KEY_PREFIX + account);
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (!force && now - lastPostTime < 120L) {
            return;
        }
        lastPostTime = now;
        Bitmap cover = null;
        try {
            AudioInfo audioInfo = media.getAudioInfo();
            if (audioInfo != null) {
                cover = audioInfo.getCover();
            }
        } catch (Throwable ignore) {
        }
        if (cover != null && cover.isRecycled()) cover = null;
        if (cover == null && lastMessage == playing) {
            cover = lastCover;
        }
        if (cover != null) {
            lastCover = cover;
        } else if (lastMessage != playing) {
            lastCover = null;
        }
        lastMessage = playing;

        boolean paused = media.isMessagePaused();
        long duration = media.getDuration();
        if (duration <= 0) duration = Math.round(playing.getDuration() * 1000d);
        long position = media.getProgressMs(playing);
        if (position < 0) position = Math.max(0, (long) (playing.audioProgress * duration));
        float progress = duration > 0 ? Math.max(0f, Math.min(1f, position / (float) duration)) : 0f;

        final MessageObject target = playing;
        String title = playing.getMusicTitle();
        String author = playing.getMusicAuthor();
        if (TextUtils.isEmpty(title)) title = "Музыка";
        if (TextUtils.isEmpty(author)) author = "Аудио";

        GhostIslandEvent event = new GhostIslandEvent(KEY_PREFIX + account, GhostIslandEvent.GROUP_MUSIC);
        event.account = account;
        event.priority = 80;
        event.title = title;
        event.subtitle = author;
        event.icon = GhostIconView.Icon.MUSIC;
        event.avatar = cover;
        event.progress = progress;
        event.elapsedText = GhostIslandFormat.duration(position) + " / " + GhostIslandFormat.duration(duration);
        event.detailText = GhostIslandFormat.duration(position) + " / -" + GhostIslandFormat.duration(Math.max(0L, duration - position));
        event.playing = !paused;
        event.mediaDurationMs = duration;
        event.showEqualizer = true;
        event.sensitive = true;
        event.persistent = true;

        Runnable toggle = () -> {
            try {
                MediaController mc = MediaController.getInstance();
                MessageObject current = mc.getPlayingMessageObject();
                if (current == null) return;
                if (mc.isMessagePaused()) {
                    mc.playMessage(current);
                } else {
                    mc.pauseMessage(current);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable prev = () -> {
            try {
                MediaController.getInstance().playPreviousMessage();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable next = () -> {
            try {
                MediaController.getInstance().playNextMessage();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable open = () -> openPlayer(target);
        event.onPrimary = toggle;
        event.onOpen = open;
        event.onSeek = value -> {
            try {
                MediaController mc = MediaController.getInstance();
                MessageObject current = mc.getPlayingMessageObject();
                if (current != target || current.currentAccount != account) return;
                long currentDuration = mc.getDuration();
                if (currentDuration <= 0) currentDuration = Math.round(current.getDuration() * 1000d);
                if (currentDuration > 0) {
                    long positionMs = Math.max(0L, Math.min(currentDuration, Math.round(value * currentDuration)));
                    mc.seekToProgressMs(current, positionMs);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };

        event.addControl("music_prev", GhostIconView.Icon.PREV, "Предыдущий трек",
                GhostIslandConfig.ACTION_SKIP_BACK, prev);
        event.addControl("music_toggle", paused ? GhostIconView.Icon.PLAY : GhostIconView.Icon.PAUSE,
                paused ? "Воспроизвести" : "Пауза",
                GhostIslandConfig.ACTION_PRIMARY, toggle, paused);
        event.addControl("music_next", GhostIconView.Icon.NEXT, "Следующий трек",
                GhostIslandConfig.ACTION_SKIP, next);
        event.addAction("music_player", GhostIconView.Icon.MUSIC, "Плеер",
                GhostIslandConfig.ACTION_OPEN, open);

        controller.post(event);
    }

    private void openPlayer(@Nullable MessageObject target) {
        if (target == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPlayerOpenTime < 800L) return;
        lastPlayerOpenTime = now;
        Activity activity = controller.getActivity();
        if (activity == null || activity.isFinishing()) return;
        AndroidUtilities.runOnUIThread(() -> {
            try {
                new AudioPlayerAlert(activity, null).show();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    @Override
    protected void onReset() {
        lastMessage = null;
        lastCover = null;
        super.onReset();
    }
}
