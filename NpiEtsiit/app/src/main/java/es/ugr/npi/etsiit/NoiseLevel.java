package es.ugr.npi.etsiit;

/**
 * Lógica pura (sin Android) del medidor de ruido de la biblioteca (sensor: MICRÓFONO).
 *
 * El micrófono solo se usa para medir el VOLUMEN: de cada trozo de sonido se calcula un único
 * número (decibelios) y el audio se descarta al instante. No se graba ni se guarda nada.
 *
 * Los decibelios de un móvil NO están calibrados: dependen del modelo de micrófono. Por eso el
 * valor es aproximado y se ajusta con {@link #CALIBRATION_OFFSET_DB}. Para calibrarlo, se compara
 * con un sonómetro (o una app de sonómetro) en una sala y se corrige la constante.
 */
final class NoiseLevel {
    /** Silencio: por debajo de este nivel (dB) todo va bien en una biblioteca (umbral bajo a propósito: muy sensible). */
    static final int QUIET_MAX_DB = 30;
    /** Ruido moderado hasta este nivel; por encima es demasiado para una biblioteca (≈ conversación). */
    static final int MODERATE_MAX_DB = 40;

    static final int QUIET = 0;
    static final int MODERATE = 1;
    static final int LOUD = 2;

    /** Suma para pasar de dBFS (0 = fondo de escala del micrófono) a decibelios aproximados. */
    static final float CALIBRATION_OFFSET_DB = 90f;
    static final float MIN_DB = 20f;
    static final float MAX_DB = 100f;

    /** Peso del valor nuevo al suavizar (0-1): más alto = reacciona más rápido. */
    private static final float SMOOTHING = 0.35f;

    private NoiseLevel() {
    }

    /** Nivel eficaz (RMS) de las muestras PCM de 16 bits, en dB respecto al fondo de escala (≤ 0). */
    static double rmsDbfs(short[] samples, int length) {
        if (samples == null || length <= 0) {
            return Double.NEGATIVE_INFINITY;
        }
        int n = Math.min(length, samples.length);
        double sum = 0;
        for (int i = 0; i < n; i++) {
            double v = samples[i] / 32768.0;
            sum += v * v;
        }
        double rms = Math.sqrt(sum / n);
        if (rms <= 0) {
            return Double.NEGATIVE_INFINITY;
        }
        return 20.0 * Math.log10(rms);
    }

    /** Convierte dBFS en decibelios aproximados dentro de [MIN_DB, MAX_DB]. */
    static float toDb(double dbfs) {
        if (Double.isNaN(dbfs) || dbfs == Double.NEGATIVE_INFINITY) {
            return MIN_DB;
        }
        double db = dbfs + CALIBRATION_OFFSET_DB;
        return (float) Math.max(MIN_DB, Math.min(MAX_DB, db));
    }

    /** Suavizado exponencial para que el número no salte con cada ruido breve. */
    static float smooth(float previous, float current) {
        if (Float.isNaN(previous)) {
            return current;
        }
        return previous + SMOOTHING * (current - previous);
    }

    /** QUIET, MODERATE o LOUD según el nivel en dB. */
    static int classify(float db) {
        if (db < QUIET_MAX_DB) {
            return QUIET;
        }
        if (db < MODERATE_MAX_DB) {
            return MODERATE;
        }
        return LOUD;
    }

    /**
     * Decide CUÁNDO avisar. Solo avisa si el ruido es alto de forma SOSTENIDA (no por un golpe
     * puntual) y no repite el aviso hasta pasado un tiempo de espera.
     */
    static final class AlertTracker {
        private final long loudMillis;
        private final long cooldownMillis;
        private long loudSince = -1;
        private long lastAlert = Long.MIN_VALUE;

        AlertTracker(long loudMillis, long cooldownMillis) {
            this.loudMillis = loudMillis;
            this.cooldownMillis = cooldownMillis;
        }

        /** Devuelve true si en este instante hay que avisar al usuario. */
        boolean update(float db, long nowMillis) {
            if (classify(db) != LOUD) {
                loudSince = -1;
                return false;
            }
            if (loudSince < 0) {
                loudSince = nowMillis;
            }
            boolean longEnough = nowMillis - loudSince >= loudMillis;
            boolean cooledDown = lastAlert == Long.MIN_VALUE || nowMillis - lastAlert >= cooldownMillis;
            if (longEnough && cooledDown) {
                lastAlert = nowMillis;
                return true;
            }
            return false;
        }

        void reset() {
            loudSince = -1;
            lastAlert = Long.MIN_VALUE;
        }
    }
}
