package org.telegram.ghostgram;

import android.util.Log;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;

/**
 * Логирование, видимое и в release-сборке (в отличие от FileLog, который
 * выключён при LOGS_ENABLED == false). Используется для диагностики входа:
 * без него зависший auth.sendCode не оставляет никаких следов в logcat.
 *
 * Тег: "Ghostgram". Выводится всегда, но только по событиям входа/блокировок,
 * которые occur штучно, а не на каждом кадре.
 */
public class GhostLog {
    public static final String TAG = "Ghostgram";

    public static void e(String message) {
        Log.e(TAG, message);
        if (BuildVars.LOGS_ENABLED) {
            FileLog.e(message);
        }
    }

    public static void w(String message) {
        Log.w(TAG, message);
    }
}
