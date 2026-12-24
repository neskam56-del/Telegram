package org.telegram.ui.ghost.wallpaper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Хранилище своих обоев Ghostgram: картинка и опциональный передний PNG-слой
 * на каждый экран. Файлы лежат только в приватной папке приложения, никуда
 * не отправляются; пути и содержимое в логи не пишутся.
 *
 * Все записи выполняются в фоновом потоке, готовые Bitmap кэшируются по
 * target+ревизии; UI-поток только читает кэш.
 */
public final class GhostWallpaperStore {

    private static final String DIR_NAME = "ghost_wallpaper";
    private static final String SUFFIX_BACK = "_back.jpg";
    private static final String SUFFIX_FRONT = "_front.png";

    private GhostWallpaperStore() {
    }

    private static File dir() {
        File dir = new File(org.telegram.messenger.ApplicationLoader.applicationContext.getFilesDir(), DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File file(String target, boolean front) {
        return new File(dir(), target + (front ? SUFFIX_FRONT : SUFFIX_BACK));
    }

    public static boolean hasImage(String target, boolean front) {
        if (!GhostWallpaperConfig.isValidTarget(target)) {
            return false;
        }
        File f = file(target, front);
        return f.isFile() && f.length() > 0;
    }

    public static boolean hasAnyImage(String target) {
        return hasImage(target, false) || hasImage(target, true);
    }

    public static void deleteImage(String target, boolean front) {
        if (!GhostWallpaperConfig.isValidTarget(target)) {
            return;
        }
        try {
            File f = file(target, front);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        evict(target);
    }

    public static void deleteTarget(String target) {
        deleteImage(target, false);
        deleteImage(target, true);
    }

    // ------------------------------------------------------------------------
    // Кэш готовых картинок: один Bitmap на target+front+ревизию.
    // ------------------------------------------------------------------------

    private static final java.util.HashMap<String, Bitmap> CACHE = new java.util.HashMap<>();

    @Nullable
    public static Bitmap getCached(@NonNull GhostWallpaperConfig config, @NonNull String target, boolean front) {
        String key = keyOf(config, target, front);
        if (key == null) {
            return null;
        }
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        return null;
    }

    private static String keyOf(GhostWallpaperConfig config, String target, boolean front) {
        if (!GhostWallpaperConfig.isValidTarget(target) || !hasImage(target, front)) {
            return null;
        }
        return target + ":" + (front ? "f" : "b") + ":" + config.revision(target);
    }

    /** Сбрасывает кэш конкретного target (после смены/удаления картинки). */
    public static void evict(String target) {
        if (target == null) {
            CACHE.clear();
            return;
        }
        java.util.Iterator<java.util.Map.Entry<String, Bitmap>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<String, Bitmap> entry = it.next();
            if (entry.getKey().startsWith(target + ":")) {
                it.remove();
            }
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    /**
     * Асинхронно декодирует выбранную картинку с учётом EXIF-поворота, сжимает до
     * разумного разрешения и сохраняет её как обои target. front=true сохраняет PNG
     * переднего слоя (прозрачность сохраняется).
     */
    public static void saveFromUri(@NonNull Context context, @NonNull final String target, @NonNull final Uri uri,
                                   final boolean front, @Nullable final Utilities.Callback<Boolean> onDone) {
        if (!GhostWallpaperConfig.isValidTarget(target)) {
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(() -> onDone.run(false));
            }
            return;
        }
        final Context appCtx = context.getApplicationContext();
        final int screenMax = Math.max(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
        final int maxSide = Math.max(2048, screenMax * 2);

        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            Bitmap decoded = null;
            File tmp = new File(dir(), target + ".tmp");
            try {
                int orientation = ExifInterface.ORIENTATION_NORMAL;
                try (InputStream exifStream = appCtx.getContentResolver().openInputStream(uri)) {
                    if (exifStream != null) {
                        ExifInterface exif = new ExifInterface(exifStream);
                        orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                    }
                } catch (Throwable ignore) {
                }

                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream boundsStream = appCtx.getContentResolver().openInputStream(uri)) {
                    if (boundsStream != null) {
                        BitmapFactory.decodeStream(boundsStream, null, bounds);
                    }
                }
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    int sample = 1;
                    int longest = Math.max(bounds.outWidth, bounds.outHeight);
                    while (longest / (sample * 2) >= maxSide) {
                        sample *= 2;
                    }
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    opts.inPreferredConfig = front ? Bitmap.Config.ARGB_8888 : Bitmap.Config.ARGB_8888;
                    try (InputStream decodeStream = appCtx.getContentResolver().openInputStream(uri)) {
                        if (decodeStream != null) {
                            decoded = BitmapFactory.decodeStream(decodeStream, null, opts);
                        }
                    }
                }
                if (decoded != null) {
                    decoded = applyExif(decoded, orientation, maxSide);
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        ok = front
                                ? decoded.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                : decoded.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                        fos.flush();
                    }
                    if (ok && tmp.length() > 0) {
                        File dest = file(target, front);
                        if (dest.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            dest.delete();
                        }
                        if (!tmp.renameTo(dest)) {
                            try (InputStream in = new java.io.FileInputStream(tmp);
                                 FileOutputStream out = new FileOutputStream(dest)) {
                                byte[] buf = new byte[16384];
                                int r;
                                while ((r = in.read(buf)) != -1) {
                                    out.write(buf, 0, r);
                                }
                                out.flush();
                            }
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                        }
                        ok = dest.isFile() && dest.length() > 0;
                    } else {
                        ok = false;
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
                ok = false;
                try {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                } catch (Throwable ignore) {
                }
            } finally {
                if (decoded != null && !decoded.isRecycled()) {
                    decoded.recycle();
                }
            }
            final boolean success = ok;
            final Context resultCtx = appCtx;
            AndroidUtilities.runOnUIThread(() -> {
                if (success) {
                    evict(target);
                }
                if (onDone != null) {
                    onDone.run(success);
                }
            });
        });
    }

    /** Декодирование картинки для target в фоне и публикация в кэш. */
    public static void load(@NonNull final GhostWallpaperConfig config, @NonNull final String target,
                            final boolean front, @Nullable final Runnable onReady) {
        final String key = keyOf(config, target, front);
        if (key == null) {
            if (onReady != null) {
                AndroidUtilities.runOnUIThread(onReady);
            }
            return;
        }
        final Bitmap existing = CACHE.get(key);
        if (existing != null && !existing.isRecycled()) {
            if (onReady != null) {
                AndroidUtilities.runOnUIThread(onReady);
            }
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap result = decode(file(target, front), front);
            AndroidUtilities.runOnUIThread(() -> {
                if (keyOf(config, target, front) != null && key.equals(keyOf(config, target, front))) {
                    CACHE.put(key, result);
                } else if (result != null) {
                    result.recycle();
                }
                if (onReady != null) {
                    onReady.run();
                }
            });
        });
    }

    @Nullable
    private static Bitmap decode(File file, boolean front) {
        try {
            if (!file.isFile() || file.length() <= 0) {
                return null;
            }
            final int screenMax = Math.max(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
            final int target = Math.max(512, screenMax);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / (sample * 2) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    private static Bitmap applyExif(@NonNull Bitmap src, int orientation, int maxSide) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setRotate(180f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90f);
                break;
            default:
                break;
        }
        int bw = src.getWidth();
        int bh = src.getHeight();
        int longest = Math.max(bw, bh);
        if (longest > maxSide && maxSide > 0) {
            float scale = maxSide / (float) longest;
            matrix.postScale(scale, scale);
        }
        if (matrix.isIdentity()) {
            return src;
        }
        try {
            Bitmap transformed = Bitmap.createBitmap(src, 0, 0, bw, bh, matrix, true);
            if (transformed != src) {
                src.recycle();
            }
            return transformed;
        } catch (Throwable t) {
            FileLog.e(t);
            return src;
        }
    }
}
