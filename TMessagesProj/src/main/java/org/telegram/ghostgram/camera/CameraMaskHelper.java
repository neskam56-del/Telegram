package org.telegram.ghostgram.camera;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.SparseArray;

import com.google.android.gms.vision.Frame;
import com.google.android.gms.vision.face.Face;
import com.google.android.gms.vision.face.FaceDetector;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ghostgram.GhostConfig;
import org.webrtc.JavaI420Buffer;
import org.webrtc.VideoFrame;

import java.nio.ByteBuffer;

/**
 * Ghostgram Camera Mask:
 * - Режимы: 0 = Выкл, 1 = Размытие (Blur), 2 = Пикселизация (Pixelate)
 * - Асинхронный трекинг лица через GMS FaceDetector (с фолбэком на центр кадра)
 * - Обработка WebRTC VideoFrame (I420) для видеозвонков
 * - GLSL-сниппеты для кружков (InstantCameraView / RoundVideoOverlayRenderer)
 */
public final class CameraMaskHelper {

    public static final int MODE_OFF = 0;
    public static final int MODE_BLUR = 1;
    public static final int MODE_PIXELATE = 2;

    public static final String[] MODE_NAMES = new String[] {
        "Маска: Выкл",
        "Маска: Размытие",
        "Маска: Пиксели"
    };

    private static volatile FaceDetector faceDetector;
    private static volatile boolean detectorInitAttempted = false;
    private static volatile boolean detectorOperational = false;

    // Нормализованные координаты лица в пространстве кадра [0..1]: cx, cy, rx, ry
    private volatile float faceCx = 0.5f;
    private volatile float faceCy = 0.45f;
    private volatile float faceRx = 0.22f;
    private volatile float faceRy = 0.28f;
    private volatile long lastDetectTimeMs = 0L;
    private volatile boolean detecting = false;

    public static int cycleMode() {
        int next = (GhostConfig.cameraMaskMode + 1) % 3;
        GhostConfig.cameraMaskMode = next;
        GhostConfig.saveConfig();
        return next;
    }

    public static void setMode(int mode) {
        if (mode < 0 || mode > 2) mode = 0;
        GhostConfig.cameraMaskMode = mode;
        GhostConfig.saveConfig();
    }

    public static String getModeName() {
        int m = GhostConfig.cameraMaskMode;
        return (m >= 0 && m < MODE_NAMES.length) ? MODE_NAMES[m] : MODE_NAMES[0];
    }

    private static void ensureDetector() {
        if (detectorInitAttempted) return;
        detectorInitAttempted = true;
        try {
            FaceDetector fd = new FaceDetector.Builder(ApplicationLoader.applicationContext)
                    .setMode(FaceDetector.FAST_MODE)
                    .setLandmarkType(FaceDetector.NO_LANDMARKS)
                    .setClassificationType(FaceDetector.NO_CLASSIFICATIONS)
                    .setTrackingEnabled(true)
                    .setProminentFaceOnly(true)
                    .build();
            if (fd.isOperational()) {
                faceDetector = fd;
                detectorOperational = true;
            } else {
                fd.release();
                detectorOperational = false;
            }
        } catch (Throwable t) {
            FileLog.e(t);
            detectorOperational = false;
        }
    }

    public float getFaceCx() { return faceCx; }
    public float getFaceCy() { return faceCy; }
    public float getFaceRx() { return faceRx; }
    public float getFaceRy() { return faceRy; }

    /**
     * Асинхронно обновляет координаты лица по I420-буферу (не чаще раза в 160 мс).
     */
    public void maybeDetectFaceFromI420(VideoFrame.I420Buffer i420, int rotation) {
        long now = System.currentTimeMillis();
        if (detecting || now - lastDetectTimeMs < 160L) {
            return;
        }
        lastDetectTimeMs = now;
        detecting = true;

        final int srcW = i420.getWidth();
        final int srcH = i420.getHeight();
        final int targetW = 120;
        final int targetH = Math.max(64, (srcH * targetW) / Math.max(1, srcW));

        final ByteBuffer yBuf = i420.getDataY();
        final int strideY = i420.getStrideY();
        final int[] pixels = new int[targetW * targetH];

        for (int y = 0; y < targetH; y++) {
            int sy = (y * srcH) / targetH;
            int rowOffset = sy * strideY;
            for (int x = 0; x < targetW; x++) {
                int sx = (x * srcW) / targetW;
                int luma = yBuf.get(rowOffset + sx) & 0xFF;
                pixels[y * targetW + x] = Color.rgb(luma, luma, luma);
            }
        }

        Utilities.globalQueue.postRunnable(() -> {
            try {
                ensureDetector();
                if (!detectorOperational || faceDetector == null) {
                    return;
                }
                Bitmap bmp = Bitmap.createBitmap(pixels, targetW, targetH, Bitmap.Config.ARGB_8888);
                int rotCode = 0;
                if (rotation == 90) rotCode = Frame.ROTATION_90;
                else if (rotation == 180) rotCode = Frame.ROTATION_180;
                else if (rotation == 270) rotCode = Frame.ROTATION_270;

                Frame frame = new Frame.Builder().setBitmap(bmp).setRotation(rotCode).build();
                SparseArray<Face> faces = faceDetector.detect(frame);
                bmp.recycle();

                if (faces != null && faces.size() > 0) {
                    Face face = faces.valueAt(0);
                    float fw = (rotation == 90 || rotation == 270) ? targetH : targetW;
                    float fh = (rotation == 90 || rotation == 270) ? targetW : targetH;

                    float cxRot = (face.getPosition().x + face.getWidth() * 0.5f) / fw;
                    float cyRot = (face.getPosition().y + face.getHeight() * 0.5f) / fh;
                    float rxRot = (face.getWidth() * 0.62f) / fw;
                    float ryRot = (face.getHeight() * 0.72f) / fh;

                    // Переводим обратно в координаты неповёрнутого I420-буфера
                    float cx, cy, rx, ry;
                    if (rotation == 90) {
                        cx = cyRot;
                        cy = 1f - cxRot;
                        rx = ryRot;
                        ry = rxRot;
                    } else if (rotation == 180) {
                        cx = 1f - cxRot;
                        cy = 1f - cyRot;
                        rx = rxRot;
                        ry = ryRot;
                    } else if (rotation == 270) {
                        cx = 1f - cyRot;
                        cy = cxRot;
                        rx = ryRot;
                        ry = rxRot;
                    } else {
                        cx = cxRot;
                        cy = cyRot;
                        rx = rxRot;
                        ry = ryRot;
                    }

                    // Плавное сглаживание (EMA)
                    faceCx = faceCx * 0.55f + clamp(cx, 0.1f, 0.9f) * 0.45f;
                    faceCy = faceCy * 0.55f + clamp(cy, 0.1f, 0.9f) * 0.45f;
                    faceRx = faceRx * 0.55f + clamp(rx, 0.12f, 0.45f) * 0.45f;
                    faceRy = faceRy * 0.55f + clamp(ry, 0.14f, 0.50f) * 0.45f;
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                detecting = false;
            }
        });
    }

    /**
     * Применяет маску (размытие или пикселизацию) к WebRTC VideoFrame.
     * Возвращает новый VideoFrame (вызывающий код должен вызвать release() после передачи).
     */
    public VideoFrame processVideoFrame(VideoFrame frame) {
        int mode = GhostConfig.cameraMaskMode;
        if (mode == MODE_OFF || frame == null) {
            return null;
        }
        VideoFrame.I420Buffer src = frame.getBuffer().toI420();
        if (src == null) {
            return null;
        }
        try {
            maybeDetectFaceFromI420(src, frame.getRotation());

            int w = src.getWidth();
            int h = src.getHeight();
            JavaI420Buffer dst = JavaI420Buffer.allocate(w, h);

            copyPlane(src.getDataY(), src.getStrideY(), dst.getDataY(), dst.getStrideY(), w, h);
            int cw = (w + 1) / 2;
            int ch = (h + 1) / 2;
            copyPlane(src.getDataU(), src.getStrideU(), dst.getDataU(), dst.getStrideU(), cw, ch);
            copyPlane(src.getDataV(), src.getStrideV(), dst.getDataV(), dst.getStrideV(), cw, ch);

            int cxPx = (int) (faceCx * w);
            int cyPx = (int) (faceCy * h);
            int rxPx = Math.max(16, (int) (faceRx * w));
            int ryPx = Math.max(16, (int) (faceRy * h));

            if (mode == MODE_PIXELATE) {
                int block = Math.max(12, Math.min(w, h) / 28);
                pixelatePlane(dst.getDataY(), dst.getStrideY(), w, h, cxPx, cyPx, rxPx, ryPx, block);
                pixelatePlane(dst.getDataU(), dst.getStrideU(), cw, ch, cxPx / 2, cyPx / 2, Math.max(8, rxPx / 2), Math.max(8, ryPx / 2), Math.max(6, block / 2));
                pixelatePlane(dst.getDataV(), dst.getStrideV(), cw, ch, cxPx / 2, cyPx / 2, Math.max(8, rxPx / 2), Math.max(8, ryPx / 2), Math.max(6, block / 2));
            } else if (mode == MODE_BLUR) {
                int block = Math.max(18, Math.min(w, h) / 18);
                blurPlane(dst.getDataY(), dst.getStrideY(), w, h, cxPx, cyPx, rxPx, ryPx, block);
                blurPlane(dst.getDataU(), dst.getStrideU(), cw, ch, cxPx / 2, cyPx / 2, Math.max(8, rxPx / 2), Math.max(8, ryPx / 2), Math.max(8, block / 2));
                blurPlane(dst.getDataV(), dst.getStrideV(), cw, ch, cxPx / 2, cyPx / 2, Math.max(8, rxPx / 2), Math.max(8, ryPx / 2), Math.max(8, block / 2));
            }

            return new VideoFrame(dst, frame.getRotation(), frame.getTimestampNs());
        } finally {
            src.release();
        }
    }

    private static void copyPlane(ByteBuffer src, int srcStride, ByteBuffer dst, int dstStride, int w, int h) {
        ByteBuffer s = src.duplicate();
        ByteBuffer d = dst.duplicate();
        byte[] row = new byte[w];
        for (int y = 0; y < h; y++) {
            s.position(y * srcStride);
            s.get(row, 0, w);
            d.position(y * dstStride);
            d.put(row, 0, w);
        }
    }

    private static void pixelatePlane(ByteBuffer buf, int stride, int w, int h, int cx, int cy, int rx, int ry, int block) {
        int x0 = Math.max(0, cx - rx);
        int x1 = Math.min(w - 1, cx + rx);
        int y0 = Math.max(0, cy - ry);
        int y1 = Math.min(h - 1, cy + ry);
        float invRx2 = 1f / (rx * (float) rx);
        float invRy2 = 1f / (ry * (float) ry);

        for (int by = y0; by <= y1; by += block) {
            int bh = Math.min(block, y1 - by + 1);
            for (int bx = x0; bx <= x1; bx += block) {
                int bw = Math.min(block, x1 - bx + 1);
                int mx = bx + bw / 2;
                int my = by + bh / 2;
                float dx = mx - cx;
                float dy = my - cy;
                if (dx * dx * invRx2 + dy * dy * invRy2 > 1.0f) {
                    continue;
                }
                int sum = 0;
                int cnt = 0;
                for (int y = by; y < by + bh; y += 2) {
                    int row = y * stride;
                    for (int x = bx; x < bx + bw; x += 2) {
                        sum += buf.get(row + x) & 0xFF;
                        cnt++;
                    }
                }
                byte avg = (byte) (cnt > 0 ? (sum / cnt) : 128);
                for (int y = by; y < by + bh; y++) {
                    int row = y * stride;
                    for (int x = bx; x < bx + bw; x++) {
                        buf.put(row + x, avg);
                    }
                }
            }
        }
    }

    private static void blurPlane(ByteBuffer buf, int stride, int w, int h, int cx, int cy, int rx, int ry, int radius) {
        int x0 = Math.max(0, cx - rx);
        int x1 = Math.min(w - 1, cx + rx);
        int y0 = Math.max(0, cy - ry);
        int y1 = Math.min(h - 1, cy + ry);
        int rw = x1 - x0 + 1;
        int rh = y1 - y0 + 1;
        if (rw <= 2 || rh <= 2) return;

        // Быстрый downscale-upscale blur с билинейной интерполяцией и мягкой маской эллипса
        int step = Math.max(4, radius / 2);
        int gw = Math.max(2, (rw + step - 1) / step);
        int gh = Math.max(2, (rh + step - 1) / step);
        int[] grid = new int[gw * gh];

        for (int gy = 0; gy < gh; gy++) {
            int sy0 = y0 + gy * step;
            int sy1 = Math.min(y1, sy0 + step - 1);
            for (int gx = 0; gx < gw; gx++) {
                int sx0 = x0 + gx * step;
                int sx1 = Math.min(x1, sx0 + step - 1);
                int sum = 0;
                int cnt = 0;
                for (int y = sy0; y <= sy1; y += 2) {
                    int row = y * stride;
                    for (int x = sx0; x <= sx1; x += 2) {
                        sum += buf.get(row + x) & 0xFF;
                        cnt++;
                    }
                }
                grid[gy * gw + gx] = cnt > 0 ? (sum / cnt) : 128;
            }
        }

        float invRx2 = 1f / (rx * (float) rx);
        float invRy2 = 1f / (ry * (float) ry);

        for (int y = y0; y <= y1; y++) {
            int row = y * stride;
            float fy = (y - y0) / (float) step;
            int gy0 = Math.min(gh - 1, (int) fy);
            int gy1 = Math.min(gh - 1, gy0 + 1);
            float ty = fy - gy0;
            float dy = y - cy;
            float dy2 = dy * dy * invRy2;

            for (int x = x0; x <= x1; x++) {
                float dx = x - cx;
                float dist2 = dx * dx * invRx2 + dy2;
                if (dist2 > 1.0f) continue;

                float fx = (x - x0) / (float) step;
                int gx0 = Math.min(gw - 1, (int) fx);
                int gx1 = Math.min(gw - 1, gx0 + 1);
                float tx = fx - gx0;

                float v00 = grid[gy0 * gw + gx0];
                float v10 = grid[gy0 * gw + gx1];
                float v01 = grid[gy1 * gw + gx0];
                float v11 = grid[gy1 * gw + gx1];
                float blurred = (v00 * (1f - tx) + v10 * tx) * (1f - ty) + (v01 * (1f - tx) + v11 * tx) * ty;

                if (dist2 > 0.65f) {
                    float alpha = 1f - (dist2 - 0.65f) / 0.35f;
                    int orig = buf.get(row + x) & 0xFF;
                    blurred = orig * (1f - alpha) + blurred * alpha;
                }
                buf.put(row + x, (byte) Math.max(0, Math.min(255, (int) blurred)));
            }
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
