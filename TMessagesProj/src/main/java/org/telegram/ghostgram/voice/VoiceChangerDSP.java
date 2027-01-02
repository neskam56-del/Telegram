package org.telegram.ghostgram.voice;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.telegram.ghostgram.GhostConfig;

/**
 * VoiceChangerDSP — аудиопроцессор реального времени для звонков, голосовых и кружков.
 *
 * Особенности:
 * - 0 аллокаций памяти во время обработки (Zero-GC в audio thread).
 * - Чистый Dual-Tap Crossfade Pitch Shifter с фазой, привязанной к задержке (без щелчков).
 * - Мягкий лимитер и сбалансированный dry/wet для высокой разборчивости речи.
 */
public class VoiceChangerDSP {

    public static final int PRESET_OFF = 0;
    public static final int PRESET_BASS = 1;
    public static final int PRESET_HIGH = 2;
    public static final int PRESET_ROBOT = 3;
    public static final int PRESET_ECHO = 4;
    public static final int PRESET_WHISPER = 5;

    public static final String[] PRESET_NAMES = new String[] {
        "Обычный", "Бас", "Высокий", "Робот", "Эхо", "Шёпот"
    };

    // Размер окна для Pitch Shifter (~42 мс при 48 кГц — оптимально для речи без эха и щелчков)
    private static final int PITCH_BUF_SIZE = 2048;
    private static final int PITCH_BUF_MASK = PITCH_BUF_SIZE - 1;
    private static final short[] pitchBuffer = new short[PITCH_BUF_SIZE];
    private static int pitchWritePos = 0;
    private static float pitchDelay1 = 0f;
    private static float pitchDelay2 = PITCH_BUF_SIZE * 0.5f;

    // Робот (мягкая кольцевая модуляция + dry/wet)
    private static double robotPhase = 0;
    private static final double ROBOT_FREQ = 42.0;

    // Эхо
    private static final int ECHO_BUF_SIZE = 16384;
    private static final int ECHO_BUF_MASK = ECHO_BUF_SIZE - 1;
    private static final short[] echoBuffer = new short[ECHO_BUF_SIZE];
    private static int echoPos = 0;

    // Фильтры
    private static float bassLastSample = 0f;
    private static float hpLastIn = 0f;
    private static float hpLastOut = 0f;
    private static long lcgSeed = 123456789L;

    public static boolean isEnabled() {
        return GhostConfig.voiceChangerPreset != PRESET_OFF;
    }

    public static int cyclePreset() {
        int next = (GhostConfig.voiceChangerPreset + 1) % PRESET_NAMES.length;
        setPreset(next);
        return next;
    }

    public static String getPresetName() {
        int p = GhostConfig.voiceChangerPreset;
        return (p >= 0 && p < PRESET_NAMES.length) ? PRESET_NAMES[p] : PRESET_NAMES[0];
    }

    public static void setPreset(int preset) {
        if (preset < 0 || preset >= PRESET_NAMES.length) {
            preset = PRESET_OFF;
        }
        GhostConfig.voiceChangerPreset = preset;
        GhostConfig.saveConfig();
        reset();
    }

    public static synchronized void reset() {
        pitchWritePos = 0;
        pitchDelay1 = 0f;
        pitchDelay2 = PITCH_BUF_SIZE * 0.5f;
        robotPhase = 0;
        echoPos = 0;
        bassLastSample = 0f;
        hpLastIn = 0f;
        hpLastOut = 0f;
        java.util.Arrays.fill(pitchBuffer, (short) 0);
        java.util.Arrays.fill(echoBuffer, (short) 0);
    }

    /**
     * Обработка ByteBuffer с 16-битным PCM (вызывается из WebRtcAudioRecord, MediaController, AudioCapture, кружков)
     */
    public static synchronized void processByteBuffer(ByteBuffer buffer, int bytesRead, int sampleRate, int channels) {
        if (!isEnabled() || buffer == null || bytesRead <= 0) {
            return;
        }

        int preset = GhostConfig.voiceChangerPreset;
        if (preset == PRESET_OFF) {
            return;
        }

        ByteOrder originalOrder = buffer.order();
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        int originalPosition = buffer.position();
        int samples = bytesRead / 2;
        int sr = sampleRate > 0 ? sampleRate : 48000;

        // Скорость изменения задержки: delayDelta = 1.0 - pitchFactor
        float pitchFactor = 1.0f;
        if (preset == PRESET_BASS) {
            pitchFactor = 0.78f; // Ниже, но речь остаётся чёткой
        } else if (preset == PRESET_HIGH) {
            pitchFactor = 1.32f; // Выше без "бурундучьего" искажения
        }
        float delayDelta = 1.0f - pitchFactor;

        double robotPhaseInc = (2.0 * Math.PI * ROBOT_FREQ) / sr;
        int echoDelaySamples = Math.min((sr * 130) / 1000, ECHO_BUF_SIZE - 1);

        for (int i = 0; i < samples; i++) {
            short sample = buffer.getShort(originalPosition + i * 2);
            float out = sample;

            switch (preset) {
                case PRESET_BASS:
                case PRESET_HIGH: {
                    pitchBuffer[pitchWritePos] = sample;

                    // Обновляем задержки двух головок (всегда в диапазоне [0, PITCH_BUF_SIZE))
                    pitchDelay1 += delayDelta;
                    if (pitchDelay1 >= PITCH_BUF_SIZE) pitchDelay1 -= PITCH_BUF_SIZE;
                    if (pitchDelay1 < 0f) pitchDelay1 += PITCH_BUF_SIZE;

                    pitchDelay2 += delayDelta;
                    if (pitchDelay2 >= PITCH_BUF_SIZE) pitchDelay2 -= PITCH_BUF_SIZE;
                    if (pitchDelay2 < 0f) pitchDelay2 += PITCH_BUF_SIZE;

                    float s1 = readInterpolated(pitchWritePos - pitchDelay1);
                    float s2 = readInterpolated(pitchWritePos - pitchDelay2);

                    // Треугольное окно по нормализованной задержке: 0 на краях (где скачок), 1 в центре
                    float norm1 = pitchDelay1 / PITCH_BUF_SIZE;
                    float w1 = 1.0f - Math.abs(2.0f * norm1 - 1.0f);
                    float w2 = 1.0f - w1;

                    out = s1 * w1 + s2 * w2;

                    if (preset == PRESET_BASS) {
                        // Мягкий low-pass для теплоты баса без перегруза
                        bassLastSample = bassLastSample + 0.28f * (out - bassLastSample);
                        out = out * 0.65f + bassLastSample * 0.45f;
                    }

                    pitchWritePos = (pitchWritePos + 1) & PITCH_BUF_MASK;
                    break;
                }

                case PRESET_ROBOT: {
                    // Смешиваем 55% модулированного сигнала и 45% чистого голоса для 100% разборчивости
                    double mod = Math.sin(robotPhase);
                    robotPhase += robotPhaseInc;
                    if (robotPhase > 2.0 * Math.PI) robotPhase -= 2.0 * Math.PI;

                    float modulated = (float) (sample * mod);
                    out = sample * 0.45f + modulated * 0.65f;
                    break;
                }

                case PRESET_ECHO: {
                    int readIdx = (echoPos - echoDelaySamples + ECHO_BUF_SIZE) & ECHO_BUF_MASK;
                    short delayed = echoBuffer[readIdx];
                    out = sample * 0.85f + delayed * 0.35f;

                    echoBuffer[echoPos] = clampShort(out);
                    echoPos = (echoPos + 1) & ECHO_BUF_MASK;
                    break;
                }

                case PRESET_WHISPER: {
                    // Мягкий high-pass + лёгкое шипение, пропорциональное огибающей речи
                    float alpha = 0.78f;
                    float hpOut = alpha * (hpLastOut + sample - hpLastIn);
                    hpLastIn = sample;
                    hpLastOut = hpOut;

                    lcgSeed = (lcgSeed * 1103515245L + 12345L) & 0x7fffffffL;
                    float noise = ((lcgSeed % 1000) / 500f - 1f) * Math.abs(hpOut) * 0.22f;

                    out = hpOut * 0.95f + noise;
                    break;
                }
            }

            buffer.putShort(originalPosition + i * 2, clampShort(out));
        }

        buffer.order(originalOrder);
    }

    private static float readInterpolated(float pos) {
        while (pos < 0f) pos += PITCH_BUF_SIZE;
        int idx0 = ((int) pos) & PITCH_BUF_MASK;
        int idx1 = (idx0 + 1) & PITCH_BUF_MASK;
        float frac = pos - (int) pos;
        return pitchBuffer[idx0] * (1f - frac) + pitchBuffer[idx1] * frac;
    }

    private static short clampShort(float val) {
        if (val > 32767f) return 32767;
        if (val < -32768f) return -32768;
        return (short) val;
    }
}
