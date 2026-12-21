package org.telegram.ui.ghost.island;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/** Загрузка пользовательских материалов Ghost Island с ограничением памяти. */
public final class GhostIslandMedia {

    private GhostIslandMedia() {}

    @Nullable
    public static Drawable loadDrawable(Context context, String path, int maxSide) {
        if (context == null || TextUtils.isEmpty(path)) return null;
        try {
            File file = new File(path);
            if (file.isFile() && file.length() > 0 && Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.Source source = ImageDecoder.createSource(file);
                return decode(source, maxSide);
            }
            if (Build.VERSION.SDK_INT >= 28) {
                Uri uri = Uri.parse(path);
                if ("content".equals(uri.getScheme())) {
                    ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(), uri);
                    return decode(source, maxSide);
                }
                if ("file".equals(uri.getScheme())) {
                    ImageDecoder.Source source = ImageDecoder.createSource(new File(uri.getPath()));
                    return decode(source, maxSide);
                }
            }
            if (file.isFile()) {
                Bitmap bitmap = decodeSampledFile(file, maxSide);
                return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
            }
            if (Build.VERSION.SDK_INT < 28 && "content".equals(Uri.parse(path).getScheme())) {
                InputStream in = context.getContentResolver().openInputStream(Uri.parse(path));
                Bitmap bitmap = BitmapFactory.decodeStream(in);
                if (in != null) in.close();
                return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return null;
    }

    private static Drawable decode(ImageDecoder.Source source, final int maxSide) throws Exception {
        return ImageDecoder.decodeDrawable(source, (decoder, info, src) -> {
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            int longest = Math.max(width, height);
            if (maxSide > 0 && longest > maxSide) {
                float scale = maxSide / (float) longest;
                int w = Math.max(1, Math.round(width * scale));
                int h = Math.max(1, Math.round(height * scale));
                decoder.setTargetSize(w, h);
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    @Nullable
    private static Bitmap decodeSampledFile(File file, int maxSide) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSide > 0 && longest / (sample * 2) >= maxSide) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    @Nullable
    public static Bitmap loadBitmap(Context context, String path, int maxSide) {
        Drawable drawable = loadDrawable(context, path, maxSide);
        if (drawable instanceof BitmapDrawable) {
            return ((BitmapDrawable) drawable).getBitmap();
        }
        if (drawable != null) {
            try {
                int width = Math.max(1, drawable.getIntrinsicWidth());
                int height = Math.max(1, drawable.getIntrinsicHeight());
                if (maxSide > 0 && Math.max(width, height) > maxSide) {
                    float scale = maxSide / (float) Math.max(width, height);
                    width = Math.max(1, Math.round(width * scale));
                    height = Math.max(1, Math.round(height * scale));
                }
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                drawable.setBounds(0, 0, width, height);
                drawable.draw(canvas);
                return bitmap;
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        return null;
    }

    public static boolean isAnimated(Drawable drawable) {
        if (drawable instanceof Animatable) return true;
        return Build.VERSION.SDK_INT >= 28 && drawable instanceof AnimatedImageDrawable;
    }

    public static void setAnimatedRunning(Drawable drawable, boolean running) {
        if (drawable == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 28 && drawable instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable animated = (AnimatedImageDrawable) drawable;
                animated.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                if (running) animated.start(); else animated.stop();
            } else if (drawable instanceof Animatable) {
                Animatable animatable = (Animatable) drawable;
                if (running) {
                    if (!animatable.isRunning()) animatable.start();
                } else {
                    if (animatable.isRunning()) animatable.stop();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    @Nullable
    public static Typeface loadTypeface(Context context, String path) {
        if (TextUtils.isEmpty(path)) return null;
        try {
            File file = new File(path);
            if (file.isFile() && file.length() > 0) {
                return Typeface.createFromFile(file);
            }
            if (context != null) {
                Uri uri = Uri.parse(path);
                if ("content".equals(uri.getScheme())) {
                    InputStream in = context.getContentResolver().openInputStream(uri);
                    if (in != null) {
                        File tmp = new File(context.getCacheDir(), "ghost_island_font_tmp.ttf");
                        java.io.FileOutputStream out = new java.io.FileOutputStream(tmp);
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
                        out.flush();
                        out.close();
                        in.close();
                        return Typeface.createFromFile(tmp);
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return null;
    }
}
