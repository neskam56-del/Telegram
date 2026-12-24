package org.telegram.ghostgram.update;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ghostgram.GhostConfig;
import org.telegram.ghostgram.ui.GhostUpdateDialog;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.Components.BulletinFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Ghostgram: простые OTA-обновления полным APK (без дельт/патчей).
 *
 * Проверка манифеста идёт по HTTPS-JSON из GhostConfig.updateManifestUrl, не чаще
 * одного раза в 12 часов (кроме ручной проверки из настроек), в фоновом потоке.
 * Скачанный APK проверяется по SHA-256 и устанавливается штатным способом проекта
 * (AndroidUtilities.openForView -> системный установщик + запрос "неизвестных источников").
 */
public final class GhostUpdateManager {

    public static final long CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L;
    private static final String APK_FILE_NAME = "ghostgram-update.apk";
    private static final int TIMEOUT_MS = 20000;
    private static final long INSTALL_CLEANUP_DELAY_MS = 5000L;

    private static final int STATE_IDLE = 0;
    private static final int STATE_DOWNLOADING = 1;
    private static final int STATE_READY = 2;
    private static final int STATE_ERROR = 3;
    private static final int STATE_VERIFYING = 4;

    private static volatile GhostUpdate pending;
    private static volatile int state = STATE_IDLE;
    private static volatile float progress;
    private static volatile long downloadedBytes;
    private static volatile long totalBytes;
    private static volatile long downloadSpeed;
    private static volatile long downloadStartedAt;
    private static volatile String error;
    private static volatile boolean cancelRequested;
    private static volatile boolean checking;
    private static volatile long installLaunchedAt;

    private GhostUpdateManager() {
    }

    public static GhostUpdate getPending() {
        return pending;
    }

    /** 0 = idle, 1 = downloading, 2 = готов к установке, 3 = ошибка. */
    public static int getState() {
        return state;
    }

    public static boolean isChecking() {
        return checking;
    }

    public static final int UPDATE_STATE_IDLE = STATE_IDLE;
    public static final int UPDATE_STATE_DOWNLOADING = STATE_DOWNLOADING;
    public static final int UPDATE_STATE_READY = STATE_READY;
    public static final int UPDATE_STATE_ERROR = STATE_ERROR;
    public static final int UPDATE_STATE_VERIFYING = STATE_VERIFYING;

    private static void notifyState() {
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostUpdateStateChanged));
    }

    private static long lastProgressNotifyMs;

    private static void notifyProgress() {
        long now = System.currentTimeMillis();
        if (now - lastProgressNotifyMs < 120L && progress < 1f) {
            return;
        }
        lastProgressNotifyMs = now;
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.ghostUpdateDownloadProgress, progress));
    }

    public static boolean isDownloading() {
        return state == STATE_DOWNLOADING || state == STATE_VERIFYING;
    }

    public static boolean isReady() {
        return state == STATE_READY;
    }

    public static boolean hasError() {
        return state == STATE_ERROR;
    }

    public static float getProgress() {
        return progress;
    }

    public static long getDownloadedBytes() {
        return downloadedBytes;
    }

    public static long getTotalBytes() {
        return totalBytes;
    }

    public static long getDownloadSpeed() {
        return downloadSpeed;
    }

    public static String getError() {
        return error;
    }

    public static String getApkUrl() {
        return pending != null ? pending.apkUrl : "";
    }

    public static int installedVersionCode() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return 0;
            }
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) {
                return (int) info.getLongVersionCode();
            }
            return info.versionCode;
        } catch (Throwable e) {
            return 0;
        }
    }

    public static String installedVersionName() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return "";
            }
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return info.versionName == null ? "" : info.versionName;
        } catch (Throwable e) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    public static boolean isWifiConnected() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return false;
            }
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected() && info.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Вызывается из ApplicationLoaderImpl.onResume(): проверка не чаще раза в 12 часов. */
    public static void onAppResume() {
        try {
            onAppResume(org.telegram.ui.LaunchActivity.instance);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void onAppResume(final Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        if (installLaunchedAt != 0 && System.currentTimeMillis() - installLaunchedAt > INSTALL_CLEANUP_DELAY_MS) {
            installLaunchedAt = 0;
            deleteDownloadedFile();
        }
        if (isDownloading()) {
            return;
        }
        if (pending != null && pending.versionCode > installedVersionCode()
                && (pending.mandatory || pending.versionCode != GhostConfig.ignoredUpdateVersionCode)) {
            if (!GhostUpdateDialog.isShowing()) {
                GhostUpdateDialog.showAvailable(activity, pending);
            }
            return;
        }
        check(false, activity, false);
    }

    /**
     * Проверка манифеста.
     *
     * @param force           игнорировать 12-часовой лимит (ручная проверка)
     * @param activity        активность для показа диалога (может быть null)
     * @param showLatestBulletin показать "у вас последняя версия", если обновления нет
     */
    public static void check(final boolean force, final Activity activity, final boolean showLatestBulletin) {
        if (checking) {
            if (showLatestBulletin) {
                showInfo(activity, "Проверка уже выполняется…");
            }
            return;
        }
        if (!force && System.currentTimeMillis() - GhostConfig.lastUpdateCheckTime < CHECK_INTERVAL_MS) {
            if (showLatestBulletin) {
                showLatest(activity);
            }
            return;
        }
        final String url = GhostConfig.updateManifestUrl;
        if (TextUtils.isEmpty(url)) {
            if (showLatestBulletin) {
                showInfo(activity, "Не задан адрес манифеста обновлений");
            }
            return;
        }
        if (force && showLatestBulletin) {
            showInfo(activity, "Проверяю обновления…");
        }
        checking = true;
        new Thread(() -> {
            GhostUpdate found = null;
            boolean fetched = false;
            try {
                String body = httpGet(url);
                fetched = true;
                found = parseUpdate(body);
                if (found == null) {
                    // Манифест на воркере может отставать от релизов (он обновляется руками).
                    // Тогда берём последний релиз напрямую из GitHub Releases API — туда
                    // APK кладёт CI вместе с sha256-digest.
                    try {
                        found = parseUpdate(httpGet(GhostConfig.GITHUB_LATEST_RELEASE_URL));
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final GhostUpdate result = found;
            final boolean didFetch = fetched;
            if (fetched) {
                GhostConfig.lastUpdateCheckTime = System.currentTimeMillis();
                GhostConfig.saveConfig();
            }
            checking = false;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    pending = result;
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
                    notifyState();
                    if (activity != null && !activity.isFinishing()
                            && (force || result.mandatory || result.versionCode != GhostConfig.ignoredUpdateVersionCode)
                            && !GhostUpdateDialog.isShowing()) {
                        GhostUpdateDialog.showAvailable(activity, result);
                    }
                } else {
                    pending = null;
                    notifyState();
                    if (showLatestBulletin) {
                        if (didFetch) {
                            showLatest(activity);
                        } else {
                            showInfo(activity, "Не удалось проверить обновления");
                        }
                    }
                }
            });
        }, "ghostgram-update-check").start();
    }

    /** Запускает скачивание (можно вызывать с UI-потока). */
    public static void download(final Activity activity) {
        final GhostUpdate update = pending;
        final File target = getTargetFile();
        if (update == null || target == null || TextUtils.isEmpty(update.apkUrl) || isDownloading()) {
            return;
        }
        cancelRequested = false;
        error = null;
        progress = 0f;
        downloadedBytes = 0L;
        totalBytes = 0L;
        downloadSpeed = 0L;
        downloadStartedAt = System.currentTimeMillis();
        state = STATE_DOWNLOADING;
        lastProgressNotifyMs = 0L;
        notifyState();
        new Thread(() -> {
            final File tmp = new File(target.getAbsolutePath() + ".part");
            try {
                if (tmp.exists()) {
                    tmp.delete();
                }
                if (target.exists()) {
                    target.delete();
                }
                HttpURLConnection conn = (HttpURLConnection) new URL(update.apkUrl).openConnection();
                conn.setConnectTimeout(TIMEOUT_MS);
                conn.setReadTimeout(TIMEOUT_MS);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "Ghostgram-Android-Update");
                try {
                    int code = conn.getResponseCode();
                    if (code != 200) {
                        throw new IOException("HTTP " + code);
                    }
                    int total = conn.getContentLength();
                    totalBytes = Math.max(0, total);
                    long read = 0;
                    try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                        byte[] buffer = new byte[16384];
                        int count;
                        while ((count = in.read(buffer)) > 0) {
                            if (cancelRequested) {
                                throw new IOException("cancelled");
                            }
                            out.write(buffer, 0, count);
                            read += count;
                            downloadedBytes = read;
                            long elapsed = System.currentTimeMillis() - downloadStartedAt;
                            if (elapsed > 200) {
                                long instant = Math.round(read * 1000d / elapsed);
                                downloadSpeed = downloadSpeed == 0 ? instant
                                        : Math.round(downloadSpeed * 0.7d + instant * 0.3d);
                            }
                            if (total > 0) {
                                progress = Math.min(0.99f, read / (float) total);
                                notifyProgress();
                            } else {
                                notifyProgress();
                            }
                        }
                        out.flush();
                    }
                } finally {
                    conn.disconnect();
                }
                if (cancelRequested) {
                    throw new IOException("cancelled");
                }
                state = STATE_VERIFYING;
                notifyState();
                if (TextUtils.isEmpty(update.sha256)) {
                    throw new IOException("В манифесте не указан sha256");
                }
                String actual = sha256(tmp);
                if (actual == null || !actual.equalsIgnoreCase(update.sha256.trim())) {
                    throw new IOException("SHA-256 не совпадает");
                }
                if (cancelRequested) {
                    throw new IOException("cancelled");
                }
                if (!tmp.renameTo(target)) {
                    throw new IOException("Не удалось сохранить APK");
                }
                progress = 1f;
                if (totalBytes > 0) downloadedBytes = totalBytes;
                downloadSpeed = 0L;
                state = STATE_READY;
                notifyState();
                notifyProgress();
            } catch (Throwable e) {
                if (tmp.exists()) {
                    tmp.delete();
                }
                FileLog.e(e);
                if (cancelRequested) {
                    state = STATE_IDLE;
                    error = null;
                } else {
                    error = e.getMessage() == null ? "Не удалось скачать обновление" : e.getMessage();
                    state = STATE_ERROR;
                }
                downloadSpeed = 0L;
                notifyState();
            }
        }, "ghostgram-update-download").start();
    }

    public static void cancelDownload() {
        if (isDownloading()) {
            cancelRequested = true;
        }
    }

    public static File getDownloadedFile() {
        File file = getTargetFile();
        return file != null && file.exists() ? file : null;
    }

    /**
     * Открывает системный установщик через штатный хелпер проекта
     * (он же показывает запрос "устанавливать из этого источника" на Android 8+).
     */
    public static boolean install(Activity activity) {
        File file = getDownloadedFile();
        if (activity == null || file == null) {
            return false;
        }
        boolean opened = AndroidUtilities.openForView(file, APK_FILE_NAME, "application/vnd.android.package-archive", activity, null, false);
        if (opened) {
            installLaunchedAt = System.currentTimeMillis();
            state = STATE_IDLE;
            progress = 0f;
            downloadedBytes = 0L;
            totalBytes = 0L;
            downloadSpeed = 0L;
            notifyState();
        }
        return opened;
    }

    public static void deleteDownloadedFile() {
        try {
            File file = getTargetFile();
            if (file != null && file.exists()) {
                file.delete();
            }
            File tmp = file == null ? null : new File(file.getAbsolutePath() + ".part");
            if (tmp != null && tmp.exists()) {
                tmp.delete();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (state != STATE_DOWNLOADING) {
            state = STATE_IDLE;
            error = null;
            progress = 0f;
            downloadedBytes = 0L;
            totalBytes = 0L;
            downloadSpeed = 0L;
            notifyState();
        }
    }

    private static void showLatest(Activity activity) {
        showInfo(activity, LocaleController.getString(R.string.YourVersionIsLatest));
    }

    private static void showInfo(Activity activity, CharSequence text) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        try {
            BulletinFactory.global()
                    .createSimpleBulletin(R.raw.chats_infotip, text)
                    .show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static File getTargetFile() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return null;
        }
        File dir = ctx.getExternalFilesDir(null);
        if (dir == null) {
            dir = new File(ctx.getFilesDir(), "cache");
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, APK_FILE_NAME);
    }

    /**
     * Разбирает либо родной манифест воркера (versionCode/versionName/apkUrl/sha256/changelog/mandatory),
     * либо ответ GitHub Releases API (/releases/latest: tag_name, name, assets[], body).
     * Возвращает только обновление новее установленного, иначе null.
     */
    private static GhostUpdate parseUpdate(String body) {
        if (TextUtils.isEmpty(body)) {
            return null;
        }
        JSONObject json;
        try {
            json = new JSONObject(body);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
        GhostUpdate update;
        if (json.has("versionCode")) {
            update = new GhostUpdate();
            update.versionCode = json.optInt("versionCode", 0);
            update.versionName = json.optString("versionName", "");
            update.apkUrl = json.optString("apkUrl", "");
            update.sha256 = json.optString("sha256", "");
            update.changelog = json.optString("changelog", "");
            update.mandatory = json.optBoolean("mandatory", false);
        } else if (json.has("tag_name")) {
            update = parseGithubRelease(json);
        } else {
            return null;
        }
        if (update == null || update.versionCode <= 0 || TextUtils.isEmpty(update.apkUrl)) {
            return null;
        }
        // В манифесте воркера и в теге релиза (v73015) лежит APP_VERSION_CODE (73015),
        // а реальный versionCode APK собирается в TMessagesProj_App/build.gradle:
        // code * 10 + abiVersionCode (для afat = 9) -> 730159. Сравниваем в том же
        // масштабе, что и PackageInfo.versionCode из installedVersionCode().
        update.versionCode = update.versionCode * 10 + 9;
        return update.versionCode > installedVersionCode() ? update : null;
    }

    private static GhostUpdate parseGithubRelease(JSONObject json) {
        String tag = json.optString("tag_name", "").trim();
        String digits = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        int code;
        try {
            code = Integer.parseInt(digits);
        } catch (Throwable e) {
            return null;
        }
        String apkUrl = "";
        String sha = "";
        JSONArray assets = json.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) {
                    continue;
                }
                String name = asset.optString("name", "");
                if (!name.toLowerCase().endsWith(".apk")) {
                    continue;
                }
                apkUrl = asset.optString("browser_download_url", "");
                String digest = asset.optString("digest", "");
                if (digest.startsWith("sha256:")) {
                    sha = digest.substring("sha256:".length());
                } else {
                    sha = asset.optString("sha256", "");
                }
                break;
            }
        }
        if (TextUtils.isEmpty(apkUrl)) {
            return null;
        }
        GhostUpdate update = new GhostUpdate();
        update.versionCode = code;
        // Заголовок релиза из CI: "Ghostgram 13.2.1 (73014)" -> versionName "13.2.1"
        String name = json.optString("name", "");
        int open = name.indexOf('(');
        if (name.startsWith("Ghostgram ") && open > "Ghostgram ".length()) {
            update.versionName = name.substring("Ghostgram ".length(), open).trim();
        } else {
            update.versionName = digits;
        }
        update.apkUrl = apkUrl;
        update.sha256 = sha;
        update.changelog = json.optString("body", "");
        update.mandatory = false;
        return update;
    }

    private static String httpGet(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Ghostgram-Android-Update");
        conn.setRequestProperty("Cache-Control", "no-cache");
        try {
            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) > 0) {
                    out.write(buffer, 0, count);
                }
                return out.toString("UTF-8");
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String sha256(File file) {
        try (InputStream in = new java.io.FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) > 0) {
                digest.update(buffer, 0, count);
            }
            byte[] bytes = digest.digest();
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
