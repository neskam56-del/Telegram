package org.telegram.ui.ghost.island;

import android.graphics.Bitmap;
import android.text.TextUtils;

import org.telegram.ui.ghost.design.GhostIconView;
import org.telegram.ui.ghost.design.GhostUI;

import java.util.ArrayList;

/**
 * Одно событие Ghost Island. Создаётся адаптером (музыка, звонки, передача файлов,
 * запись голоса, соединение, обновление) и ничего не знает о View/Activity:
 * контроллер решает, показать его, скрыть или замаскировать.
 */
public class GhostIslandEvent {

    public static final int GROUP_NONE = 0;
    public static final int GROUP_MUSIC = GhostIslandConfig.CAT_MUSIC;
    public static final int GROUP_DOWNLOAD = GhostIslandConfig.CAT_DOWNLOAD;
    public static final int GROUP_UPLOAD = GhostIslandConfig.CAT_UPLOAD;
    public static final int GROUP_CALL = GhostIslandConfig.CAT_CALL;
    public static final int GROUP_RECORDING = GhostIslandConfig.CAT_RECORDING;
    public static final int GROUP_CONNECTION = GhostIslandConfig.CAT_CONNECTION;
    public static final int GROUP_UPDATE = GhostIslandConfig.CAT_UPDATE;
    public static final int GROUP_APK_DOWNLOAD = GhostIslandConfig.CAT_APK_DOWNLOAD;

    public static final int PRIORITY_BACKGROUND = 0;
    public static final int PRIORITY_NORMAL = 1;
    public static final int PRIORITY_USER = 2;
    public static final int PRIORITY_CRITICAL = 3;

    public static final float PROGRESS_NONE = -1f;
    public static final long NO_EXPIRY = 0L;

    /** Устойчивый идентификатор: одно и то же событие обновляется, а не создаётся заново. */
    public final String key;
    public final int group;
    public int account = -1;
    public final long createdSort = System.nanoTime();

    public int priority = PRIORITY_NORMAL;
    public CharSequence title;
    public CharSequence subtitle;
    public CharSequence detailText;
    public GhostIconView.Icon icon;
    public int accentColor = 0;
    /** Аватар собеседника/чата. Принадлежит адаптеру: остров его не recycle-ит. */
    public Bitmap avatar;
    /** Сущность Telegram для штатного BackupImageView (TLRPC.User / Chat / MessageObject). */
    public Object avatarEntity;
    public long avatarId;

    public float progress = PROGRESS_NONE;
    public boolean indeterminate;
    public String elapsedText;
    /** true = событие живёт, пока адаптер не вызовет finish; false = короткое, уйдёт по таймеру. */
    public boolean persistent = true;
    /** Длительность короткого события в миллисекундах (только когда persistent == false). */
    public long durationMs = 4500;
    /** Содержит имена/детали, которые можно спрятать настройкой приватности. */
    public boolean sensitive;
    public boolean forceExpand;
    public boolean showEqualizer;
    /** Реальный уровень микрофона 0..1 для записи/звонка; -1 — неизвестен. */
    public float audioLevel = -1f;
    public boolean playing = true;
    public long mediaDurationMs;
    public SeekListener onSeek;

    public interface SeekListener {
        void onSeek(float progress);
    }

    /** Кнопки в строке капсулы (до 3): управление плеером/звонком. Видимы даже свёрнутыми. */
    public ArrayList<Action> controls;
    /** Кнопки в развёрнутой секции (до 4). */
    public ArrayList<Action> actions;
    /** Переход к источнику события (жест "Открыть экран"). */
    public Runnable onOpen;
    /** Основное действие события (жест "Основное действие"). */
    public Runnable onPrimary;

    /** Действие кнопки внутри развёрнутого острова. */
    public static class Action {
        public final String id;
        public final GhostIconView.Icon icon;
        public final String label;
        public final Runnable onClick;
        public boolean selected;
        public final int configAction;

        public Action(String id, GhostIconView.Icon icon, String label, int configAction, Runnable onClick, boolean selected) {
            this.id = id;
            this.icon = icon;
            this.label = label;
            this.configAction = configAction;
            this.onClick = onClick;
            this.selected = selected;
        }

        boolean sameAs(Action other) {
            if (other == null || other == this) return other == this;
            return other.configAction == configAction
                    && other.selected == selected
                    && other.icon == icon
                    && other.id != null && other.id.equals(id)
                    && (other.label == null ? label == null : other.label.equals(label));
        }
    }

    public GhostIslandEvent(String key, int group) {
        this.key = key;
        this.group = group;
        if (icon == null) {
            icon = defaultIcon(group);
        }
        accentColor = defaultAccent(group);
    }

    public static GhostIconView.Icon defaultIcon(int group) {
        switch (group) {
            case GROUP_MUSIC:
                return GhostIconView.Icon.MUSIC;
            case GROUP_DOWNLOAD:
                return GhostIconView.Icon.DOWNLOAD;
            case GROUP_UPLOAD:
                return GhostIconView.Icon.UPLOAD;
            case GROUP_CALL:
                return GhostIconView.Icon.PHONE;
            case GROUP_RECORDING:
                return GhostIconView.Icon.MIC;
            case GROUP_CONNECTION:
                return GhostIconView.Icon.WIFI;
            case GROUP_UPDATE:
            case GROUP_APK_DOWNLOAD:
                return GhostIconView.Icon.REFRESH;
            default:
                return GhostIconView.Icon.GHOST;
        }
    }

    public static int defaultAccent(int group) {
        switch (group) {
            case GROUP_MUSIC:
                return 0xFF9A7BFF;
            case GROUP_DOWNLOAD:
                return 0xFF83B9FF;
            case GROUP_UPLOAD:
                return 0xFFBAA5FF;
            case GROUP_CALL:
                return 0xFF54DCA0;
            case GROUP_RECORDING:
                return 0xFFFF7185;
            case GROUP_CONNECTION:
                return 0xFFF2BE78;
            case GROUP_UPDATE:
                return 0xFFC0A8FF;
            case GROUP_APK_DOWNLOAD:
                return 0xFF94B8FF;
            default:
                return GhostUI.ACCENT;
        }
    }

    public static String groupKey(int group) {
        switch (group) {
            case GROUP_MUSIC:
                return "music";
            case GROUP_DOWNLOAD:
                return "download";
            case GROUP_UPLOAD:
                return "upload";
            case GROUP_CALL:
                return "call";
            case GROUP_RECORDING:
                return "recording";
            case GROUP_CONNECTION:
                return "connection";
            case GROUP_UPDATE:
                return "update";
            case GROUP_APK_DOWNLOAD:
                return "apk_download";
            default:
                return "none";
        }
    }

    public static String groupName(int group) {
        switch (group) {
            case GROUP_MUSIC:
                return "Музыка";
            case GROUP_DOWNLOAD:
                return "Загрузки";
            case GROUP_UPLOAD:
                return "Отправка файлов";
            case GROUP_CALL:
                return "Звонки";
            case GROUP_RECORDING:
                return "Запись голоса";
            case GROUP_CONNECTION:
                return "Соединение";
            case GROUP_UPDATE:
                return "Обновления Ghostgram";
            case GROUP_APK_DOWNLOAD:
                return "Скачивание обновления";
            default:
                return "";
        }
    }

    public GhostIslandEvent addAction(String id, GhostIconView.Icon icon, String label, int configAction, Runnable onClick) {
        return addAction(id, icon, label, configAction, onClick, false);
    }

    public GhostIslandEvent addAction(String id, GhostIconView.Icon icon, String label, int configAction, Runnable onClick, boolean selected) {
        if (actions == null) {
            actions = new ArrayList<>(4);
        }
        actions.add(new Action(id, icon, label, configAction, onClick, selected));
        return this;
    }

    public GhostIslandEvent addControl(String id, GhostIconView.Icon icon, String label, int configAction, Runnable onClick) {
        return addControl(id, icon, label, configAction, onClick, false);
    }

    public GhostIslandEvent addControl(String id, GhostIconView.Icon icon, String label, int configAction, Runnable onClick, boolean selected) {
        if (controls == null) {
            controls = new ArrayList<>(3);
        }
        controls.add(new Action(id, icon, label, configAction, onClick, selected));
        return this;
    }

    /** Переключает выбранное состояние контролы по id (например "mute" или "speaker"). */
    public void setControlSelected(String id, boolean selected) {
        Action action = findControl(id);
        if (action != null) {
            action.selected = selected;
        }
    }

    public Action findControl(String id) {
        if (controls == null || id == null) return null;
        for (int i = 0; i < controls.size(); i++) {
            Action action = controls.get(i);
            if (action != null && id.equals(action.id)) {
                return action;
            }
        }
        return null;
    }

    public Action findAction(String id) {
        if (actions == null || id == null) return null;
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            if (action != null && id.equals(action.id)) {
                return action;
            }
        }
        return null;
    }

    public Action findActionByConfig(int configAction) {
        Action found = findByConfig(actions, configAction);
        return found != null ? found : findByConfig(controls, configAction);
    }

    public Action findActionById(String id) {
        Action found = findById(actions, id);
        return found != null ? found : findById(controls, id);
    }

    private static Action findActionByConfigList(ArrayList<Action> list, int configAction) {
        return findByConfig(list, configAction);
    }

    private static Action findByConfig(ArrayList<Action> list, int configAction) {
        if (list == null) return null;
        for (int i = 0; i < list.size(); i++) {
            Action action = list.get(i);
            if (action != null && action.configAction == configAction) {
                return action;
            }
        }
        return null;
    }

    private static Action findById(ArrayList<Action> list, String id) {
        if (list == null || id == null) return null;
        for (int i = 0; i < list.size(); i++) {
            Action action = list.get(i);
            if (action != null && id.equals(action.id)) {
                return action;
            }
        }
        return null;
    }

    public boolean hasProgress() {
        return progress != PROGRESS_NONE || indeterminate;
    }

    /** Копия текстовых/прогресс-полей для live-превью без участия адаптеров. */
    public GhostIslandEvent copy() {
        GhostIslandEvent copy = new GhostIslandEvent(key, group);
        copy.account = account;
        copy.priority = priority;
        copy.title = title;
        copy.subtitle = subtitle;
        copy.detailText = detailText;
        copy.icon = icon;
        copy.accentColor = accentColor;
        copy.avatar = avatar;
        copy.avatarEntity = avatarEntity;
        copy.avatarId = avatarId;
        copy.progress = progress;
        copy.indeterminate = indeterminate;
        copy.elapsedText = elapsedText;
        copy.persistent = persistent;
        copy.durationMs = durationMs;
        copy.sensitive = sensitive;
        copy.forceExpand = forceExpand;
        copy.showEqualizer = showEqualizer;
        copy.audioLevel = audioLevel;
        copy.playing = playing;
        copy.mediaDurationMs = mediaDurationMs;
        copy.onSeek = onSeek;
        copy.actions = actions == null ? null : new ArrayList<>(actions);
        copy.controls = controls == null ? null : new ArrayList<>(controls);
        copy.onOpen = onOpen;
        copy.onPrimary = onPrimary;
        return copy;
    }

    /**
     * Равенство «тяжёлого» содержимого. Прогресс, время и уровень звука сюда не входят:
     * они обновляются дешёвым путём в GhostIslandView без пересоздания кнопок и иконок.
     */
    public boolean sameContent(GhostIslandEvent other) {
        if (other == this) return true;
        if (other == null) return false;
        return other.group == group
                && other.priority == priority
                && TextUtils.equals(other.title, title)
                && TextUtils.equals(other.subtitle, subtitle)
                && other.playing == playing
                && other.mediaDurationMs == mediaDurationMs
                && other.icon == icon
                && other.accentColor == accentColor
                && other.avatar == avatar
                && other.avatarEntity == avatarEntity
                && other.avatarId == avatarId
                && other.showEqualizer == showEqualizer
                && sameList(other.controls, controls)
                && sameList(other.actions, actions);
    }

    private static boolean sameList(ArrayList<Action> a, ArrayList<Action> b) {
        int left = a == null ? 0 : a.size();
        int right = b == null ? 0 : b.size();
        if (left != right) {
            return false;
        }
        for (int i = 0; i < left; i++) {
            if (!a.get(i).sameAs(b.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return "GhostIslandEvent{" + key + ", group=" + group + ", priority=" + priority + "}";
    }
}
