package org.telegram.ui.ghost.island;

import java.util.Locale;

/** Форматирование времени/размеров для Ghost Island. */
public final class GhostIslandFormat {

    private GhostIslandFormat() {}

    public static String duration(long ms) {
        if (ms < 0) ms = 0;
        long totalSeconds = ms / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    public static String durationFromSeconds(long seconds) {
        return duration(seconds * 1000L);
    }

    public static String size(long bytes) {
        if (bytes < 0) return "";
        if (bytes < 1024L) return bytes + " Б";
        double kb = bytes / 1024d;
        if (kb < 1024d) return String.format(Locale.US, "%.0f КБ", kb);
        double mb = kb / 1024d;
        if (mb < 1024d) return String.format(Locale.US, "%.1f МБ", mb);
        double gb = mb / 1024d;
        return String.format(Locale.US, "%.2f ГБ", gb);
    }

    public static String speed(long bytesPerSecond) {
        if (bytesPerSecond <= 0) return "";
        return size(bytesPerSecond) + "/с";
    }

    public static String eta(long seconds) {
        if (seconds <= 0) return "";
        if (seconds < 60) return "~" + seconds + " с";
        long minutes = seconds / 60;
        if (minutes < 60) return "~" + minutes + " мин";
        long hours = minutes / 60;
        return "~" + hours + " ч";
    }
}
