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
        CHECK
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
            default:
                return "M12 3v18 M3 12h18";
        }
    }
}
