package org.telegram.ui.ghost.island;

import android.app.Activity;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.VoIPFragment;
import org.telegram.ui.ghost.design.GhostIconView;

/** Активный VoIP-звонок из существующего VoIPService. */
public class GhostCallSource extends IslandAdapter {

    private static final String KEY_PREFIX = "call:";

    private GhostIslandEvent current;
    private long lastAmplitudePost;

    public GhostCallSource(GhostIslandController controller) {
        super(controller);
    }

    @Override
    public String getName() {
        return "CallSource";
    }

    @Override
    public int getCategory() {
        return GhostIslandConfig.CAT_CALL;
    }

    @Override
    protected void onRegister(NotificationCenter.ObserversGroup accountGroup, NotificationCenter.ObserversGroup globalGroup) {
        accountGroup.add(NotificationCenter.voipServiceCreated);
        globalGroup
                .add(NotificationCenter.didStartedCall)
                .add(NotificationCenter.didEndCall)
                .add(NotificationCenter.webRtcMicAmplitudeEvent)
                .add(NotificationCenter.voipServiceCreated);
    }

    @Override
    protected void onRequestCurrentState() {
        syncCall();
    }

    @Override
    protected void onNotification(int id, int accountNum, Object[] args) {
        if (id == NotificationCenter.webRtcMicAmplitudeEvent) {
            if (current != null && args.length > 0 && args[0] instanceof Number) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastAmplitudePost >= 100L) {
                    lastAmplitudePost = now;
                    float level = ((Number) args[0]).floatValue();
                    current.audioLevel = Math.max(0f, Math.min(1f, level));
                    controller.post(current.copy());
                }
            }
            return;
        }
        syncCall();
    }

    @Override
    public void onTick() {
        syncCall();
    }

    private void syncCall() {
        VoIPService service = VoIPService.getSharedInstance();
        if (service == null) {
            clear();
            return;
        }
        int state = service.getCallState();
        if (state == VoIPService.STATE_ENDED || state == VoIPService.STATE_FAILED
                || state == VoIPService.STATE_HANGING_UP) {
            clear();
            return;
        }
        boolean muted = service.isMicMute();
        boolean speaker = service.isSpeakerphoneOn();
        long durationMs = service.getCallDuration();
        boolean established = state == VoIPService.STATE_ESTABLISHED;
        String status;
        switch (state) {
            case VoIPService.STATE_WAITING_INCOMING:
            case VoIPService.STATE_RINGING:
                status = service.isOutgoing() ? "Исходящий вызов…" : "Входящий звонок";
                break;
            case VoIPService.STATE_RECONNECTING:
                status = "Переподключение…";
                break;
            case VoIPService.STATE_ESTABLISHED:
                status = "Звонок";
                break;
            default:
                status = "Соединение…";
                break;
        }

        TLRPC.User user = service.getUser();
        TLRPC.Chat chat = service.getChat();
        Object avatarEntity = user != null ? user : chat;
        String title;
        if (user != null) {
            title = ContactsController.formatName(user.first_name, user.last_name);
        } else if (chat != null) {
            title = chat.title;
        } else {
            title = "Звонок";
        }
        if (TextUtils.isEmpty(title)) title = "Звонок";

        GhostIslandEvent event = new GhostIslandEvent(KEY_PREFIX + account, GhostIslandEvent.GROUP_CALL);
        event.account = account;
        event.priority = 100;
        event.title = title;
        event.subtitle = muted ? status + " · микрофон выключен" : status;
        event.icon = GhostIconView.Icon.PHONE;
        event.avatarEntity = avatarEntity;
        event.elapsedText = established ? GhostIslandFormat.duration(durationMs) : status;
        event.showEqualizer = true;
        event.sensitive = true;
        event.persistent = true;
        event.forceExpand = GhostIslandConfig.autoExpandOnCritical;
        event.audioLevel = current != null ? current.audioLevel : -1f;

        Runnable muteAction = () -> {
            try {
                VoIPService s = VoIPService.getSharedInstance();
                if (s != null) {
                    s.setMicMute(!s.isMicMute(), false, true);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            syncCall();
        };
        Runnable speakerAction = () -> {
            try {
                VoIPService s = VoIPService.getSharedInstance();
                if (s != null) {
                    s.setAudioRoute(s.isSpeakerphoneOn()
                            ? VoIPService.AUDIO_ROUTE_EARPIECE
                            : VoIPService.AUDIO_ROUTE_SPEAKER);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            syncCall();
        };
        Runnable endAction = () -> {
            try {
                VoIPService s = VoIPService.getSharedInstance();
                if (s != null) {
                    s.hangUp(0, null);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        };
        Runnable openAction = () -> {
            Activity activity = controller.getActivity();
            if (activity == null || activity.isFinishing()) return;
            if (VoIPFragment.getInstance() == null) {
                try {
                    VoIPFragment.show(activity, account);
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
        };
        event.onOpen = openAction;
        event.onPrimary = openAction;

        event.addControl("call_mute", muted ? GhostIconView.Icon.MIC_OFF : GhostIconView.Icon.MIC,
                muted ? "Включить микрофон" : "Выключить микрофон",
                GhostIslandConfig.ACTION_MUTE, muteAction, muted);
        event.addControl("call_speaker", GhostIconView.Icon.SPEAKER, "Динамик",
                GhostIslandConfig.ACTION_SPEAKER, speakerAction, speaker);
        event.addControl("call_end", GhostIconView.Icon.PHONE_OFF, "Завершить звонок",
                GhostIslandConfig.ACTION_END_CALL, endAction);

        event.addAction("call_open", GhostIconView.Icon.PHONE, "Открыть звонок",
                GhostIslandConfig.ACTION_OPEN, openAction);
        event.addAction("call_mute", muted ? GhostIconView.Icon.MIC : GhostIconView.Icon.MIC_OFF,
                muted ? "Вкл. микрофон" : "Выкл. микрофон",
                GhostIslandConfig.ACTION_MUTE, muteAction);
        event.addAction("call_speaker", GhostIconView.Icon.SPEAKER, "Динамик",
                GhostIslandConfig.ACTION_SPEAKER, speakerAction);
        event.addAction("call_end", GhostIconView.Icon.PHONE_OFF, "Завершить",
                GhostIslandConfig.ACTION_END_CALL, endAction);

        current = event;
        controller.post(event);
        if (VoIPFragment.getInstance() != null) {
            AndroidUtilities.runOnUIThread(() -> {
                // экран звонка активен — политика скрытия пересчитается на следующем тике
            });
        }
    }

    private void clear() {
        current = null;
        controller.remove(KEY_PREFIX + account);
    }

    @Override
    protected void onReset() {
        current = null;
        super.onReset();
    }
}
