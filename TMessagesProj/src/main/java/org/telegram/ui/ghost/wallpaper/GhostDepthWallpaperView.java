package org.telegram.ui.ghost.wallpaper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.provider.Settings;
import android.view.View;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

/**
 * Слой обоев Ghostgram: рисует свою картинку нижним слоем и, если включён эффект
 * глубины, смещает её при наклоне устройства (параллакс). Передний PNG-слой
 * смещается сильнее — создаётся эффект глубины.
 *
 * Сенсор подключается только пока view прикреплён к окну и эффект включён.
 * Если сенсора нет — обычная статика без ошибок. Смещение имеет запас по краям,
 * чтобы при сдвиге не появлялись пустые полосы.
 */
public class GhostDepthWallpaperView extends View implements SensorEventListener {

    private final GhostWallpaperConfig config;
    private final String target;
    private final boolean depthEnabled;

    private final Paint backPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint frontPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint();
    private final Rect src = new Rect();

    private Bitmap backBitmap;
    private Bitmap frontBitmap;

    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private boolean sensorRegistered;
    private boolean animating;

    // Текущее и целевое смещение в долях от запаса по краям.
    private float offsetX;
    private float offsetY;
    private float targetX;
    private float targetY;

    // Плавная фильтрация показаний сенсора, чтобы не было дрожания.
    private float filteredX;
    private float filteredY;
    private final float[] rotationMatrix = new float[9];
    private final float[] remappedMatrix = new float[9];
    private final float[] orientation = new float[3];

    private final Runnable animationStep = new Runnable() {
        @Override
        public void run() {
            if (!animating) {
                return;
            }
            float dx = targetX - offsetX;
            float dy = targetY - offsetY;
            if (Math.abs(dx) < 0.0015f && Math.abs(dy) < 0.0015f) {
                offsetX = targetX;
                offsetY = targetY;
                animating = false;
                invalidate();
                return;
            }
            offsetX += dx * 0.22f;
            offsetY += dy * 0.22f;
            invalidate();
            postOnAnimation(this);
        }
    };

    public GhostDepthWallpaperView(Context context, GhostWallpaperConfig config, String target) {
        super(context);
        this.config = config;
        this.target = target;
        this.depthEnabled = config.depthEnabled(target);
        backPaint.setColor(0xFF000000);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        loadBitmaps();
    }

    private void loadBitmaps() {
        GhostWallpaperStore.load(config, target, false, () -> {
            backBitmap = GhostWallpaperStore.getCached(config, target, false);
            invalidate();
        });
        if (GhostWallpaperStore.hasImage(target, true)) {
            GhostWallpaperStore.load(config, target, true, () -> {
                frontBitmap = GhostWallpaperStore.getCached(config, target, true);
                invalidate();
            });
        }
    }

    /** Сообщает view, что картинка изменилась — нужно перечитать её из хранилища. */
    public void reload() {
        backBitmap = null;
        frontBitmap = null;
        loadBitmaps();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (depthEnabled && depthAllowed()) {
            registerSensor();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        unregisterSensor();
        animating = false;
        removeCallbacks(animationStep);
        super.onDetachedFromWindow();
    }

    /** Экран скрылся (фрагмент ушёл в фон): отписываемся от сенсора. */
    public void onScreenHidden() {
        unregisterSensor();
        animating = false;
        removeCallbacks(animationStep);
    }

    /** Экран снова виден: сенсор подключается только если эффект разрешён. */
    public void onScreenVisible() {
        if (depthEnabled && depthAllowed() && isAttachedToWindow() && !sensorRegistered) {
            registerSensor();
        }
    }

    public boolean isDepthActive() {
        return depthEnabled && depthAllowed();
    }

    private boolean depthAllowed() {
        if (!config.depthEnabled(target)) {
            return false;
        }
        Context context = getContext();
        if (context == null) {
            return false;
        }
        // Автоотключение при отключённых системных анимациях.
        try {
            if (Build.VERSION.SDK_INT < 26) {
                float scale = Settings.Global.getFloat(context.getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
                if (scale == 0f) {
                    return false;
                }
            } else if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                return false;
            }
        } catch (Throwable ignore) {
        }
        // Автоотключение при экономии батареи.
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    context.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) {
                return false;
            }
        } catch (Throwable ignore) {
        }
        return true;
    }

    private void registerSensor() {
        try {
            sensorManager = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
            if (sensorManager == null) {
                return;
            }
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotationSensor == null) {
                rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
            }
            if (rotationSensor == null) {
                return;
            }
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
            sensorRegistered = true;
        } catch (Throwable t) {
            FileLog.e(t);
            sensorRegistered = false;
        }
    }

    private void unregisterSensor() {
        try {
            if (sensorRegistered && sensorManager != null) {
                sensorManager.unregisterListener(this);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        sensorRegistered = false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || !isDepthActive()) {
            return;
        }
        float rawX;
        float rawY;
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
            SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Z,
                    remappedMatrix);
            SensorManager.getOrientation(remappedMatrix, orientation);
            // orientation[2] — наклон влево/вправо, orientation[1] — вперёд/назад.
            rawX = orientation[2];
            rawY = orientation[1];
        } else {
            // Гравитация: x — влево/вправо, y — вперёд/назад.
            rawX = event.values[0];
            rawY = event.values[1];
        }
        // Нормализуем в диапазон [-1, 1] с ограничением.
        float nx = Math.max(-1f, Math.min(1f, rawX * (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR ? 1.5f : 0.12f)));
        float ny = Math.max(-1f, Math.min(1f, rawY * (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR ? 1.5f : 0.12f)));
        // Плавная фильтрация.
        filteredX += (nx - filteredX) * 0.15f;
        filteredY += (ny - filteredY) * 0.15f;
        float invert = config.depthInverted() ? -1f : 1f;
        float strength = config.depthStrength() / 100f;
        targetX = -filteredX * strength * invert;
        targetY = -filteredY * strength * invert;
        if (!animating) {
            animating = true;
            postOnAnimation(animationStep);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (backBitmap == null || backBitmap.isRecycled()) {
            return;
        }

        // Запас по краям: сдвиг максимум 6% от размера, картинка чуть крупнее view.
        final float maxShiftX = w * 0.06f;
        final float maxShiftY = h * 0.06f;
        final float shiftX = offsetX * maxShiftX;
        final float shiftY = offsetY * maxShiftY;
        // Перекрытие: рисуем картинку увеличенной, чтобы сдвиг не давал пустых полос.
        final float overscanX = maxShiftX;
        final float overscanY = maxShiftY;

        drawBitmap(canvas, backBitmap, w, h, shiftX * 0.6f, shiftY * 0.6f, overscanX, overscanY, backPaint);

        if (frontBitmap != null && !frontBitmap.isRecycled()) {
            // Передний слой смещается сильнее — эффект глубины.
            drawBitmap(canvas, frontBitmap, w, h, shiftX * 1.4f, shiftY * 1.4f, overscanX * 1.4f, overscanY * 1.4f, frontPaint);
        }

        final int dim = config.dim(target);
        if (dim > 0) {
            dimPaint.setColor(0xFF000000);
            dimPaint.setAlpha(Math.round(255f * dim / 100f));
            canvas.drawRect(0, 0, w, h, dimPaint);
        }
    }

    private void drawBitmap(Canvas canvas, Bitmap bitmap, int viewW, int viewH,
                            float shiftX, float shiftY, float overscanX, float overscanY, Paint paint) {
        // Масштаб с перекрытием: картинка покрывает view плюс запас overscan с каждой стороны.
        final float destW = viewW + overscanX * 2f;
        final float destH = viewH + overscanY * 2f;
        final float scale = Math.max(destW / bitmap.getWidth(), destH / bitmap.getHeight());
        final int srcW = Math.max(1, Math.min(bitmap.getWidth(), Math.round(destW / scale)));
        final int srcH = Math.max(1, Math.min(bitmap.getHeight(), Math.round(destH / scale)));
        final int left = (bitmap.getWidth() - srcW) / 2;
        final int top = (bitmap.getHeight() - srcH) / 2;
        src.set(left, top, left + srcW, top + srcH);
        float destLeft = -overscanX + shiftX;
        float destTop = -overscanY + shiftY;
        canvas.drawBitmap(bitmap, src,
                new android.graphics.RectF(destLeft, destTop, destLeft + destW, destTop + destH), paint);
    }
}
