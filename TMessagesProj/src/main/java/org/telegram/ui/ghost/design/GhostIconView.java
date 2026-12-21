package org.telegram.ui.ghost.design;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import androidx.core.graphics.PathParser;

/** Native stroked vector icon used by Ghost UI 2.0. */
public class GhostIconView extends View {

    public enum Icon {
        GHOST,
        PALETTE,
        LOCK,
        BOOKMARK,
        PHONE,
        MONITOR,
        FOLDER,
        GLASS,
        MESSAGE,
        MIC,
        USER,
        SPARKLES,
        ZAP,
        DOWNLOAD,
        WIFI,
        SETTINGS,
        INFO,
        SEARCH,
        BACK,
        CHEVRON,
        CONTACTS,
        BELL,
        BATTERY,
        LANGUAGE,
        STORAGE,
        CHAT,
        ONLINE,
        CHECK,
        MUSIC,
        PLAY,
        PAUSE,
        PREV,
        NEXT,
        CLOSE,
        UPLOAD,
        SPEAKER,
        MIC_OFF,
        PHONE_OFF,
        REFRESH,
        CLOCK,
        EYE_OFF,
        MOVE,
        LINK,
        ALERT,
        FILE,
        VIDEO,
        STOP,
        STAR,
        SWIPE
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path path;

    public GhostIconView(Context context, Icon icon, int color) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(GhostUI.dp(context, 1.75f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        setIcon(icon);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setIcon(Icon icon) {
        try {
            path = PathParser.createPathFromPathData(getPathData(icon));
        } catch (Throwable t) {
            path = PathParser.createPathFromPathData("M12 3v18 M3 12h18");
        }
        invalidate();
    }

    /** API-совместимый вариант для кода, который ожидает флаг анимации смены иконки. */
    public void setIcon(Icon icon, boolean animated) {
        setIcon(icon);
    }

    public void setIconColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    public void setStrokeWidthDp(float widthDp) {
        paint.setStrokeWidth(GhostUI.dp(getContext(), widthDp));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (path == null) {
            return;
        }
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) {
            return;
        }
        float scale = size / 24f;
        canvas.save();
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(scale, scale);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    private static String getPathData(Icon icon) {
        switch (icon) {
            case GHOST:
                return "M4 21V10a8 8 0 0 1 16 0v11l-4-3-4 3-4-3-4 3Z M9 10v2 M15 10v2";
            case PALETTE:
                return "M12 2a10 10 0 1 0 0 20h2a3 3 0 0 0 0-6h-1a2 2 0 0 1 0-4h6a3 3 0 0 0 3-3C21 5 17 2 12 2Z M7 10h.1 M10 6h.1 M15 6h.1 M18 9h.1";
            case LOCK:
                return "M6 10h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2Z M7 10V7a5 5 0 0 1 10 0v3 M12 15v2";
            case BOOKMARK:
                return "M6 3h12v18l-6-4-6 4Z";
            case PHONE:
                return "M5 3h4l2 5-3 2a14 14 0 0 0 6 6l2-3 5 2v4a2 2 0 0 1-2 2A18 18 0 0 1 3 5a2 2 0 0 1 2-2Z";
            case MONITOR:
                return "M4 3h16a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z M12 18v3 M8 21h8";
            case FOLDER:
                return "M3 5h7l2 3h9v12H3Z";
            case GLASS:
                return "M7 3h6a4 4 0 0 1 4 4v6a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4Z M11 7h6a4 4 0 0 1 4 4v6a4 4 0 0 1-4 4h-6a4 4 0 0 1-4-4v-6a4 4 0 0 1 4-4Z";
            case MESSAGE:
            case CHAT:
                return "M21 11.5a9 9 0 0 1-9 9a9 9 0 0 1-4-.9L3 21l1.5-4.5A9 9 0 1 1 21 11.5Z";
            case MIC:
                return "M9 5a3 3 0 0 1 6 0v7a3 3 0 0 1-6 0Z M5 11v1a7 7 0 0 0 14 0v-1 M12 19v3 M8 22h8";
            case USER:
                return "M16 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0Z M4 21v-2a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v2";
            case CONTACTS:
                return "M13 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0Z M2 21v-2a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v2 M17 3a4 4 0 0 1 0 8 M18 14a5 5 0 0 1 4 5v2";
            case SPARKLES:
                return "M12 2l2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5Z M5 2v5 M2.5 4.5h5";
            case ZAP:
                return "M13 2L4 14h7l-1 8 10-13h-8Z";
            case DOWNLOAD:
                return "M12 3v12 M7 10l5 5 5-5 M4 15v6h16v-6";
            case WIFI:
                return "M2 8a16 16 0 0 1 20 0 M5 12a11 11 0 0 1 14 0 M8 16a6 6 0 0 1 8 0 M12 20h.1";
            case SETTINGS:
                return "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8Z M12 2l1.2 2.2 2.5.4 1.8-1.7 1.9 1.9-1.7 1.8.4 2.5L20.3 10v4l-2.2 1.2-.4 2.5 1.7 1.8-1.9 1.9-1.8-1.7-2.5.4L12 22l-1.2-2.2-2.5-.4-1.8 1.7-1.9-1.9 1.7-1.8-.4-2.5L3.7 14v-4l2.2-1.2.4-2.5-1.7-1.8 1.9-1.9 1.8 1.7 2.5-.4Z";
            case INFO:
                return "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0Z M12 11v6 M12 7h.1";
            case SEARCH:
                return "M18 10a8 8 0 1 1-16 0a8 8 0 1 1 16 0Z M16 16l6 6";
            case BACK:
                return "M20 12H4 M11 5l-7 7 7 7";
            case CHEVRON:
                return "M9 5l7 7-7 7";
            case BELL:
                return "M6 9a6 6 0 0 1 12 0v5l2 4H4l2-4Z M10 21h4";
            case BATTERY:
                return "M3 6h15a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Z M23 10v4";
            case LANGUAGE:
                return "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0Z M2 12h20 M12 2a16 16 0 0 1 0 20 M12 2a16 16 0 0 0 0 20";
            case STORAGE:
                return "M3 5a9 3 0 1 0 18 0a9 3 0 1 0-18 0Z M3 5v14a9 3 0 0 0 18 0V5 M3 12a9 3 0 0 0 18 0";
            case ONLINE:
                return "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20Z M9 12l2 2 4-4";
            case CHECK:
                return "M4 12l5 5L20 6";
            case MUSIC:
                return "M9 18V6l11-2v12 M9 18a3 3 0 1 1-6 0a3 3 0 1 1 6 0 M20 16a3 3 0 1 1-6 0a3 3 0 1 1 6 0";
            case PLAY:
                return "M7 4.5l13 7.5-13 7.5Z";
            case PAUSE:
                return "M9 4v16 M15 4v16";
            case PREV:
                return "M18 5.5L9 12l9 6.5Z M6 5v14";
            case NEXT:
                return "M6 5.5L15 12l-9 6.5Z M18 5v14";
            case CLOSE:
                return "M6 6l12 12 M18 6L6 18";
            case UPLOAD:
                return "M12 15V3 M7 8l5-5 5 5 M4 15v6h16v-6";
            case SPEAKER:
                return "M4 9h3l5-4v14l-5-4H4Z M16.5 8.5a5 5 0 0 1 0 7 M19.5 6a9 9 0 0 1 0 12";
            case MIC_OFF:
                return "M15 11V5a3 3 0 0 0-5.8-1.1 M9 9.5V12a3 3 0 0 0 4.6 2.5 M5 11v1a7 7 0 0 0 10.4 6.2 M19 12v-1 M12 19v3 M8 22h8 M3 3l18 18";
            case PHONE_OFF:
                return "M5 3h4l2 5-3 2a14 14 0 0 0 6 6l2-3 5 2v4a2 2 0 0 1-2 2A18 18 0 0 1 3 5a2 2 0 0 1 2-2Z M3 3l18 18";
            case REFRESH:
                return "M20.5 12a8.5 8.5 0 1 1-2.8-6.3 M20.5 4v5h-5";
            case CLOCK:
                return "M12 21a9 9 0 1 1 0-18a9 9 0 1 1 0 18Z M12 7v5.5l3.5 2";
            case EYE_OFF:
                return "M3 3l18 18 M10.2 5.3A9.5 9.5 0 0 1 21.5 12a12.5 12.5 0 0 1-2.6 3.4 M6.6 7.3A12.5 12.5 0 0 0 2.5 12a9.5 9.5 0 0 0 12.9 4.5 M9.7 10.6a3 3 0 0 0 4.2 4.2";
            case MOVE:
                return "M12 3v18 M3 12h18 M12 3L9.5 5.5 M12 3l2.5 2.5 M12 21l-2.5-2.5 M12 21l2.5-2.5 M3 12l2.5-2.5 M3 12l2.5 2.5 M21 12l-2.5-2.5 M21 12l-2.5 2.5";
            case LINK:
                return "M10.5 13.5a4.5 4.5 0 0 0 6.4 0l2.1-2.1a4.5 4.5 0 0 0-6.4-6.4l-1.2 1.2 M13.5 10.5a4.5 4.5 0 0 0-6.4 0L5 12.6a4.5 4.5 0 0 0 6.4 6.4l1.2-1.2";
            case ALERT:
                return "M12 3.5L21.5 20h-19Z M12 10v4.5 M12 17.5h.1";
            case FILE:
                return "M6.5 3h7.5l4.5 4.5V21h-12Z M14 3v5h4.5 M9 13h6 M9 17h4";
            case VIDEO:
                return "M3 6.5h12v11H3Z M15 10.5l6-3v9l-6-3Z";
            case STOP:
                return "M6.5 6.5h11v11h-11Z";
            case STAR:
                return "M12 3.5l2.7 5.8 6.3.8-4.6 4.4 1.2 6.3-5.6-3-5.6 3 1.2-6.3L3 10.1l6.3-.8Z";
            case SWIPE:
                return "M8 12h8 M12 8l4 4-4 4 M4 4v16";
            default:
                return "M12 3v18 M3 12h18";
        }
    }
}
